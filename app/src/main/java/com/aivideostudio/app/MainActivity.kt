package com.aivideostudio.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

data class Scene(
    val title: String,
    val narrationHi: String,
    val narrationEn: String,
    val visualPrompt: String,
    val imageUri: Uri? = null
)

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.language = Locale("hi", "IN")
        }
        setContent { StudioApp(onSpeak = { text, lang ->
            val locale = if (lang == "hi") Locale("hi", "IN") else Locale("en", "IN")
            tts?.language = locale
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "studio_voice")
        }) }
    }
    override fun onDestroy() { tts?.shutdown(); super.onDestroy() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioApp(onSpeak: (String, String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    var projectName by remember { mutableStateOf("My animated story") }
    var script by remember { mutableStateOf("") }
    var ratio by remember { mutableStateOf("9:16") }
    var language by remember { mutableStateOf("Hindi") }
    var voiceStatus by remember { mutableStateOf("Ready") }
    var message by remember { mutableStateOf("Start with a story or paste your script.") }
    var scenes by remember { mutableStateOf(listOf<Scene>()) }
    var selectedScene by remember { mutableIntStateOf(0) }
    var bgmEnabled by remember { mutableStateOf(true) }
    var subtitlesEnabled by remember { mutableStateOf(true) }
    var selectedAsset by remember { mutableStateOf<Uri?>(null) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && scenes.isNotEmpty()) {
            scenes = scenes.toMutableList().also { list ->
                val i = selectedScene.coerceIn(list.indices)
                list[i] = list[i].copy(imageUri = uri)
            }
            message = "Artwork attached to scene ${selectedScene + 1}."
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            scope.launch {
                val content = buildProjectText(projectName, ratio, scenes)
                context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
                message = "Project notes exported."
            }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFF8B9CFF), secondary = Color(0xFF68D7C2),
        background = Color(0xFF0C1220), surface = Color(0xFF172236)
    )) {
        Scaffold(
            containerColor = Color(0xFF0C1220),
            topBar = {
                TopAppBar(
                    title = { Column { Text("AI Video Studio", fontWeight = FontWeight.Bold); Text("Mobile animation workspace", fontSize = 11.sp, color = Color.LightGray) } },
                    actions = { IconButton(onClick = { message = "Projects are stored in this session. Export project notes to keep a copy." }) { Icon(Icons.Default.Info, "Info") } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF111B2D), titleContentColor = Color.White)
                )
            },
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF111B2D)) {
                    listOf("Create", "Scenes", "Audio", "Export").forEachIndexed { i, label ->
                        NavigationBarItem(selected = tab == i, onClick = { tab = i },
                            icon = { Icon(listOf(Icons.Default.Edit, Icons.Default.Movie, Icons.Default.Mic, Icons.Default.Share)[i], label) },
                            label = { Text(label) })
                    }
                }
            }
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
                when (tab) {
                    0 -> CreateScreen(projectName, { projectName = it }, script, { script = it },
                        ratio, { ratio = it }, language, { language = it },
                        onGenerate = {
                            scenes = makeScenes(script)
                            selectedScene = 0
                            message = if (scenes.isEmpty()) "Add a script first." else "${scenes.size} scenes created. Review each scene."
                            tab = 1
                        }, message)
                    1 -> ScenesScreen(scenes, selectedScene, { selectedScene = it },
                        onAdd = { scenes = scenes + Scene("Scene ${scenes.size + 1}", "", "", "Cinematic scene description") },
                        onPick = { imagePicker.launch("image/*") },
                        onUpdate = { idx, scene -> scenes = scenes.toMutableList().also { it[idx] = scene } },
                        onSpeak = { s -> onSpeak(s, if (language == "Hindi") "hi" else "en"); voiceStatus = "Playing preview" })
                    2 -> AudioScreen(language, { language = it }, bgmEnabled, { bgmEnabled = it },
                        subtitlesEnabled, { subtitlesEnabled = it }, voiceStatus,
                        onPreview = {
                            val s = scenes.getOrNull(selectedScene)
                            if (s != null) onSpeak(if (language == "Hindi") s.narrationHi else s.narrationEn, if (language == "Hindi") "hi" else "en")
                        })
                    else -> ExportScreen(ratio, { ratio = it }, scenes.size, subtitlesEnabled, bgmEnabled,
                        onExport = { exportLauncher.launch("${projectName.replace(" ", "_")}_project.txt") },
                        onShare = {
                            val text = buildProjectText(projectName, ratio, scenes)
                            val intent = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
                            context.startActivity(Intent.createChooser(intent, "Share project plan"))
                        })
                }
            }
        }
    }
}

