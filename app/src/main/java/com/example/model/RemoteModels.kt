package com.example.model

sealed class ConnectionState {
  data object Disconnected : ConnectionState()

  data class Searching(val target: String) : ConnectionState()

  data class Connecting(val host: String, val port: Int) : ConnectionState()

  data class Connected(
    val serverName: String,
    val host: String,
    val port: Int,
  ) : ConnectionState()

  data class Reconnecting(
    val host: String,
    val port: Int,
    val attempt: Int,
  ) : ConnectionState()

  data class AuthenticationFailed(val reason: String) : ConnectionState()
}

data class PairedComputer(
  val host: String,
  val port: Int,
  val token: String,
  val serverName: String,
  val lastConnectedAtMs: Long = 0L,
)

data class DiscoveredDesktop(
  val host: String,
  val hosts: List<String>,
  val port: Int,
  val serverName: String,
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
  val autoReconnect: Boolean = true,
  val hapticsEnabled: Boolean = true,
  val darkThemeOnly: Boolean = true,
  val keepScreenOn: Boolean = false,
  val hardwareVolumeControl: Boolean = true,
  val mediaNotificationEnabled: Boolean = true,
)

data class PairingQrPayload(
  val host: String,
  val hosts: List<String>,
  val port: Int,
  val token: String,
  val serverName: String,
)

data class BrowserStatusSnapshot(
  val browserConnected: Boolean = false,
  val cdpStatus: String = "unchecked",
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
