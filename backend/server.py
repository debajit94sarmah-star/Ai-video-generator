#!/usr/bin/env python3
"""AI Video Studio local backend for Termux/Linux.

Provides real pipeline stages:
- Optional ComfyUI API workflow execution for generated video scenes.
- Character reference image uploaded to ComfyUI and prompt-injected.
- Edge TTS Hindi/English audio files.
- English and Hindi SRT.
- FFmpeg music/effects mix and MP4 exports (9:16 + 16:9).

A ComfyUI video workflow is user-supplied. Its API-format JSON must contain
{{PROMPT}} and optionally {{NEGATIVE_PROMPT}} / {{SEED}} in node input strings.
For reference conditioning, include {{REFERENCE_IMAGE}} in the appropriate
LoadImage node's image input. Exact workflow node wiring depends on installed
ComfyUI video model (e.g. Wan workflow), so this cannot be universalized.
Without ComfyUI, still-image motion fallback is available.
"""
import os, re, json, time, uuid, shutil, subprocess, asyncio
from pathlib import Path
from flask import Flask, request, jsonify, send_file
import requests
import edge_tts

ROOT=Path(os.environ.get("AVS_WORKDIR", "./avs_work")).resolve()
ROOT.mkdir(parents=True,exist_ok=True)
COMFY=os.environ.get("COMFYUI_URL","").rstrip("/")
app=Flask(__name__)

def run(cmd):
    p=subprocess.run([str(x) for x in cmd],stdout=subprocess.PIPE,stderr=subprocess.PIPE,text=True)
    if p.returncode: raise RuntimeError((p.stderr or p.stdout)[-4000:])
    return p.stdout

def stamp(t):
    ms=max(0,round(t*1000)); h,ms=divmod(ms,3600000); m,ms=divmod(ms,60000); s,ms=divmod(ms,1000)
    return f"{h:02}:{m:02}:{s:02},{ms:03}"

def chunks(txt, limit=40):
    words=txt.split(); out=[]; cur=""
    for w in words:
        if cur and len(cur)+len(w)+1>limit: out.append(cur); cur=w
        else: cur=(cur+" "+w).strip()
    if cur: out.append(cur)
    return out or [txt]

def make_srt(scenes, lang, durations, path):
    t=0; rows=[]; n=1
    for sc,d in zip(scenes,durations):
        text=sc.get("narration",{}).get(lang,"").strip()
        parts=[x.strip() for x in re.split(r'(?<=[.!?।])\s+',text) if x.strip()] or [text]
        weights=[max(1,len(x.split())) for x in parts]; total=sum(weights)
        cur=t
        for part,w in zip(parts,weights):
            dur=d*w/total
            for line in chunks(part):
                rows.append(f"{n}\n{stamp(cur)} --> {stamp(cur+dur)}\n{line}\n\n"); n+=1
            cur+=dur
        t+=d
    path.write_text("".join(rows),encoding="utf-8")

async def tts(text, voice, dest):
    await edge_tts.Communicate(text=text,voice=voice,rate="+0%").save(str(dest))

def upload_comfy_image(path):
    with open(path,"rb") as f:
        r=requests.post(COMFY+"/upload/image",files={"image":f},data={"type":"input","overwrite":"true"},timeout=120)
    r.raise_for_status()
    return r.json().get("name")

