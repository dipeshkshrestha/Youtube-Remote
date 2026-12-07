# YouTube Remote – Setup, IP Guide & Troubleshooting

## 1. Browser Extension Setup (Chrome & Microsoft Edge)

Control YouTube tabs in your **regular Chrome or Microsoft Edge window** over local Wi-Fi without running any standalone desktop server.

### Prerequisites
- **Google Chrome** (v116+) or **Microsoft Edge** (v116+) on Windows, macOS, or Linux
- **Android 8.0+** (API 26+) phone on the **same Wi-Fi network**

### Finding Your Android Phone IP & Port
- **Method A (Inside the Android App)**: Open **YouTube Remote** and tap **Connect**. Your **Phone Wi-Fi IP**, **Port (`8765`)**, and **6-digit PIN** are shown automatically.
- **Method B (Android System Settings)**: Open **Settings -> Network & internet (or Connections) -> Wi-Fi**, tap your connected network, and read **IP address** (IPv4). Default WebSocket listener port is **`8765`**.

### Finding Your Desktop IP & Checking Port `8765`
Checking your desktop IP verifies both devices are on the **same Wi-Fi subnet** (for example, both start with `192.168.1.x`):
- **Windows**: Open **Settings -> Network & internet -> Wi-Fi -> Hardware properties -> IPv4 address**, or run `ipconfig` and `netstat -ano | findstr 8765` in PowerShell/CMD.
- **macOS**: Open **System Settings -> Wi-Fi -> Details -> TCP/IP -> IP address**, or run `ipconfig getifaddr en0` and `lsof -i :8765` in Terminal.
- **Linux**: Run `hostname -I` and `ss -tnp | grep 8765` in Terminal.

### Installation & First Pairing
1. On your computer, open **`chrome://extensions`** (Google Chrome) or **`edge://extensions`** (Microsoft Edge).
2. Enable **Developer mode**, click **Load unpacked**, and select the **`browser-extension`** folder from this project.
3. Click the **YouTube Remote** icon in your browser toolbar, enter your **Phone Wi-Fi IP**, **Port (`8765`)**, and **6-digit PIN**, then click **Connect**.
4. You can open the built-in HTML tutorial anytime by clicking **IP & Setup Tutorial** inside the extension popup (`browser-extension/tutorial.html`) or inside the Android app's **Connect** / **Settings** screen.
5. Once paired, the extension saves a token locally (`chrome.storage.local`) and reconnects automatically on future sessions without re-entering the PIN.

*(To revoke previously paired browsers, open **Settings -> Reset Pairing Token & PIN** in the Android app.)*

---

## 2. Android Build & APK Generation

### Android Studio Build
1. Open the root project folder in **Android Studio** (AGP 9.x / Kotlin / JDK 17+).
2. Wait for Gradle Sync to finish.
3. Connect an Android 8.0+ (API 26+) device via USB debugging and click **Run (`app`)**.

### Command-Line Debug & Release APK Generation
```bash
# Build Debug APK
gradle :app:assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# Build Release APK (requires signing environment variables if using release keystore)
gradle :app:assembleRelease
```

---

## 3. Troubleshooting Guide

| Symptom | Likely Cause | Fix |
| --- | --- | --- |
| Extension cannot connect to Phone IP | Different Wi-Fi subnets or AP/client isolation enabled | Confirm both devices are on the same home/office Wi-Fi (not Guest Wi-Fi); tap Refresh IP on the Android Connect screen. |
| **Invalid 6-digit pairing PIN** | PIN was rotated or mistyped | Copy the current 6-digit PIN from the Android **Connect** screen and retry. |
| **No YouTube tab open** | No `youtube.com` tab exists in Chrome/Edge | Open any YouTube video tab in your browser (or use Search / Share from Android to open one automatically). |
| Listener paused on Android | Listener manually stopped or revoked | Tap **Start** on the Android **Connect** screen. |

---

## Developer

- **Dipesh Shrestha** — [dipesh.info.np](https://dipesh.info.np) · [github.com/dipeshkshrestha](https://github.com/dipeshkshrestha)
