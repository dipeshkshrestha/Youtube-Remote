package com.example.remote

import com.example.model.BrowserStatusSnapshot
import com.example.model.ChaptersAndQueue
import com.example.model.CommandResponse
import com.example.model.PlayerStatus
import com.example.model.SearchResultItem
import com.example.model.YouTubeShareTarget
import com.example.model.YouTubeTab
import com.example.network.ProtocolParser
import com.example.network.WebSocketConnectionManager
import java.util.UUID
import org.json.JSONObject

class RemoteCommandManager(
  private val connectionManager: WebSocketConnectionManager,
) {

  private suspend fun sendAction(
    action: String,
    params: JSONObject? = null,
    timeoutMs: Long = 6500,
  ): CommandResponse {
    val requestId = UUID.randomUUID().toString()
    val payload =
      JSONObject().apply {
        put("type", "command")
        put("requestId", requestId)
        put("action", action)
        if (params != null && params.length() > 0) {
          put("params", params)
        }
      }
    return connectionManager.sendRawCommand(payload, requestId, timeoutMs)
  }

  private fun parsePlayerResult(response: CommandResponse): Result<PlayerStatus> {
    if (!response.success) {
      return Result.failure(
        RemoteCommandException(
          code = response.errorCode ?: "COMMAND_FAILED",
          message = response.errorMessage ?: "Command failed.",
        )
      )
    }
    val json = response.resultJson?.let { runCatching { JSONObject(it) }.getOrNull() }
    val status = ProtocolParser.parsePlayerStatus(json)
      ?: return Result.failure(RemoteCommandException("PARSE_ERROR", "Missing player status."))
    return Result.success(status)
  }

  suspend fun playPause(): Result<PlayerStatus> = parsePlayerResult(sendAction("play_pause"))

  suspend fun play(): Result<PlayerStatus> = parsePlayerResult(sendAction("play"))

  suspend fun pause(): Result<PlayerStatus> = parsePlayerResult(sendAction("pause"))

  suspend fun seekForward(seconds: Int = 10): Result<PlayerStatus> =
    parsePlayerResult(
      sendAction("seek_forward", JSONObject().put("seconds", seconds))
    )

  suspend fun seekBackward(seconds: Int = 10): Result<PlayerStatus> =
    parsePlayerResult(
      sendAction("seek_backward", JSONObject().put("seconds", seconds))
    )

  suspend fun seekTo(seconds: Double): Result<PlayerStatus> =
    parsePlayerResult(
      sendAction("seek_to", JSONObject().put("seconds", seconds.coerceAtLeast(0.0)))
    )

  suspend fun volumeUp(): Result<PlayerStatus> = parsePlayerResult(sendAction("volume_up"))

  suspend fun volumeDown(): Result<PlayerStatus> = parsePlayerResult(sendAction("volume_down"))

  suspend fun setVolume(volume: Int): Result<PlayerStatus> =
    parsePlayerResult(
      sendAction("set_volume", JSONObject().put("volume", volume.coerceIn(0, 100)))
    )

  suspend fun mute(): Result<PlayerStatus> = parsePlayerResult(sendAction("mute"))

  suspend fun unmute(): Result<PlayerStatus> = parsePlayerResult(sendAction("unmute"))

  suspend fun nextVideo(): Result<PlayerStatus> = parsePlayerResult(sendAction("next_video"))

  suspend fun previousVideo(): Result<PlayerStatus> = parsePlayerResult(sendAction("previous_video"))

  suspend fun toggleFullscreen(): Result<PlayerStatus> = parsePlayerResult(sendAction("fullscreen"))

  suspend fun setPlaybackSpeed(speed: Double): Result<PlayerStatus> =
    parsePlayerResult(
      sendAction("set_playback_speed", JSONObject().put("speed", speed.coerceIn(0.25, 2.0)))
    )

  suspend fun toggleSubtitles(): Result<PlayerStatus> =
    parsePlayerResult(sendAction("toggle_subtitles"))

  suspend fun toggleTheaterMode(): Result<PlayerStatus> =
    parsePlayerResult(sendAction("toggle_theater_mode"))

  suspend fun getPlayerStatus(): Result<PlayerStatus> =
    parsePlayerResult(sendAction("get_player_status"))

  suspend fun getChaptersAndQueue(): Result<ChaptersAndQueue> {
    val response = sendAction("get_chapters_and_queue", timeoutMs = 8000)
    if (!response.success) {
      return Result.failure(
        RemoteCommandException(
          code = response.errorCode ?: "CHAPTERS_QUEUE_FAILED",
          message = response.errorMessage ?: "Unable to read video chapters or queue.",
        )
      )
    }
    return Result.success(ProtocolParser.parseChaptersAndQueue(response.resultJson))
  }

  suspend fun listYouTubeTabs(): Result<BrowserStatusSnapshot> {
    val response = sendAction("list_youtube_tabs")
    if (!response.success) {
      return Result.failure(
        RemoteCommandException(
          code = response.errorCode ?: "TAB_LIST_FAILED",
          message = response.errorMessage ?: "Unable to list YouTube tabs.",
        )
      )
    }
    val json =
      response.resultJson?.let { runCatching { JSONObject(it) }.getOrNull() }
        ?: return Result.failure(RemoteCommandException("PARSE_ERROR", "Invalid tab list response."))
    return Result.success(ProtocolParser.parseBrowserStatusSnapshot(json))
  }

  suspend fun selectYouTubeTab(tabId: String): Result<List<YouTubeTab>> {
    val response = sendAction("select_youtube_tab", JSONObject().put("tabId", tabId))
    if (!response.success) {
      return Result.failure(
        RemoteCommandException(
          code = response.errorCode ?: "TAB_SELECT_FAILED",
          message = response.errorMessage ?: "Unable to switch YouTube tab.",
        )
      )
    }
    val json = response.resultJson?.let { runCatching { JSONObject(it) }.getOrNull() }
    val tabs = ProtocolParser.parseTabs(json?.optJSONArray("tabs"))
    return Result.success(tabs)
  }

  suspend fun searchYouTube(query: String): Result<List<SearchResultItem>> {
    val response =
      sendAction("search_youtube", JSONObject().put("query", query.trim()), timeoutMs = 11_000)
    if (!response.success) {
      return Result.failure(
        RemoteCommandException(
          code = response.errorCode ?: "SEARCH_FAILED",
          message = response.errorMessage ?: "YouTube search failed.",
        )
      )
    }
    return Result.success(ProtocolParser.parseSearchResults(response.resultJson))
  }

  suspend fun selectVideo(videoId: String): Result<PlayerStatus> =
    parsePlayerResult(
      sendAction("select_video", JSONObject().put("videoId", videoId), timeoutMs = 11_000)
    )

  suspend fun selectVideoTarget(target: YouTubeShareTarget): Result<PlayerStatus> {
    val params = JSONObject().apply {
      if (!target.videoId.isNullOrBlank()) {
        put("videoId", target.videoId)
      } else if (!target.url.isNullOrBlank()) {
        put("url", target.url)
      }
    }
    return parsePlayerResult(sendAction("select_video", params, timeoutMs = 11_000))
  }

  suspend fun ping(): Result<com.example.model.PingResult> {
    val startNs = System.nanoTime()
    val response = sendAction("ping", timeoutMs = 4500)
    val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
    return if (response.success) {
      val json = response.resultJson?.let { runCatching { JSONObject(it) }.getOrNull() }
      val browser = json?.optString("browser")?.takeIf { it.isNotBlank() }
      val tabCount = json?.optInt("tabCount", 0) ?: 0
      Result.success(
        com.example.model.PingResult(
          latencyMs = latencyMs,
          browserName = browser,
          tabCount = tabCount.coerceAtLeast(0),
        )
      )
    } else {
      Result.failure(
        RemoteCommandException(
          code = response.errorCode ?: "PING_FAILED",
          message = response.errorMessage ?: "Ping failed.",
        )
      )
    }
  }
}

class RemoteCommandException(
  val code: String,
  override val message: String,
) : Exception(message)
