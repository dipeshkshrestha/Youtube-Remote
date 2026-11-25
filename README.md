# YouTube Remote (Android + Windows Desktop Server)

Wireless remote-control system for controlling YouTube running in an existing Chrome or Microsoft Edge tab on Windows from an Android phone over local Wi-Fi.

## Project Structure

- `app/` — Native Android Jetpack Compose + Material 3 app (Kotlin, MVVM, Coroutines/Flow, OkHttp WebSocket, CameraX + ZXing QR Scanner, Jetpack DataStore, Coil)
- `desktop-server/` — Lightweight Node.js LTS WebSocket server + Chrome DevTools Protocol (CDP) controller + localhost companion dashboard
- `documentation/` — Architecture (`architecture.md`), WebSocket JSON protocol (`protocol.md`), and Windows/Android setup & troubleshooting guide (`setup-guide.md`)

## Quick Start

1. **Start the Desktop Server**:
   ```bash
   cd desktop-server
   npm install
   npm start
   ```
2. **Attach a Debugging-Enabled Browser**:
   Open `http://127.0.0.1:8765` on your desktop and click **Launch Dedicated Google Chrome** or **Launch Dedicated Microsoft Edge** (keeps your normal browser windows and profiles untouched).
3. **Run the Android App**:
   Open the project in Android Studio (or build with `gradle :app:assembleDebug`), tap **Connect**, and scan the desktop QR code or enter your desktop's IP, port, and 6-digit PIN.

See `documentation/setup-guide.md` for full build, APK generation, testing, and troubleshooting instructions.
