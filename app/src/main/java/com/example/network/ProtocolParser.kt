package com.example.network

import com.example.model.BrowserStatusSnapshot
import com.example.model.ChaptersAndQueue
import com.example.model.CommandResponse
import com.example.model.DiscoveredDesktop
import com.example.model.PairingQrPayload
import com.example.model.PlayerStatus
import com.example.model.QueueVideoItem
import com.example.model.SearchResultItem
import com.example.model.VideoChapter
import com.example.model.YouTubeShareTarget
import com.example.model.YouTubeTab
import java.net.URI
import org.json.JSONArray
import org.json.JSONObject

object ProtocolParser {

  private val VIDEO_ID_REGEX = Regex("^[a-zA-Z0-9_-]{6,20}$")
  private val URL_EXTRACT_REGEX = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
  private val ALLOWED_YOUTUBE_HOSTS =
    setOf(
      "youtube.com",
      "www.youtube.com",
      "m.youtube.com",
      "music.youtube.com",
      "youtu.be",
    )

  fun parsePairingPayload(raw: String): PairingQrPayload? {
    val trimmed = raw.trim()
    if (!trimmed.startsWith("{")) return null
    return try {
      val json = JSONObject(trimmed)
      if (json.optString("app") != "youtube-remote") return null
      val host = json.optString("host").trim()
      val port = json.optInt("port", -1)
      val token = json.optString("token").trim()
      val serverName = json.optString("serverName", "Desktop").ifBlank { "Desktop" }
      if (host.isEmpty() || port !in 1..65535 || token.isEmpty()) return null

      val hostsList = parseHostsList(json.optJSONArray("hosts"), host)

      PairingQrPayload(
        host = host,
        hosts = hostsList,
        port = port,
        token = token,
        serverName = serverName,
      )
    } catch (_: Exception) {
      null
    }
  }

  fun parseDiscoveredDesktop(raw: String): DiscoveredDesktop? {
    val trimmed = raw.trim()
    if (!trimmed.startsWith("{")) return null
    return try {
      val json = JSONObject(trimmed)
      if (json.optString("app") != "youtube-remote") return null
      val host = json.optString("host").trim()
      val port = json.optInt("port", -1)
      val serverName = json.optString("serverName", "Desktop").ifBlank { "Desktop" }
      if (host.isEmpty() || port !in 1..65535) return null
      val hostsList = parseHostsList(json.optJSONArray("hosts"), host)
      DiscoveredDesktop(
        host = host,
        hosts = hostsList,
        port = port,
        serverName = serverName,
      )
    } catch (_: Exception) {
      null
    }
  }

  private fun parseHostsList(hostsArr: JSONArray?, primaryHost: String): List<String> {
    val hostsList = mutableListOf<String>()
    if (hostsArr != null) {
      for (i in 0 until hostsArr.length()) {
        val candidate = hostsArr.optString(i).trim()
        if (candidate.isNotEmpty() && candidate !in hostsList) {
          hostsList.add(candidate)
        }
      }
    }
    if (primaryHost !in hostsList) {
      hostsList.add(0, primaryHost)
    }
    return hostsList
  }

  fun extractYouTubeShareTarget(rawText: String?): YouTubeShareTarget? {
    if (rawText.isNullOrBlank()) return null
    val match = URL_EXTRACT_REGEX.find(rawText.trim())?.value ?: return null
    return try {
      val uri = URI(match)
      val host = uri.host?.lowercase() ?: return null
      if (host !in ALLOWED_YOUTUBE_HOSTS) return null

      val path = uri.path.orEmpty()
      var videoId: String? = null
      if (host == "youtu.be") {
        videoId = path.trimStart('/').substringBefore('/').takeIf { VIDEO_ID_REGEX.matches(it) }
      } else if (path == "/watch") {
        val pairs = uri.rawQuery.orEmpty().split('&')
        for (pair in pairs) {
          val eq = pair.indexOf('=')
          if (eq > 0 && pair.substring(0, eq) == "v") {
            val candidate = pair.substring(eq + 1)
            if (VIDEO_ID_REGEX.matches(candidate)) {
              videoId = candidate
              break
            }
          }
        }
      } else if (path.startsWith("/shorts/") || path.startsWith("/live/")) {
        val seg = path.trimStart('/').split('/').getOrNull(1)
        if (seg != null && VIDEO_ID_REGEX.matches(seg)) {
          videoId = seg
        }
      }

      val safeUrl =
        if (videoId != null) {
          "https://www.youtube.com/watch?v=$videoId"
        } else {
          URI("https", uri.authority, path, uri.rawQuery, null).toString()
        }

      YouTubeShareTarget(videoId = videoId, url = safeUrl)
    } catch (_: Exception) {
      null
    }
  }

  fun parsePlayerStatus(json: JSONObject?): PlayerStatus? {
    if (json == null) return null
    val hasVideo = json.optBoolean("hasVideo", false)
    return PlayerStatus(
      hasVideo = hasVideo,
      playing = json.optBoolean("playing", false),
      paused = json.optBoolean("paused", true),
      ended = json.optBoolean("ended", false),
      buffering = json.optBoolean("buffering", false),
      currentTime = json.optDouble("currentTime", 0.0).takeIf { !it.isNaN() } ?: 0.0,
      duration = json.optDouble("duration", 0.0).takeIf { !it.isNaN() } ?: 0.0,
      volume = json.optInt("volume", 100).coerceIn(0, 100),
      muted = json.optBoolean("muted", false),
      playbackSpeed = json.optDouble("playbackSpeed", 1.0).takeIf { !it.isNaN() } ?: 1.0,
      isFullscreen = json.optBoolean("isFullscreen", false),
      isTheaterMode = json.optBoolean("isTheaterMode", false),
      subtitlesEnabled = json.optBoolean("subtitlesEnabled", false),
      adPlaying = json.optBoolean("adPlaying", false),
      title = json.optString("title", ""),
      channelName = json.optString("channelName").takeIf { it.isNotBlank() && it != "null" },
      videoId = json.optString("videoId").takeIf { it.isNotBlank() && it != "null" },
      url = json.optString("url").takeIf { it.isNotBlank() && it != "null" },
      thumbnailUrl = json.optString("thumbnailUrl").takeIf { it.isNotBlank() && it != "null" },
      tabId = json.optString("tabId").takeIf { it.isNotBlank() && it != "null" },
      tabTitle = json.optString("tabTitle").takeIf { it.isNotBlank() && it != "null" },
    )
  }

