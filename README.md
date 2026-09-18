# 🎵 morphvideoId — YouTube Music Video ID Broadcast Patch

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL%203.0-blue.svg)](LICENSE)
[![Java: 17+](https://img.shields.io/badge/Java-17%2B-orange.svg)](https://openjdk.org/)
[![Android: 8.0+](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-green.svg)](https://developer.android.com)
[![Platform: Termux%20%7C%20Linux%20%7C%20Windows](https://img.shields.io/badge/Platform-Termux%20%7C%20Linux%20%7C%20Windows-brightgreen.svg)](#-building-the-mpp)

A standalone, pure-bytecode **Morphe patch package (`.mpp`)** for YouTube Music that automatically broadcasts the currently playing track's `videoId` via Android system broadcast `Intent`s whenever a song begins or changes.

---

## ⚡ Pure Bytecode Patch (No Android SDK Required!)

This patch is implemented as a **Pure Bytecode Patch**. Rather than compiling an Android library with the Android Gradle Plugin (AGP) and Android SDK, it injects Smali instructions directly into YouTube Music's DEX bytecode.

### Key Highlights:
- ✅ **No Android SDK required** to build or compile.
- ✅ Builds in **~2 seconds** using only a standard Java JDK (`openjdk-17`).
- ✅ Fully buildable directly inside **Termux on Android**, as well as Windows, macOS, and Linux.
- ✅ Dynamically retrieves the runtime Application context using `android.app.ActivityThread.currentApplication()`.
- ✅ Logs playback events to Logcat under tag `MorpheBroadcast`.

---

## 📡 Broadcast Specification

Whenever YouTube Music starts or switches a track, the patch broadcasts the following `Intent`s:

### Intent Actions:
| Action | Description |
|---|---|
| `app.morphe.music.METADATA_CHANGED` | Primary Morphe metadata action |
| `com.google.android.apps.youtube.music.METADATA_CHANGED` | Compatibility action |
| `app.morphe.patches.music.VIDEO_ID_CHANGED` | Specialized video ID action |

### Intent Extras:
| Extra Key | Type | Example Value | Description |
|---|---|---|---|
| `videoId` | `String` | `"dQw4w9WgXcQ"` | The 11-character YouTube video ID |
| `video_id` | `String` | `"dQw4w9WgXcQ"` | Snake_case alternative for automation apps |
| `id` | `String` | `"dQw4w9WgXcQ"` | Short key alternative |
| `captionUrl` | `String` | `"https://www.youtube.com/api/timedtext?..."` | Authorized caption track timedtext URL (when available) |
| `caption_url` | `String` | `"https://www.youtube.com/api/timedtext?..."` | Snake_case alternative for caption track URL |
| `captionLang` | `String` | `"en"` | Language code of caption track |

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

## 📦 Using the Prebuilt `.mpp`

A prebuilt patch package is included in this repository:
- [`patches-1.0.0.mpp`](patches-1.0.0.mpp)

### Patching with Morphe / ReVanced CLI:
```bash
java -jar morphe-cli.jar patch \
  --patch-bundle patches-1.0.0.mpp \
  --out youtube-music-patched.apk \
  youtube-music.apk
```

### Compatible Package Info:
- **Package Name:** `com.google.android.apps.youtube.music`
- **Target App:** YouTube Music
- **Minimum SDK:** Android 8.0+ (API level 26)

---

## 🛠️ Building the `.mpp` from Source

### Prerequisites:
1. **Java JDK 17+** (`openjdk-17`)
2. **GitHub Personal Access Token (PAT)** with `read:packages` permission (required to fetch Morphe dependencies from GitHub Packages).

---

### Option A: Building in Termux on Android

```bash
# 1. Update packages and install OpenJDK 17 & Git
pkg update
pkg install openjdk-17 git -y

# 2. Clone the repository
git clone https://github.com/RaShuFernando/morphvideoId.git
cd morphvideoId

# 3. Export your GitHub Personal Access Token
export GITHUB_TOKEN="ghp_your_personal_access_token"

# 4. Make gradlew executable and build
chmod +x gradlew
./gradlew build --no-daemon
```

---

### Option B: Building on Linux or macOS

```bash
git clone https://github.com/RaShuFernando/morphvideoId.git
cd morphvideoId

export GITHUB_TOKEN="ghp_your_personal_access_token"
chmod +x gradlew
./gradlew build --no-daemon
```

---

### Option C: Building on Windows

#### PowerShell:
```powershell
git clone https://github.com/RaShuFernando/morphvideoId.git
cd morphvideoId

$env:GITHUB_TOKEN="ghp_your_personal_access_token"
.\gradlew.bat build --no-daemon
```

#### Command Prompt (cmd):
```cmd
git clone https://github.com/RaShuFernando/morphvideoId.git
cd morphvideoId

set GITHUB_TOKEN=ghp_your_personal_access_token
gradlew.bat build --no-daemon
```

---

### Build Output:
Upon a successful build, the generated patch package will be located at:
```
patches/build/libs/patches-1.0.0.mpp
```

---

## 📂 Project Structure

```
morphvideoId/
├── .gitignore                     # Git ignore configuration
├── patches-1.0.0.mpp              # Prebuilt patch package bundle
├── patches.json                   # Patch descriptor & compatibility info
├── patches-list.json              # Generated patch listing
├── settings.gradle.kts            # Project settings & Maven repositories
├── build.gradle.kts               # Root build script
├── gradle.properties              # Project version & JVM properties
├── gradlew / gradlew.bat          # Gradle wrapper scripts
├── gradle/
│   ├── libs.versions.toml         # Version catalog dependencies
│   └── wrapper/                   # Gradle wrapper distribution
└── patches/
    ├── build.gradle.kts           # Patch module configuration
    ├── stub/                      # Android stub module
    └── src/main/kotlin/app/morphe/patches/music/broadcast/
        ├── BroadcastVideoIdPatch.kt  # Bytecode patch & Smali injection
        ├── Constants.kt              # App compatibility & signature definitions
        └── Fingerprints.kt           # Method fingerprint matcher
```

---

## 📄 License

This project is licensed under the **GNU General Public License v3.0**, with additional GPL Section 7 requirements matching upstream Morphe guidelines. See the source files for copyright notices.