def comfy_render(workflow_path, prompt, ref_path, outdir, timeout=1800):
    if not COMFY: raise RuntimeError("COMFYUI_URL is not configured.")
    wf=json.loads(Path(workflow_path).read_text(encoding="utf-8"))
    ref_name=upload_comfy_image(ref_path) if ref_path and Path(ref_path).exists() else ""
    def replace(x):
        if isinstance(x,dict): return {k:replace(v) for k,v in x.items()}
        if isinstance(x,list): return [replace(v) for v in x]
        if isinstance(x,str):
            return x.replace("{{PROMPT}}",prompt).replace("{{NEGATIVE_PROMPT}}","low quality, distorted, inconsistent character").replace("{{REFERENCE_IMAGE}}",ref_name).replace("{{SEED}}",str(int(time.time()*1000)%2147483647))
        return x
    wf=replace(wf)
    r=requests.post(COMFY+"/prompt",json={"prompt":wf,"client_id":str(uuid.uuid4())},timeout=120); r.raise_for_status()
    pid=r.json()["prompt_id"]; deadline=time.time()+timeout
    while time.time()<deadline:
        h=requests.get(COMFY+"/history/"+pid,timeout=30); h.raise_for_status()
        data=h.json().get(pid,{})
        outputs=data.get("outputs",{})
        found=[]
        for node in outputs.values():
            for key in ("videos","gifs","images"):
                for item in node.get(key,[]):
                    if key in ("videos","gifs") or item.get("filename","").lower().endswith((".mp4",".webm",".mov")):
                        found.append(item)
        if found:
            item=found[0]
            v=requests.get(COMFY+"/view",params={"filename":item["filename"],"subfolder":item.get("subfolder",""),"type":item.get("type","output")},timeout=300)
            v.raise_for_status()
            ext=Path(item["filename"]).suffix or ".mp4"
            dest=outdir/("ai_scene"+ext); dest.write_bytes(v.content)
            return dest
        if data.get("status",{}).get("status_str")=="error": raise RuntimeError("ComfyUI workflow failed; inspect ComfyUI console.")
        time.sleep(3)
    raise TimeoutError("ComfyUI generation timed out.")

def still_motion(image, duration, out):
    run(["ffmpeg","-y","-loop","1","-i",image,"-t",str(duration),"-vf",
         "scale=1920:1080:force_original_aspect_ratio=increase,crop=1920:1080,zoompan=z='min(zoom+0.0007,1.10)':d=1:s=1920x1080:fps=24,format=yuv420p",
         "-an","-c:v","libx264","-preset","veryfast","-crf","21",out])

def normalize_clip(src,dur,dest):
    run(["ffmpeg","-y","-stream_loop","-1","-i",src,"-t",str(dur),"-an","-vf",
         "scale=1920:1080:force_original_aspect_ratio=increase,crop=1920:1080,fps=24,format=yuv420p",
         "-c:v","libx264","-preset","veryfast","-crf","21",dest])

def make_bed(total, out):
    run(["ffmpeg","-y","-f","lavfi","-i",f"sine=frequency=58:sample_rate=44100:duration={total}",
         "-f","lavfi","-i",f"anoisesrc=color=pink:amplitude=0.018:sample_rate=44100:duration={total}",
         "-filter_complex","[0:a]volume=0.035,lowpass=f=130[a0];[1:a]volume=0.08,lowpass=f=900[a1];[a0][a1]amix=inputs=2:duration=longest,afade=t=in:st=0:d=2[out]",
         "-map","[out]","-c:a","aac",out])

def render_final(clips, audios, srt, bgm, sfx, out, aspect):
    listing=out.parent/"clips.txt"; listing.write_text("".join(f"file '{p.resolve()}'\n" for p in clips))
    silent=out.parent/"joined.mp4"
    run(["ffmpeg","-y","-f","concat","-safe","0","-i",listing,"-c","copy",silent])
    al=out.parent/"audios.txt"; al.write_text("".join(f"file '{p.resolve()}'\n" for p in audios))
    voice=out.parent/"voice.m4a"; run(["ffmpeg","-y","-f","concat","-safe","0","-i",al,"-c:a","aac",voice])
    if aspect=="9:16":
        vf="scale=1080:1920:force_original_aspect_ratio=increase,crop=1080:1920"
        style="FontName=Arial,FontSize=18,Outline=2,Shadow=1,MarginV=105"
    else:
        vf="scale=1920:1080:force_original_aspect_ratio=increase,crop=1920:1080"
        style="FontName=Arial,FontSize=26,Outline=2,Shadow=1,MarginV=45"
    vf+=f",subtitles='{srt.as_posix()}':force_style='{style}',setsar=1"
    run(["ffmpeg","-y","-i",silent,"-i",voice,"-i",bgm,"-i",sfx,"-filter_complex",
         "[1:a]volume=1.0[v];[2:a]volume=0.14[m];[3:a]volume=0.10[s];[m][s]amix=inputs=2:duration=longest[bed];[v][bed]amix=inputs=2:duration=first:dropout_transition=2[a]",
         "-map","0:v:0","-map","[a]","-vf",vf,"-shortest","-c:v","libx264","-preset","veryfast",
         "-crf","21","-c:a","aac","-b:a","192k","-movflags","+faststart",out])

