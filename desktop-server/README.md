# YouTube Remote – Desktop Server

Lightweight Node.js WebSocket server and Chrome DevTools Protocol (CDP) controller for pairing an Android device over local Wi-Fi and controlling YouTube in Chrome or Microsoft Edge.

## Requirements

- **Windows 10 / 11** (or macOS/Linux for development)
- **Node.js LTS** (v18+ or v20/v22 LTS)

## Installation

```bash
cd desktop-server
npm install
```

## Running the Server

### Standard Mode (Terminal QR + Local Companion Dashboard)

```bash
npm start
```

The terminal displays:
- Computer name
- Primary local Wi-Fi IPv4 address (plus all detected local IPv4s)
- WebSocket URL (`ws://<local-ip>:8765`)
- 6-digit Pairing PIN
- Terminal QR code for scanning with Android
- Localhost companion dashboard URL: `http://127.0.0.1:8765` (accessible only from the desktop machine itself)

### Windows System Tray Mode (Recommended for Daily Use)

Run `start-tray.bat` (or `tray.ps1`) to run the server in the background with a red YouTube Remote icon in the Windows notification tray. Right-click the tray icon to open the QR pairing dashboard (`http://127.0.0.1:8765`), view your pairing PIN/IP balloon notification, or cleanly stop the server.

### Headless Mode (CLI Only)

```bash
npm run start:headless
```

### Custom Port

```bash
node src/server.js --port=9000
```

Or set environment variables:

```powershell
$env:YT_REMOTE_PORT="9000"
npm start
```

## Windows Firewall Note

When starting Node.js on Windows for the first time, allow **Private networks** (your home/office Wi-Fi) in the Windows Defender Firewall prompt so your Android phone can reach port `8765` (or your configured port). Do **not** expose this port on Public networks or forward it on your router.

## Running Automated Tests

```bash
npm test
```

## Testing WebSocket Connectivity from Another Device on the Same Wi-Fi

1. Start the server on your Windows machine:
   ```bash
   npm start
   ```
2. Note the **Primary IPv4** (for example `192.168.1.42`), **Port** (`8765`), and **Pairing PIN** (for example `482910`).
3. Ensure your phone or second laptop is on the **same Wi-Fi network** (and guest/AP isolation is disabled on the router).
4. From another device (using `websocat`, `wscat`, or a WebSocket test client), connect to `ws://192.168.1.42:8765`:
   ```bash
   npx wscat -c ws://192.168.1.42:8765
   ```
5. After receiving the `hello` message, send the authentication message using the 6-digit PIN printed in the desktop terminal:
   ```json
   {"type":"auth","pin":"482910","deviceName":"Test Device"}
   ```
6. After receiving `{"type":"auth_result","success":true,...}`, test a ping command:
   ```json
   {"type":"command","requestId":"test-1","action":"ping"}
   ```
7. Expected response:
   ```json
   {"type":"response","requestId":"test-1","success":true,"action":"ping","result":{"pong":true,...},"error":null}
   ```

## Phase 2: Browser Detection & YouTube Tab Discovery (CDP)

YouTube Remote uses the **Chrome DevTools Protocol (CDP)** over `127.0.0.1:9222` (configurable with `--cdp-port=9222`) to inspect and control an open YouTube tab in Google Chrome or Microsoft Edge without installing a browser extension.

### Why Ordinary Browser Windows Cannot Be Attached Automatically

For security, standard Chrome and Microsoft Edge sessions launched normally from the Windows Start Menu do **not** open a remote debugging port. Because of this browser security boundary:

- The desktop server **never** kills or restarts your existing Chrome/Edge windows and **never** alters your default browser profile.
- Instead, you have two safe options:
  1. **One-click Dedicated Window (Recommended)**: Open `http://127.0.0.1:8765` on your desktop and click **Launch Dedicated Google Chrome** or **Launch Dedicated Microsoft Edge**. This opens a separate browser window using an isolated profile directory (`%LOCALAPPDATA%\YouTubeRemote\Profiles\<browser>`) with `--remote-debugging-port=9222 --remote-debugging-address=127.0.0.1`, keeping all your existing tabs and profiles untouched.
  2. **Manual Shortcut Launch**: Start Chrome or Edge yourself with remote debugging enabled on localhost:
     ```powershell
     & "C:\Program Files\Google\Chrome\Application\chrome.exe" --remote-debugging-port=9222 --remote-debugging-address=127.0.0.1 --user-data-dir="$env:LOCALAPPDATA\YouTubeRemote\Profiles\chrome"
     ```

### Testing Tab Discovery Over WebSocket

Once a debugging-enabled Chrome or Edge window has one or more YouTube tabs open, send from an authenticated WebSocket client:

```json
{"type":"command","requestId":"tabs-1","action":"list_youtube_tabs"}
```

To switch which open YouTube tab is controlled:

```json
{"type":"command","requestId":"tabs-2","action":"select_youtube_tab","params":{"tabId":"<tabId-from-list>"}}
```

## Playback Control & Real-Time Synchronization

- Interacts directly with the YouTube HTML5 `<video>` element and visible player controls via `src/youtube-controller.js`.
- Supports `play_pause`, `play`, `pause`, `seek_forward`, `seek_backward`, `seek_to`, `volume_up`, `volume_down`, `set_volume`, `mute`, `unmute`, `next_video`, `previous_video`, `fullscreen`, `set_playback_speed`, `toggle_subtitles`, `toggle_theater_mode`, `search_youtube`, `select_video`, and `get_player_status`.
- `src/status-monitor.js` emits `player_status` WebSocket push events whenever playback state changes on the desktop (including manual keyboard/mouse interactions) while at least one authenticated Android client is connected.