@Composable
fun CreateScreen(name: String, onName: (String)->Unit, script: String, onScript:(String)->Unit,
                 ratio:String, onRatio:(String)->Unit, language:String, onLanguage:(String)->Unit,
                 onGenerate:()->Unit, message:String) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Create a new project", color=Color.White, fontSize=22.sp, fontWeight=FontWeight.Bold)
        OutlinedTextField(name,onName,label={Text("Project name")}, modifier=Modifier.fillMaxWidth(), singleLine=true)
        Text("Your story / script", color=Color.White, fontWeight=FontWeight.SemiBold)
        OutlinedTextField(script,onScript,label={Text("Paste or write your story here…")},
            modifier=Modifier.fillMaxWidth().weight(1f, fill=false).heightIn(min=150.dp, max=300.dp))
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            FilterChip(selected=ratio=="9:16",onClick={onRatio("9:16")},label={Text("9:16 Reels")})
            FilterChip(selected=ratio=="16:9",onClick={onRatio("16:9")},label={Text("16:9 YouTube")})
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            FilterChip(selected=language=="Hindi",onClick={onLanguage("Hindi")},label={Text("Hindi voice")})
            FilterChip(selected=language=="English",onClick={onLanguage("English")},label={Text("English voice")})
        }
        Button(onClick=onGenerate, modifier=Modifier.fillMaxWidth()) {
            Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(8.dp)); Text("Create scene breakdown")
        }
        Text(message, color=Color(0xFF9DB1D0), fontSize=12.sp)
        Text("Tip: separate paragraphs become separate scenes. Keep the same character description in every scene prompt.", color=Color.LightGray, fontSize=12.sp)
    }
}

@Composable
fun ScenesScreen(scenes:List<Scene>, selected:Int, onSelect:(Int)->Unit, onAdd:()->Unit,
                 onPick:()->Unit, onUpdate:(Int,Scene)->Unit, onSpeak:(String)->Unit) {
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("Scene builder", color=Color.White, fontSize=22.sp, fontWeight=FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick=onAdd) { Icon(Icons.Default.Add,null); Text("Add scene") }
        }
        if (scenes.isEmpty()) Text("No scenes yet. Create a scene breakdown from the Create tab.", color=Color.LightGray)
        else {
            LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp), modifier=Modifier.weight(1f)) {
                itemsIndexed(scenes) { i, scene ->
                    Card(colors=CardDefaults.cardColors(containerColor=if(i==selected) Color(0xFF263958) else Color(0xFF172236)),
                        modifier=Modifier.fillMaxWidth().clickable { onSelect(i) }) {
                        Column(Modifier.padding(12.dp), verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Text("SCENE ${i+1} · ${scene.title}", color=Color.White, fontWeight=FontWeight.Bold)
                            Text(scene.visualPrompt, color=Color(0xFFB8C8DF), maxLines=2)
                            Text(if(scene.imageUri==null) "Artwork not attached" else "Artwork attached", color=Color(0xFF68D7C2), fontSize=12.sp)
                        }
                    }
                }
            }
            val s=scenes[selected.coerceIn(scenes.indices)]
            Text("Edit selected scene", color=Color.White, fontWeight=FontWeight.Bold)
            OutlinedTextField(s.visualPrompt,{onUpdate(selected,s.copy(visualPrompt=it))},label={Text("Visual / character prompt")},modifier=Modifier.fillMaxWidth())
            OutlinedTextField(s.narrationHi,{onUpdate(selected,s.copy(narrationHi=it))},label={Text("Hindi narration")},modifier=Modifier.fillMaxWidth())
            OutlinedTextField(s.narrationEn,{onUpdate(selected,s.copy(narrationEn=it))},label={Text("English subtitle / narration")},modifier=Modifier.fillMaxWidth())
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick=onPick) { Icon(Icons.Default.Image,null); Text("Attach artwork") }
                OutlinedButton(onClick={onSpeak}) { Icon(Icons.Default.PlayArrow,null); Text("Preview voice") }
            }
        }
    }
}

