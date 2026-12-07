# YouTube Remote Architecture

## High-Level System Design

```text
+-----------------------------------+           Local Wi-Fi (LAN Only)           +-----------------------------------------+
|        Android App (Kotlin)       |  <======  WebSocket (JSON Protocol)  =====>  |   Chrome / Edge MV3 Browser Extension   |
|  - Jetpack Compose + Material 3   |           ws://<phone-lan-ip>:8765           |  - Service Worker WebSocket Client      |
|  - MVVM + Coroutines + StateFlow  |                                              |  - Token + 6-digit PIN Auth             |
|  - Embedded RFC-6455 WS Server    |                                              |  - chrome.tabs & chrome.scripting       |
|  - DataStore (Host Auth Token)    |                                              |  - Direct HTML5 YouTube Player Control  |
+-----------------------------------+                                              +-----------------------------------------+
```

## Security Boundaries

1. **Private LAN Only**: Embedded Android WebSocket upgrade requests from non-private/non-loopback IP addresses are immediately rejected (`403 Forbidden`).
2. **Pairing Authentication**: Browser extensions must authenticate using the active 6-digit PIN shown on Android (rate-limited after 5 failed attempts) or the paired 256-bit token issued after initial pairing.
3. **Strict URL & Command Allowlist**: Only validated commands and YouTube URLs (`youtube.com`, `m.youtube.com`, `music.youtube.com`, `youtu.be`) are executed inside YouTube tabs.
