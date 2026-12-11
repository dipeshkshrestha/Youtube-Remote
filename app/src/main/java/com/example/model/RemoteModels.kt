package com.example.model

sealed class ConnectionState {
  data object Disconnected : ConnectionState()

  data class Connected(
    val serverName: String,
    val host: String,
    val port: Int,
  ) : ConnectionState()
}

data class ExtensionHostInfo(
  val isListening: Boolean = false,
  val ipAddresses: List<String> = emptyList(),
  val port: Int = 8765,
  val pairingPin: String = "",
  val connectedExtensionName: String? = null,
)

data class PlayerStatus(
  val hasVideo: Boolean = false,
  val playing: Boolean = false,
  val paused: Boolean = true,
  val ended: Boolean = false,
  val buffering: Boolean = false,
  val currentTime: Double = 0.0,
  val duration: Double = 0.0,
  val volume: Int = 100,
  val muted: Boolean = false,
  val playbackSpeed: Double = 1.0,
  val isFullscreen: Boolean = false,
  val isTheaterMode: Boolean = false,
  val subtitlesEnabled: Boolean = false,
  val adPlaying: Boolean = false,
  val title: String = "",
  val channelName: String? = null,
  val videoId: String? = null,
  val url: String? = null,
  val thumbnailUrl: String? = null,
  val tabId: String? = null,
  val tabTitle: String? = null,
)

data class YouTubeTab(
  val tabId: String,
  val title: String,
  val url: String,
  val pageType: String,
  val videoId: String? = null,
  val active: Boolean = false,
)

data class SearchResultItem(
  val videoId: String,
  val title: String,
  val channelName: String? = null,
  val durationText: String? = null,
  val url: String,
  val thumbnailUrl: String,
)

data class VideoChapter(
  val title: String,
  val timeSeconds: Int,
  val timeText: String,
)

data class QueueVideoItem(
  val videoId: String,
  val title: String,
  val channelName: String? = null,
  val durationText: String? = null,
  val url: String,
  val thumbnailUrl: String,
)

data class ChaptersAndQueue(
  val chapters: List<VideoChapter> = emptyList(),
  val queue: List<QueueVideoItem> = emptyList(),
)

data class YouTubeShareTarget(
  val videoId: String? = null,
  val url: String? = null,
)

data class AppSettings(
  val seekStepSeconds: Int = 10,
  val hapticsEnabled: Boolean = true,
  val darkThemeOnly: Boolean = true,
  val keepScreenOn: Boolean = false,
  val hardwareVolumeControl: Boolean = true,
  val mediaNotificationEnabled: Boolean = true,
)

data class BrowserStatusSnapshot(
  val browserConnected: Boolean = false,
  val cdpStatus: String = "extension",
  val activeTabId: String? = null,
  val tabs: List<YouTubeTab> = emptyList(),
  val guidance: String? = null,
  val player: PlayerStatus? = null,
)

data class CommandResponse(
  val requestId: String?,
  val success: Boolean,
  val action: String?,
  val resultJson: String?,
  val errorCode: String?,
  val errorMessage: String?,
)

data class PingResult(
  val latencyMs: Long,
  val browserName: String? = null,
  val tabCount: Int = 0,
)
