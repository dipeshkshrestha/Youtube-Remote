# YouTube Remote WebSocket JSON Protocol (v1.0.0)

## 1. Transport & Authentication Flow

- **Transport**: Local Wi-Fi WebSocket (`ws://<desktop-lan-ip>:<port>`)
- **Access Restriction**: Non-private/public IP addresses are rejected on HTTP upgrade (`403 Forbidden`).

### Handshake Sequence

1. **Server -> Client (`hello`)**:
   ```json
   {
     "type": "hello",
     "protocolVersion": "1.0.0",
     "serverName": "DESKTOP-PC",
     "authRequired": true,
     "authMethods": ["token", "pin"],
     "authTimeoutMs": 10000
   }
   ```
2. **Client -> Server (`auth`)** within 10 seconds:
   ```json
   {
     "type": "auth",
     "token": "<64-hex-token>",
     "deviceName": "Pixel 8"
   }
   ```
   Or using the 6-digit PIN:
   ```json
   {
     "type": "auth",
     "pin": "482910",
     "deviceName": "Pixel 8"
   }
   ```
3. **Server -> Client (`auth_result`)**:
   ```json
   {
     "type": "auth_result",
     "success": true,
     "clientId": "uuid",
     "serverName": "DESKTOP-PC",
     "protocolVersion": "1.0.0",
     "authMethod": "pin",
     "token": "<64-hex-token>"
   }
   ```

## 2. Commands & Responses

### Request Format
```json
{
  "type": "command",
  "requestId": "unique-id",
  "action": "play_pause",
  "params": {}
}
```

### Response Format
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
| System | `ping`, `get_server_status`, `disconnect` | none |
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

## 3. LAN Auto-Discovery (UDP Broadcast)

- **Port**: UDP `8766` (configurable via `discoveryPort` / `YT_REMOTE_DISCOVERY_PORT`)
- **Request**: Android broadcasts UTF-8 string `YT_REMOTE_DISCOVER_V1` on the local subnet.
- **Response** (sent only to private/loopback IPv4 addresses; never includes `token` or `pin`):
  ```json
  {
    "app": "youtube-remote",
    "version": 1,
    "serverName": "DESKTOP-PC",
    "host": "192.168.1.42",
    "hosts": ["192.168.1.42"],
    "port": 8765,
    "protocolVersion": "1.0.0"
  }
  ```

## 4. Server-Push Events

Whenever desktop playback state or active tab changes, the server broadcasts:

```json
{
  "type": "event",
  "event": "player_status",
  "timestamp": "2026-11-24T12:00:00.000Z",
  "data": {
    "browserConnected": true,
    "cdpStatus": "ready",
    "activeTabId": "tab-id",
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
