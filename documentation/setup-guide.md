# YouTube Remote – Setup, Build & Troubleshooting Guide

## 1. Windows Desktop Server Setup

### Prerequisites
- Windows 10 or Windows 11
- **Node.js LTS** (v18+ or v20/v22 LTS)
- **Google Chrome** or **Microsoft Edge** installed on the desktop
- Android phone and Windows PC connected to the **same Wi-Fi network**

### Installation & First Run
1. Open PowerShell or Command Prompt in the `desktop-server` folder:
   ```powershell
   cd desktop-server
   npm install
   npm start
   ```
2. **Windows Defender Firewall**: When prompted on first launch, allow Node.js on **Private networks** (your home/office Wi-Fi) so your Android phone can reach port `8765`. Keep **Public networks** unchecked.
3. Note the **Primary IPv4**, **WebSocket Port**, **Pairing PIN**, and **QR code** printed in the terminal.
4. Open the localhost companion dashboard at `http://127.0.0.1:8765` on your Windows PC for a graphical QR code, connected device list, and browser controls.

### Tray Wrapper, Headless Mode & Custom Ports
```powershell
# Launch quietly in the Windows System Tray (double-click tray icon for QR dashboard)
.\start-tray.bat

# Run without the localhost web dashboard
npm run start:headless

# Run on a custom WebSocket port and custom Chrome DevTools port
node src/server.js --port=9000 --cdp-port=9223
```
*(Android LAN Auto-Discovery also uses UDP port `8766` on Private Wi-Fi networks.)*

### Attaching Chrome or Microsoft Edge Safely (CDP)
Ordinary browser windows launched from the Windows Start Menu do **not** open a remote debugging port (`9222`) for security.
- The desktop server **never** closes your existing browser windows or modifies your default profile.
- **Recommended**: In `http://127.0.0.1:8765`, click **Launch Dedicated Google Chrome** or **Launch Dedicated Microsoft Edge**. This opens a separate browser window with `--remote-debugging-port=9222 --remote-debugging-address=127.0.0.1` and an isolated profile (`%LOCALAPPDATA%\YouTubeRemote\Profiles\<browser>`).
- **Manual Alternative**:
  ```powershell
  & "C:\Program Files\Google\Chrome\Application\chrome.exe" --remote-debugging-port=9222 --remote-debugging-address=127.0.0.1 --user-data-dir="$env:LOCALAPPDATA\YouTubeRemote\Profiles\chrome" https://www.youtube.com
  ```

### Optional: Launch at Windows Startup
Run `.\install-startup.ps1` (or create a shortcut in `%APPDATA%\Microsoft\Windows\Start Menu\Programs\Startup`) to launch the server automatically when signing into Windows.

---

## 2. Android Build & APK Generation

### Android Studio Build
1. Open the root project folder in **Android Studio** (AGP 9.x / Kotlin / JDK 17+).
2. Wait for Gradle Sync to finish.
3. Connect an Android 8.0+ (API 26+) device via USB debugging or run on an emulator on the same network.
4. Click **Run (`app`)**.

### Command-Line Debug & Release APK Generation
```bash
# Build Debug APK
gradle :app:assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# Build Release APK (requires signing environment variables if using release keystore)
gradle :app:assembleRelease

# Build Android App Bundle (AAB)
gradle :app:bundleRelease
```

---

## 3. Pairing Your Android Phone

1. Open **YouTube Remote** on Android and tap **Connect**.
2. Tap **Scan QR Code**, allow **Camera** permission, and point at the QR code in the desktop terminal or `http://127.0.0.1:8765`.
3. Alternatively, enter the desktop **IP Address**, **Port** (`8765`), and **6-digit Pairing PIN** manually.
4. Once paired, the app saves the desktop host, port, and cryptographic token in Jetpack DataStore for automatic reconnection on future launches.

---

## 4. End-to-End Testing Checklist

1. **Same Wi-Fi Connectivity**: Confirm Android and Windows are on the same subnet and AP/client isolation is disabled on the router.
2. **QR Pairing**: Scan desktop QR -> verify header shows **Connected** and your desktop hostname.
3. **Invalid Pairing Token / PIN**: Enter a wrong 6-digit PIN -> verify **Authentication failed** banner appears clearly without crashing.
4. **WebSocket Disconnection & Recovery**: Toggle Wi-Fi off/on on Android -> verify status switches to **Reconnecting** and recovers automatically.
5. **Desktop Server Restart**: Stop and restart `desktop-server` -> verify Android recovers (with saved token if same session, or prompts to re-pair when token rotated).
6. **YouTube Tab Not Open**: Close all YouTube tabs in the debugging browser -> verify server reports `no_youtube_tab` and guidance message.
7. **Multiple YouTube Tabs**: Open two YouTube tabs -> tap **Tabs** on Android -> switch active tab and verify playback commands target the selected tab.
8. **Browser Closed**: Close the dedicated Chrome/Edge window -> verify Android shows clear browser-not-attached guidance rather than crashing.
9. **Play / Pause / Seek / Volume / Speed / Fullscreen / Theater / Subtitles**: Verify each remote button updates both the desktop video and Android UI.
10. **Manual Desktop Sync**: Press Spacebar or drag volume/seek on the desktop browser -> verify Android UI updates within ~1 second.
11. **YouTube Search & Select**: Enter a query in Android **Search YouTube**, tap a result -> verify the controlled desktop tab navigates and starts playing the selected video.

---

## 5. Troubleshooting Guide

| Symptom | Likely Cause | Fix |
| --- | --- | --- |
| Android stays in **Connecting** then fails | Windows Firewall blocking Node.js or different Wi-Fi networks | Allow `node.exe` on Private networks in Windows Firewall; confirm both devices are on the same Wi-Fi SSID (not Guest Wi-Fi). |
| **Authentication failed** after server restart | Server generates a fresh pairing token and PIN on every start | Tap **Connect**, scan the new QR code, or enter the new 6-digit PIN. |
| **No debugging-enabled Chrome or Edge session detected** | Browser was started normally without `--remote-debugging-port=9222` | Click **Launch Dedicated Google Chrome/Edge** in `http://127.0.0.1:8765`. |
| **Tab does not expose a CDP WebSocket debugger URL** | Chrome DevTools (`F12`) is open on that specific YouTube tab | Close the DevTools panel on the YouTube tab so the server can attach. |
| QR scanner doesn't open | Camera permission denied | Tap **Open App Settings** on the scanner prompt or enter IP + 6-digit PIN manually. |