@app.get("/health")
def health():
    return jsonify({"ok":True,"comfyui_configured":bool(COMFY),"workdir":str(ROOT)})

@app.post("/render")
def render():
    job=request.get_json(force=True)
    scenes=job.get("scenes",[])
    if not scenes: return jsonify(error="Provide a non-empty scenes array."),400
    jid=str(uuid.uuid4())[:8]; work=ROOT/jid; work.mkdir()
    assets=job.get("assets",{}); ref=assets.get("character_reference")
    workflow=job.get("comfyui_workflow")
    clips=[]; audios={"hi":[],"en":[]}; durations=[]
    try:
        for i,sc in enumerate(scenes,1):
            dur=max(4,min(20,float(sc.get("duration_sec",7))))
            durations.append(dur)
            scene_dir=work/f"scene_{i:03}"; scene_dir.mkdir()
            clip=None
            if workflow and COMFY:
                clip=comfy_render(workflow,sc.get("visual_prompt","cinematic scene"),ref,scene_dir)
            if clip is None:
                image=sc.get("image_path")
                if not image or not Path(image).exists():
                    raise RuntimeError(f"Scene {i}: add image_path or configure ComfyUI workflow for AI video generation.")
                clip=scene_dir/"motion.mp4"; still_motion(image,dur,clip)
            norm=scene_dir/"normalized.mp4"; normalize_clip(clip,dur,norm); clips.append(norm)
            narr=sc.get("narration",{})
            for lang,voice in (("hi",job.get("hindi_voice","hi-IN-MadhurNeural")),("en",job.get("english_voice","en-IN-PrabhatNeural"))):
                text=narr.get(lang,"").strip()
                if not text: raise RuntimeError(f"Scene {i}: missing {lang} narration.")
                a=scene_dir/f"{lang}.mp3"; asyncio.run(tts(text,voice,a)); audios[lang].append(a)
        srt_en=work/"subtitles_en.srt"; srt_hi=work/"subtitles_hi.srt"
        make_srt(scenes,"en",durations,srt_en); make_srt(scenes,"hi",durations,srt_hi)
        bgm=work/"original_ambient_bgm.m4a"; make_bed(sum(durations),bgm)
        # Generated transition/impact accents are synthesized noise sweeps; not copyrighted samples.
        sfx=work/"cinematic_sfx.wav"
        run(["ffmpeg","-y","-f","lavfi","-i",f"anoisesrc=color=brown:amplitude=0.12:sample_rate=44100:duration={sum(durations)}",
             "-af","highpass=f=90,lowpass=f=1800,volume=0.08,afade=t=in:st=0:d=1","-c:a","pcm_s16le",sfx])
        outputs=[]
        for lang in ("hi","en"):
            sub=srt_en if lang=="hi" else srt_en
            for aspect in ("9:16","16:9"):
                final=work/f"final_{lang}_{aspect.replace(':','x')}.mp4"
                render_final(clips,audios[lang],sub,bgm,sfx,final,aspect); outputs.append(final)
        return jsonify(job_id=jid,outputs=[f"/download/{jid}/{p.name}" for p in outputs],
                       subtitles=[f"/download/{jid}/{srt_en.name}",f"/download/{jid}/{srt_hi.name}"],
                       note="English subtitles are burned into both language exports. Separate Hindi SRT is also provided.")
    except Exception as e:
        return jsonify(error=str(e),job_id=jid),500

@app.get("/download/<jid>/<filename>")
def download(jid,filename):
    p=(ROOT/jid/filename).resolve()
    if ROOT not in p.parents or not p.exists(): return "Not found",404
    return send_file(p,as_attachment=True)

if __name__=="__main__":
    if not shutil.which("ffmpeg"): raise SystemExit("Install FFmpeg first.")
    app.run(host="0.0.0.0",port=8765)
