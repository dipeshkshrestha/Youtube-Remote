# YouTube Remote

Control YouTube playing in **Google Chrome** or **Microsoft Edge** directly from your **Android phone** over your local Wi-Fi network—with **no standalone desktop server**, **no terminal commands**, and **no `--remote-debugging-port` flags** required.

The Android app embeds a private, LAN-only RFC-6455 WebSocket host, and the lightweight Manifest V3 browser extension connects directly to your phone over Wi-Fi to control your active YouTube tabs in real time.

---

## Downloads

Ready-to-use binaries are available in two places:

1. **GitHub Releases (Public)** — Automatically built and published on every push to `main`/`master` via `.github/workflows/build-apk.yml`:
   - **`YouTube-Remote.apk`** — Installable Android APK (Android 8.0+ / API 26+)
   - **`youtube-remote-browser-extension.zip`** — Browser extension archive for Google Chrome & Microsoft Edge
2. **Pre-packaged inside this repository (`downloads/`)**:
   - `downloads/YouTube-Remote.apk`
   - `downloads/youtube-remote-browser-extension.zip`

---

## Features

### Android Remote App (`app/`)
- **Embedded Local WebSocket Server (`LocalWebSocketServer.kt`)**: Listens on port `8765` for private Wi-Fi LAN connections only (rejects public IPs with `403 Forbidden`) with 6-digit PIN pairing, rate-limiting after 5 failed attempts, and persistent token authentication.
- **Full Playback Control Deck**: Play/Pause, Next/Previous video, configurable Seek Forward/Backward (`5s`, `10s`, `15s`, `30s`), and interactive timeline scrubbing.
- **Live Now Playing Sync**: Displays current video thumbnail, title, channel name, elapsed/total duration, buffering state, and live browser status updates.
- **Audio & Display Toggles**: Volume slider, Mute/Unmute, hardware phone volume-key control, Fullscreen, Theater Mode, Captions/Subtitles (`CC`), and Playback Speed (`0.5x` – `2.0x`).
- **YouTube Search & Tab Switcher**: Top-bar Search modal to query YouTube and launch videos directly in your desktop browser, plus multi-tab switching across open YouTube tabs.
- **Chapters & Up Next Queue**: Inspect video chapters to jump directly to timestamps and browse/play Up Next videos.
- **Share to Browser**: Share any `youtube.com`, `youtu.be`, or Shorts link from Android directly to your connected Chrome/Edge tab.
- **Lock-Screen Media Controls & Sleep Timer**: Persistent `MediaSession` notification (`RemoteMediaService`) for lock-screen playback, customizable sleep timer, haptic feedback, Keep Screen On, and dark/light Material 3 themes.
- **Built-in IP & Setup Tutorial (`TutorialScreen.kt`)**: Shows live detected Phone Wi-Fi IP + Port and step-by-step Android/Desktop IP & port discovery commands.

### Chrome & Microsoft Edge Extension (`browser-extension/`)
- **Manifest V3 Service Worker (`background.js`)**: Runs in Chrome 116+ and Edge 116+ with persistent WebSocket keepalive and automatic reconnection using saved tokens (`chrome.storage.local`).
- **Direct Page Control**: Executes playback, seek, volume, speed, fullscreen, theater mode, captions, search, chapters, and queue commands cleanly in active YouTube tabs (`chrome.tabs` + `chrome.scripting`).
- **Built-in HTML Tutorial (`tutorial.html`)**: Click **IP & Setup Tutorial** inside the extension popup to open an interactive setup & IP/port discovery guide in a browser tab.

---

## Installation & Setup

### Step 1: Install the Android App
1. Download `YouTube-Remote.apk` (from **Releases** or `downloads/YouTube-Remote.apk`) onto your Android 8.0+ phone and install it (allow installing unknown apps from your browser/file manager if prompted).
2. Connect your phone to your home or office Wi-Fi network.
3. Open **YouTube Remote** and tap **Connect** to view your **Phone Wi-Fi IP**, **Port (`8765`)**, and **6-digit Pairing PIN**.

### Step 2: Install the Browser Extension (Chrome or Edge)
1. Download `youtube-remote-browser-extension.zip` (from **Releases** or `downloads/`) and unzip it—or use the `browser-extension/` folder directly.
2. Open **`chrome://extensions`** in Google Chrome (or **`edge://extensions`** in Microsoft Edge).
3. Turn ON **Developer mode**.
4. Click **Load unpacked** and select the unzipped **`browser-extension`** folder.
5. *(Recommended)* Pin **YouTube Remote Controller** to your browser toolbar.

