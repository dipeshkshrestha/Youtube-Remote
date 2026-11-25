# YouTube Remote Architecture

## High-Level System Design

```text
+-----------------------------------+           Local Wi-Fi (LAN Only)           +-----------------------------------------+
|        Android App (Kotlin)       |  <======  WebSocket (JSON Protocol)  =====>  |     Desktop Server (Node.js LTS)        |
|  - Jetpack Compose + Material 3   |           ws://<lan-ip>:8765                 |  - WebSocketGateway (ws + IP filter)    |
|  - MVVM + Coroutines + StateFlow  |                                              |  - PairingManager (QR + 6-digit PIN)    |
|  - OkHttp WebSocket + Reconnect   |                                              |  - CommandHandler (Allowlisted JSON)    |
|  - QR Scanner (ZXing/CameraX)     |                                              |  - BrowserManager (CDP - Phase 2)       |
|  - DataStore (Paired Host/Token)  |                                              |  - YouTubeController (HTML5 - Phase 3)  |
+-----------------------------------+                                              +-----------------------------------------+
                                                                                                      |
                                                                                            Chrome DevTools Protocol
                                                                                              (localhost:9222)
                                                                                                      v
                                                                                   +-----------------------------------------+
                                                                                   |   Chrome / Microsoft Edge on Windows    |
                                                                                   |   - Existing YouTube Tab                |
                                                                                   +-----------------------------------------+
```

## Security Boundaries

1. **Local Network Only**: WebSocket upgrade requests from non-private/non-loopback IP addresses are immediately rejected (`403 Forbidden`).
2. **Pairing Authentication**: Clients must authenticate within 10 seconds using a cryptographically random 256-bit pairing token (from the QR code) or a 6-digit PIN (rate-limited after 5 failed attempts).
3. **Loopback-Only Companion UI**: The HTTP companion status UI (`http://127.0.0.1:8765`) rejects requests from any non-loopback IP so pairing secrets are never exposed over HTTP on the LAN.
4. **Strict Command Allowlist**: Every incoming WebSocket command is validated against a fixed set of actions and parameter schemas—no shell access or arbitrary evaluation is exposed.

## Phased Build Plan

- **Phase 1 (Current)**: Desktop Node.js WebSocket server, LAN IP detection, pairing token/PIN/QR generation, authentication, command validation, localhost companion dashboard, and automated tests.
- **Phase 2**: Chrome/Edge detection on Windows, safe CDP attachment to existing debugging-enabled sessions (plus dedicated profile launch option), and YouTube tab discovery.
- **Phase 3**: Dedicated YouTube HTML5 player controller (play/pause, seek, volume, mute, speed, fullscreen, theater, captions, next/previous).
- **Phase 4–7**: Android Jetpack Compose app, QR pairing, search & video selection, real-time playback sync, and adaptive UI.
- **Phase 8**: End-to-end verification, documentation, and APK/release preparation.
