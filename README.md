# YouTube Remote (Android + Chrome/Edge Browser Extension)

Wireless remote-control system for controlling YouTube running in **Google Chrome** or **Microsoft Edge** directly from your Android phone over local Wi-Fi—no desktop server or `--remote-debugging-port` required.

## Quick Start

1. **Install the Browser Extension**:
   - Open `chrome://extensions` (Google Chrome) or `edge://extensions` (Microsoft Edge) and turn ON **Developer mode**.
   - Click **Load unpacked** and select the project's `browser-extension/` folder.
2. **Connect from Android**:
   - Open **YouTube Remote** on your Android phone (on the same Wi-Fi network) and tap **Connect** to view your **Phone Wi-Fi IP**, **Port (`8765`)**, and **6-digit PIN**.
   - Click the **YouTube Remote** extension icon in Chrome or Edge, enter those pairing details once, and click **Connect**. Your browser saves a local token and reconnects automatically afterward.

## Project Structure

- `app/` — Native Android Jetpack Compose + Material 3 app (Kotlin, MVVM, Coroutines/Flow, embedded RFC-6455 WebSocket host, Jetpack DataStore, Coil)
- `browser-extension/` — Chrome & Microsoft Edge Manifest V3 extension that connects outbound to the Android app over LAN WebSocket and controls YouTube tabs via `chrome.tabs` and `chrome.scripting`
- `documentation/` — Architecture (`architecture.md`), WebSocket JSON protocol (`protocol.md`), and setup/troubleshooting guide (`setup-guide.md`)

See `documentation/setup-guide.md` and `browser-extension/README.md` for full setup, APK build, and troubleshooting instructions.