### Step 3: Pair Once
1. Make sure your PC and Android phone are on the **same Wi-Fi network** (avoid Guest Wi-Fi or VPNs during pairing).
2. Open any YouTube video tab in Chrome or Edge.
3. Click the **YouTube Remote** extension icon, enter your Android **Phone Wi-Fi IP**, **Port (`8765`)**, and **6-digit PIN**, then click **Connect**.
4. Once paired, the extension saves an authentication token locally and reconnects automatically on future launches without re-entering the PIN.

*(To revoke previously paired browsers, open **Settings -> Reset Pairing Token & PIN** in the Android app.)*

---

## How to Find Android & Desktop IP and Port

### Finding Android IP & Port
- **Method A (Fastest — Inside App)**: Open **YouTube Remote** -> tap **Connect**. Your Phone Wi-Fi IP, Port **`8765`**, and current 6-digit PIN appear at the top with 1-tap Copy buttons.
- **Method B (Android System Settings)**: Go to **Settings -> Network & internet (or Connections) -> Wi-Fi -> tap your connected network -> IP address** (IPv4, e.g., `192.168.1.25`). The WebSocket listener uses port **`8765`**.

### Finding Desktop IP & Checking Port `8765`
You always enter your **Android Phone's IP** into the extension popup. Checking your computer's IP ensures both devices share the same Wi-Fi subnet (for example, both `192.168.1.x`):
- **Windows**: Open **Settings -> Network & internet -> Wi-Fi -> Hardware properties -> IPv4 address**, or run in CMD/PowerShell:
  ```powershell
  ipconfig
  netstat -ano | findstr 8765
  ```
- **macOS**: Open **System Settings -> Wi-Fi -> Details -> TCP/IP -> IP address**, or run in Terminal:
  ```bash
  ipconfig getifaddr en0
  lsof -i :8765
  ```
- **Linux**: Run in Terminal:
  ```bash
  hostname -I
  ss -tnp | grep 8765
  ```

---

## Project Structure

```text
.
├── app/                         # Native Android Kotlin + Jetpack Compose + Material 3 app
│   └── src/main/java/com/example/
│       ├── data/                # Jetpack DataStore preferences & pairing token storage
│       ├── model/               # UI, connection, playback, tab, search, chapter/queue models
│       ├── network/             # Embedded RFC-6455 WebSocket server, protocol parser, Wi-Fi IP finder
│       ├── remote/              # Command manager & shared container
│       ├── service/             # Foreground MediaSession notification service
│       ├── ui/                  # Compose screens (Remote, Connect, Settings, Tutorial) & components
│       └── viewmodel/           # MVVM state management & sleep timer / search logic
├── browser-extension/           # Chrome & Microsoft Edge Manifest V3 extension
│   ├── manifest.json            # MV3 extension manifest (Chrome/Edge 116+)
│   ├── background.js            # WebSocket client, keepalive, auth & YouTube tab controller
│   ├── popup.html / .css / .js  # Extension popup UI for IP/port/PIN pairing & tab switching
│   ├── tutorial.html / .css / .js # Built-in HTML setup & IP/port discovery tutorial page
│   └── icons/                   # 16px, 48px, 128px extension icons
├── downloads/                   # Pre-built APK & Extension ZIP ready for direct download
├── documentation/               # Architecture, JSON protocol spec, and troubleshooting guide
└── .github/workflows/           # CI workflow that builds APK/ZIP and publishes public Releases
```

---

## Building from Source

### Android Studio
1. Open the root project folder in **Android Studio** (AGP 9.x, Kotlin, JDK 17+).
2. Let Gradle Sync finish, then click **Run (`app`)**.

### Command Line (Gradle)
```bash
# Build Debug APK
gradle :app:assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# Run unit tests
gradle :app:testDebugUnitTest --tests com.example.RemoteValidationTest --tests com.example.ExampleUnitTest

# Build Release APK (with release signing env vars configured)
gradle :app:assembleRelease
```

---

## Troubleshooting

| Issue | Likely Cause | Fix |
| --- | --- | --- |
| Extension fails to connect | Different Wi-Fi networks, Guest Wi-Fi, or active VPN | Put phone and PC on the same Wi-Fi SSID, pause VPNs, and tap Refresh IP in the Connect screen. |
| **Invalid 6-digit pairing PIN** | PIN changed or mistyped | Check the current PIN on the Android **Connect** screen or tap **New PIN**. |
| **No YouTube tab open** | No `youtube.com` tab is open in Chrome/Edge | Open any YouTube video tab (or share/search a video from Android to launch one). |
| Listener shows **Paused** | Listener was stopped or token was reset | Tap **Start** on the Android **Connect** screen. |

---

## Developer

- **Dipesh Shrestha**
- Website: [dipesh.info.np](https://dipesh.info.np)
- GitHub: [github.com/dipeshkshrestha](https://github.com/dipeshkshrestha)

See `documentation/architecture.md`, `documentation/protocol.md`, and `documentation/setup-guide.md` for technical details.
