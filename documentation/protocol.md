# YouTube Remote WebSocket JSON Protocol (v1.0.0)

## 1. Transport & Authentication Flow

- **Transport**: Local Wi-Fi WebSocket (`ws://<phone-lan-ip>:8765`), hosted by the Android app (`LocalWebSocketServer.kt`).
- **Client**: Chrome / Microsoft Edge Manifest V3 extension (`browser-extension/background.js`).
- **Access Restriction**: Non-private/public IP addresses are rejected on HTTP upgrade (`403 Forbidden`).

### Handshake Sequence

1. **Phone -> Extension (`hello`)**:
   ```json
   {
     "type": "hello",
     "protocolVersion": "1.0.0",
     "serverName": "Pixel 8",
     "authRequired": true,
     "authTimeoutMs": 15000
   }
   ```
2. **Extension -> Phone (`auth`)**:
   ```json
   {
     "type": "auth",
     "pin": "482910",
     "deviceName": "Google Chrome"
   }
   ```
   Or on subsequent automatic reconnects using the issued token:
   ```json
   {
     "type": "auth",
     "token": "<64-hex-token>",
     "deviceName": "Google Chrome"
   }
   ```
3. **Phone -> Extension (`auth_result`)**:
   ```json
   {
     "type": "auth_result",
     "success": true,
     "serverName": "Pixel 8",
     "token": "<64-hex-token>"
   }
   ```

## 2. Commands & Responses

### Request Format (Phone -> Extension)
```json
{
  "type": "command",
  "requestId": "unique-id",
  "action": "play_pause",
  "params": {}
}
```

### Response Format (Extension -> Phone)
```json
{
  "type": "response",
  "requestId": "unique-id",
  "success": true,
  "action": "play_pause",
  "result": {},
  "error": null
}
```

### Supported Actions

| Category | Action | Parameters |
| --- | --- | --- |
| System | `ping`, `get_server_status` | none |
| Playback | `play_pause`, `play`, `pause`, `next_video`, `previous_video` | none |
| Seek | `seek_forward`, `seek_backward` | `{ "seconds": 10 }` (optional) |
| Seek Absolute | `seek_to` | `{ "seconds": 125.5 }` |
| Audio | `volume_up`, `volume_down`, `mute`, `unmute` | none |
| Set Volume | `set_volume` | `{ "volume": 0..100 }` |
| Player UI | `fullscreen`, `toggle_subtitles`, `toggle_theater_mode`, `get_player_status` | none |
| Speed | `set_playback_speed` | `{ "speed": 0.25..2.0 }` |
| Tabs | `list_youtube_tabs` | none |
| Switch Tab | `select_youtube_tab` | `{ "tabId": "..." }` |
| Search | `search_youtube` | `{ "query": "..." }` |
| Select Video | `select_video` | `{ "videoId": "..." }` or `{ "url": "https://..." }` |
| Chapters & Queue | `get_chapters_and_queue` | none (returns `{ chapters: [...], queue: [...] }`) |

## 3. Extension-Push Events

Whenever browser playback state or active tab changes (and every ~1s during playback), the extension pushes:

```json
{
  "type": "event",
  "event": "player_status",
  "timestamp": "2026-12-02T12:00:00.000Z",
  "data": {
    "browserConnected": true,
    "cdpStatus": "extension",
    "activeTabId": "123",
    "youtubeTabs": [],
    "player": {
      "hasVideo": true,
      "playing": true,
      "paused": false,
      "currentTime": 42.1,
      "duration": 212.0,
      "volume": 80,
      "muted": false,
      "playbackSpeed": 1.0,
      "isFullscreen": false,
      "isTheaterMode": false,
      "subtitlesEnabled": false,
      "adPlaying": false,
      "title": "Video Title",
      "channelName": "Channel Name",
      "videoId": "dQw4w9WgXcQ",
      "thumbnailUrl": "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg"
    }
  }
}
```