  fun parseTabs(array: JSONArray?): List<YouTubeTab> {
    if (array == null) return emptyList()
    val list = mutableListOf<YouTubeTab>()
    for (i in 0 until array.length()) {
      val obj = array.optJSONObject(i) ?: continue
      val tabId = obj.optString("tabId").trim()
      if (tabId.isEmpty()) continue
      list.add(
        YouTubeTab(
          tabId = tabId,
          title = obj.optString("title", "YouTube"),
          url = obj.optString("url", ""),
          pageType = obj.optString("pageType", "other"),
          videoId = obj.optString("videoId").takeIf { it.isNotBlank() && it != "null" },
          active = obj.optBoolean("active", false),
        )
      )
    }
    return list
  }

  fun parseBrowserStatusSnapshot(data: JSONObject): BrowserStatusSnapshot {
    val playerJson = data.optJSONObject("player")
    val tabsArr = data.optJSONArray("youtubeTabs") ?: data.optJSONArray("tabs")
    val guidance = data.optString("guidance").takeIf { it.isNotBlank() && it != "null" }
    return BrowserStatusSnapshot(
      browserConnected = data.optBoolean("browserConnected", false),
      cdpStatus = data.optString("cdpStatus", "unchecked"),
      activeTabId = data.optString("activeTabId").takeIf { it.isNotBlank() && it != "null" },
      tabs = parseTabs(tabsArr),
      guidance = guidance,
      player = parsePlayerStatus(playerJson),
    )
  }

  fun parseSearchResults(resultJson: String?): List<SearchResultItem> {
    if (resultJson.isNullOrBlank()) return emptyList()
    return try {
      val obj = JSONObject(resultJson)
      val arr = obj.optJSONArray("results") ?: return emptyList()
      buildList {
        for (i in 0 until arr.length()) {
          val item = arr.optJSONObject(i) ?: continue
          val videoId = item.optString("videoId").trim()
          if (videoId.isEmpty()) continue
          add(
            SearchResultItem(
              videoId = videoId,
              title = item.optString("title", "YouTube Video"),
              channelName =
                item.optString("channelName").takeIf { it.isNotBlank() && it != "null" },
              durationText =
                item.optString("durationText").takeIf { it.isNotBlank() && it != "null" },
              url = item.optString("url", "https://www.youtube.com/watch?v=$videoId"),
              thumbnailUrl =
                item.optString(
                  "thumbnailUrl",
                  "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                ),
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun parseChaptersAndQueue(resultJson: String?): ChaptersAndQueue {
    if (resultJson.isNullOrBlank()) return ChaptersAndQueue()
    return try {
      val obj = JSONObject(resultJson)
      val chaptersArr = obj.optJSONArray("chapters")
      val chapters =
        buildList {
          if (chaptersArr != null) {
            for (i in 0 until chaptersArr.length()) {
              val item = chaptersArr.optJSONObject(i) ?: continue
              val title = item.optString("title").trim()
              val timeSeconds = item.optInt("timeSeconds", -1)
              val timeText = item.optString("timeText").trim()
              if (title.isNotEmpty() && timeSeconds >= 0) {
                add(VideoChapter(title = title, timeSeconds = timeSeconds, timeText = timeText))
              }
            }
          }
        }

      val queueArr = obj.optJSONArray("queue")
      val queue =
        buildList {
          if (queueArr != null) {
            for (i in 0 until queueArr.length()) {
              val item = queueArr.optJSONObject(i) ?: continue
              val videoId = item.optString("videoId").trim()
              if (videoId.isEmpty()) continue
              add(
                QueueVideoItem(
                  videoId = videoId,
                  title = item.optString("title", "YouTube Video"),
                  channelName =
                    item.optString("channelName").takeIf { it.isNotBlank() && it != "null" },
                  durationText =
                    item.optString("durationText").takeIf { it.isNotBlank() && it != "null" },
                  url = item.optString("url", "https://www.youtube.com/watch?v=$videoId"),
                  thumbnailUrl =
                    item.optString(
                      "thumbnailUrl",
                      "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                    ),
                )
              )
            }
          }
        }

      ChaptersAndQueue(chapters = chapters, queue = queue)
    } catch (_: Exception) {
      ChaptersAndQueue()
    }
  }

  fun parseCommandResponse(json: JSONObject): CommandResponse {
    val errorObj = json.optJSONObject("error")
    val resultObj = json.optJSONObject("result")
    return CommandResponse(
      requestId = json.optString("requestId").takeIf { it.isNotBlank() && it != "null" },
      success = json.optBoolean("success", false),
      action = json.optString("action").takeIf { it.isNotBlank() && it != "null" },
      resultJson = resultObj?.toString(),
      errorCode = errorObj?.optString("code")?.takeIf { it.isNotBlank() },
      errorMessage = errorObj?.optString("message")?.takeIf { it.isNotBlank() },
    )
  }
}
