# AI Video Studio — Android starter

This is an Android Studio Kotlin + Jetpack Compose project.

## Included and working
- Mobile-first project dashboard and Create / Scenes / Audio / Export tabs
- Script entry and paragraph/sentence scene breakdown
- Editable per-scene visual prompts, Hindi narration and English narration/subtitle text
- Attach an image from Android storage to each scene
- On-device Android TextToSpeech preview in Hindi or English (voice quality depends on installed TTS engine)
- Export/share project notes

## Not yet included
This is a starter app, not a finished AI video generator. It does not yet generate AI artwork/video, render MP4, create a true mixed soundtrack, or export SRT. The UI labels these limitations clearly. Those features need a rendering engine (e.g. a maintained native Media3/FFmpeg integration), model/provider integration, and device testing. No API keys or paid services are bundled.

## Build
1. Install Android Studio (Ladybug or newer) and Android SDK 35.
2. Open this folder as a project.
3. Let Gradle sync.
4. Build > Build Bundle(s) / APK(s) > Build APK(s).
5. Install the debug APK on your Android phone.

Requirements: Android 8.0+ (API 26), internet is not required for the current project planner / TTS preview after voices are installed.

## Suggested next engineering milestone
Integrate a real video renderer and an optional local ComfyUI/remote provider adapter, then implement timeline composition, SRT generation, audio mixing, and MP4 export for both 1080x1920 and 1920x1080.