@Composable
fun AudioScreen(language:String,onLanguage:(String)->Unit,bgm:Boolean,onBgm:(Boolean)->Unit,
                subs:Boolean,onSubs:(Boolean)->Unit,status:String,onPreview:()->Unit) {
    Column(verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Text("Audio & subtitles", color=Color.White,fontSize=22.sp,fontWeight=FontWeight.Bold)
        Text("Voice language",color=Color.White)
        Row { FilterChip(selected=language=="Hindi",onClick={onLanguage("Hindi")},label={Text("Hindi")}); Spacer(Modifier.width(8.dp)); FilterChip(selected=language=="English",onClick={onLanguage("English")},label={Text("English")}) }
        Card(colors=CardDefaults.cardColors(containerColor=Color(0xFF172236))) {
            Column(Modifier.padding(16.dp)) {
                Text("Device text-to-speech",color=Color.White,fontWeight=FontWeight.Bold)
                Text("Uses voices installed on your Android phone. Voice quality and available male voices depend on your device's TTS engine.",color=Color.LightGray,fontSize=13.sp)
                Button(onClick=onPreview) { Icon(Icons.Default.PlayArrow,null); Text("Preview selected scene") }
                Text(status,color=Color(0xFF68D7C2),fontSize=12.sp)
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Background music bed",color=Color.White); Text("Reserved for the final audio mix",color=Color.LightGray,fontSize=12.sp) }; Switch(bgm,onBgm) }
        Row(verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("English subtitles",color=Color.White); Text("Prepare subtitle track for export",color=Color.LightGray,fontSize=12.sp) }; Switch(subs,onSubs) }
        Text("Note: this prototype previews speech on-device. It does not yet mix voice, music and sound effects into a finished MP4.",color=Color(0xFFFFD18A),fontSize=12.sp)
    }
}

@Composable
fun ExportScreen(ratio:String,onRatio:(String)->Unit,count:Int,subs:Boolean,bgm:Boolean,
                 onExport:()->Unit,onShare:()->Unit) {
    Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Text("Export studio",color=Color.White,fontSize=22.sp,fontWeight=FontWeight.Bold)
        Text("Choose a target format",color=Color.White)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            FilterChip(selected=ratio=="9:16",onClick={onRatio("9:16")},label={Text("9:16 Vertical")})
            FilterChip(selected=ratio=="16:9",onClick={onRatio("16:9")},label={Text("16:9 Landscape")})
        }
        Card(colors=CardDefaults.cardColors(containerColor=Color(0xFF172236))) {
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("Project checklist",color=Color.White,fontWeight=FontWeight.Bold)
                Text("✓ Scene cards: $count",color=Color.LightGray)
                Text(if(subs) "✓ English subtitles selected" else "○ English subtitles disabled",color=Color.LightGray)
                Text(if(bgm) "✓ Background music selected" else "○ Background music disabled",color=Color.LightGray)
                Text("○ Video rendering / MP4 encoding not included in this prototype",color=Color(0xFFFFD18A))
            }
        }
        Button(onClick=onExport,modifier=Modifier.fillMaxWidth()) { Icon(Icons.Default.Save,null); Spacer(Modifier.width(8.dp)); Text("Export project notes") }
        OutlinedButton(onClick=onShare,modifier=Modifier.fillMaxWidth()) { Icon(Icons.Default.Share,null); Spacer(Modifier.width(8.dp)); Text("Share project plan") }
        Text("This Android Studio starter is an honest working project planner and voice-preview app, not yet a full MP4 renderer or AI video generator.",color=Color.LightGray,fontSize=12.sp)
    }
}

fun makeScenes(script:String):List<Scene> = script.split(Regex("\\n\\s*\\n|(?<=[.!?।])\\s+"))
    .map { it.trim() }.filter { it.isNotBlank() }.mapIndexed { i, line ->
        Scene("Scene ${i+1}", line, line, "Cinematic shot illustrating: $line. Reuse the same character reference and costume across every scene.")
    }

fun buildProjectText(name:String,ratio:String,scenes:List<Scene>):String = buildString {
    appendLine("AI VIDEO STUDIO PROJECT")
    appendLine("Name: $name")
    appendLine("Preferred aspect ratio: $ratio")
    appendLine("Scenes: ${scenes.size}")
    scenes.forEachIndexed { i,s ->
        appendLine("\nSCENE ${i+1}: ${s.title}")
        appendLine("VISUAL PROMPT: ${s.visualPrompt}")
        appendLine("HINDI NARRATION: ${s.narrationHi}")
        appendLine("ENGLISH NARRATION/SUBTITLE: ${s.narrationEn}")
        appendLine("ARTWORK URI: ${s.imageUri ?: "Not attached"}")
    }
}
