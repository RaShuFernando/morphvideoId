# 🎵 morphvideoId — YouTube Music Video ID Broadcast Patch

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL%203.0-blue.svg)](LICENSE)
[![Java: 21+](https://img.shields.io/badge/Java-21%2B-orange.svg)](https://openjdk.org/)
[![Android: 8.0+](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-green.svg)](https://developer.android.com)
[![Morphe Patches: v2.7.0+](https://img.shields.io/badge/Morphe%20Patches-v2.7.0%2B-7B61FF.svg)](https://github.com/MorpheApp/morphe-patches/releases/tag/v2.7.0)
[![YouTube Music: 9.35.54](https://img.shields.io/badge/YouTube%20Music-9.35.54-FF0000.svg)](https://www.apkmirror.com/apk/google-inc/youtube-music/youtube-music-9-35-54-release/)

A standalone, pure-bytecode **Morphe patch package (`.mpp`)** for YouTube Music that broadcasts the currently playing track's `videoId` via Android system broadcast `Intent`s whenever a song begins or changes.

Compatible with **Morphe Patches v2.7.0** and **YouTube Music 9.35.54** (the latest non-experimental YouTube Music version supported by Morphe v2.7.0).

---

## ⚡ Pure Bytecode Patch (No Android SDK Required!)

This patch is implemented as a **Pure Bytecode Patch**. Rather than compiling an Android library with the Android Gradle Plugin (AGP) and Android SDK, it injects Smali instructions directly into YouTube Music's DEX bytecode.

### Key Highlights:
- ✅ **No Android SDK required** to build or install.
- ✅ Builds with a standard **Java 21 JDK** using the official Morphe patches Gradle plugin.
- ✅ Dynamically retrieves the runtime Application context using `android.app.ActivityThread.currentApplication()`.
- ✅ Logs playback events to Logcat under tag `MorpheBroadcast`.

---

## 📡 Broadcast Specification

Whenever YouTube Music starts or switches a track, the patch broadcasts the following `Intent`s:

### Intent Actions:
| Action | Description |
|---|---|
| `app.morphe.music.METADATA_CHANGED` | Primary metadata action |
| `com.google.android.apps.youtube.music.METADATA_CHANGED` | Compatibility action |
| `app.morphe.patches.music.VIDEO_ID_CHANGED` | Specialized video ID action |

### Intent Extras:
| Extra Key | Type | Example Value | Description |
|---|---|---|---|
| `videoId` | `String` | `"dQw4w9WgXcQ"` | The 11-character YouTube video ID |
| `video_id` | `String` | `"dQw4w9WgXcQ"` | Snake_case alternative for automation apps |
| `id` | `String` | `"dQw4w9WgXcQ"` | Short key alternative |

### Versa compatibility
The patch also sends an explicit broadcast to package `com.overlaylyrics.app` (Versa) using the primary action and the same extras. This is needed because Android 8+ does not deliver implicit broadcasts to manifest-declared receivers; Versa's `MorpheMetadataReceiver` still gets the video ID reliably.

---

## 📱 How to Receive Broadcasts in Other Apps

### 1. Android App (Kotlin / Java)

#### Register in `AndroidManifest.xml` (or dynamically):
```xml
<receiver
    android:name=".MusicBroadcastReceiver"
    android:exported="true">
    <intent-filter>
        <action android:name="app.morphe.music.METADATA_CHANGED" />
        <action android:name="com.google.android.apps.youtube.music.METADATA_CHANGED" />
        <action android:name="app.morphe.patches.music.VIDEO_ID_CHANGED" />
    </intent-filter>
</receiver>
```

> **Android 8+ note:** Implicit broadcasts are not delivered to manifest-declared receivers on Android 8.0 and newer. Register your receiver dynamically, or make the sender target your package explicitly.

#### Kotlin Receiver:
```kotlin
class MusicBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val videoId = intent.getStringExtra("videoId")
            ?: intent.getStringExtra("video_id")
            ?: intent.getStringExtra("id")

        if (!videoId.isNullOrBlank()) {
            Log.d("MusicReceiver", "Now playing YouTube Video ID: $videoId")
            // Fetch synchronized lyrics, scrobble, update status, etc.
        }
    }
}
```

#### Dynamic Registration in an Activity or Service:
```kotlin
val filter = IntentFilter().apply {
    addAction("app.morphe.music.METADATA_CHANGED")
    addAction("com.google.android.apps.youtube.music.METADATA_CHANGED")
    addAction("app.morphe.patches.music.VIDEO_ID_CHANGED")
}

val receiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val videoId = intent?.getStringExtra("videoId")
        println("Video ID received: $videoId")
    }
}

// Android 13+ (API 33+) flag: Context.RECEIVER_EXPORTED
if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
} else {
    context.registerReceiver(receiver, filter)
}
```

---

### 2. Automation Apps (Tasker / MacroDroid / Automate)

- **Event:** Intent Received
- **Action:** `app.morphe.music.METADATA_CHANGED`
- **Variables:** Access `%videoId`, `%video_id`, or `%id`

---

## 📦 Using the Patch

Download the latest `.mpp` from [Releases](../../releases/latest) (or `patches-2.0.0.mpp` from this repository).

### With Morphe Manager / Morphe Desktop (GUI)
1. Download YouTube Music **9.35.54** (arm64-v8a nodpi APK is the build used for testing).
2. In **Sources**, tap **+ → Remote** and add:
   ```
   https://github.com/RaShuFernando/morphvideoId
   ```
   Morphe Manager reads `patches-bundle.json` from this repository and downloads the `.mpp` from the latest release. You can also download `patches-2.0.0.mpp` from [Releases](../../releases/latest) and add it with **+ → Local**.
3. Keep the pre-installed official Morphe Patches source enabled alongside this source.
4. Select the `Broadcast video ID` patch and patch YouTube Music.

> Do not paste the release tag page URL (`.../releases/tag/v2.0.0`) as a source. Use the repository URL above or a direct `.mpp` file from **+ → Local**.

### With Morphe Desktop CLI:
```bash
java -jar morphe-desktop-*-all.jar patch \
  -p patches-2.7.0.mpp \
  -p patches-2.0.0.mpp \
  youtube-music-9.35.54.apk
```

### Compatible Package Info:
- **Package Name:** `com.google.android.apps.youtube.music`
- **Target App:** YouTube Music
- **Supported Version:** `9.35.54` (versionCode `93554240`)
- **Minimum SDK:** Android 8.0+ (API level 26)

---

## 🛠️ Building the `.mpp` from Source

### Prerequisites:
1. **Java JDK 21** (`openjdk-21`)
2. Git

No GitHub token or GitHub Packages access is required.

```bash
git clone https://github.com/RaShuFernando/morphvideoId.git
cd morphvideoId

# Build the .mpp (also runs the Android API compatibility check)
./gradlew :patches:buildAndroid --no-daemon

# Optional: regenerate patches-list.json
./gradlew :patches:generatePatchesList --no-daemon
```

### Build Output:
```
patches/build/libs/patches-2.0.0.mpp
```

---

## 📂 Project Structure

```
morphvideoId/
├── .gitignore
├── LICENSE
├── NOTICE
├── README.md
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradlew / gradlew.bat
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
├── patches/
│   ├── build.gradle.kts
│   └── src/main/kotlin/
│       ├── app/morphe/patches/music/broadcast/
│       │   ├── BroadcastVideoIdPatch.kt  # Bytecode patch & Smali injection
│       │   ├── Constants.kt              # App compatibility & signature definitions
│       │   └── Fingerprints.kt           # Method fingerprint matcher
│       └── util/
│           └── PatchListGenerator.kt     # Generates patches-list.json
└── patches-list.json                     # Generated patch listing
```

---

## 📄 License

This project is licensed under the **GNU General Public License v3.0**, with additional GPL Section 7 requirements matching upstream Morphe guidelines. See `LICENSE` and `NOTICE` for details.
