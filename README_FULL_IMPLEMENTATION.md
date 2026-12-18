# AI Video Studio — full pipeline package

This package contains:
1. Android Studio app source (`app/`) for script/scene editing, attaching character/scene references, TTS preview and project planning.
2. A local Python render backend (`backend/server.py`) for actual speech files, SRT creation, audio beds/effects, FFmpeg MP4 rendering in 9:16 and 16:9, and optional ComfyUI AI video generation.

## Honest requirements / zero-payment model
- The AI video generation step requires a ComfyUI server and a compatible locally hosted video workflow/model. This is free of per-generation fees but needs capable GPU hardware and model downloads. An Android phone alone generally cannot run cinematic diffusion video models at practical speed.
- If no ComfyUI workflow is configured, provide scene image paths; backend creates motion-comic animation with camera zoom/pan, not newly generated AI video.
- Hindi male voice: Edge TTS `hi-IN-MadhurNeural` creates MP3 audio files using the free online service. Internet required; availability/terms may change. Android's built-in TTS is used only for on-device preview in the starter UI.
- FFmpeg creates actual MP4 exports, both aspect ratios. It creates a synthesized ambient bed and noise-based effects. This is not a licensed music library or sophisticated foley pack.
- English subtitles are burned into each video; both English and Hindi SRT files are generated.

## Run backend in Termux
1. Install Termux from a trusted source.
2. Copy this project folder to phone storage and grant Termux storage permission if needed.
3. `cd` to project folder.
4. `bash backend/termux_setup.sh`
5. `python backend/server.py`
6. Health check: `http://127.0.0.1:8765/health`

For ComfyUI, set `COMFYUI_URL` to a reachable server address before starting backend, for example:
`export COMFYUI_URL=http://192.168.1.20:8188`

## Render API
POST JSON to `http://127.0.0.1:8765/render`. Example:

```json
{
  "hindi_voice":"hi-IN-MadhurNeural",
  "english_voice":"en-IN-PrabhatNeural",
  "comfyui_workflow":"/absolute/path/to/api_workflow.json",
  "assets":{"character_reference":"/absolute/path/to/character_reference.png"},
  "scenes":[
    {
      "duration_sec":7,
      "visual_prompt":"Same young Indian scientist, short black hair, navy jacket; cinematic laboratory at night, slow dolly in",
      "narration":{"hi":"आज हम एक रहस्य जानेंगे।","en":"Today we uncover a mystery."}
    }
  ]
}
```

If not using ComfyUI, omit `comfyui_workflow` and provide `image_path` per scene. For AI animation, the workflow must be a ComfyUI API-format video workflow with the placeholders described in `backend/comfyui_workflow_README.md`.

## APK
Open the Android project root in Android Studio and build a debug APK. This environment cannot produce or sign a verified Android APK; use Android Studio on a computer for APK build/signing. The Android UI is currently a project/scene editor and local TTS preview; the backend render API is provided as a separate local service. App-to-backend job submission UI still needs integration in a follow-on Android implementation.

## Build an APK in GitHub Actions
This source package includes `.github/workflows/build-apk.yml`. Upload the project to a GitHub repository, then open **Actions → Build Android APK → Run workflow**. When the workflow succeeds, download the `AI-Video-Studio-debug-apk` artifact. This produces a debug APK, not a Play Store-signed release APK.

Important: the Android app UI in this package is still a starter project planner and is not yet wired to submit jobs to the backend. The backend is a separate service. Therefore, the APK should not be mistaken for the complete one-tap AI video production app.
