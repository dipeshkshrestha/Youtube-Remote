package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import com.example.MainActivity
import com.example.R
import com.example.model.ConnectionState
import com.example.model.PlayerStatus
import com.example.remote.RemoteCoreContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class RemoteMediaService : Service() {

  companion object {
    private const val CHANNEL_ID = "youtube_remote_media_playback"
    private const val NOTIFICATION_ID = 4102

    private const val ACTION_PLAY_PAUSE = "com.example.action.PLAY_PAUSE"
    private const val ACTION_PREVIOUS = "com.example.action.PREVIOUS"
    private const val ACTION_NEXT = "com.example.action.NEXT"
    private const val ACTION_DISCONNECT = "com.example.action.DISCONNECT"

    fun startOrUpdate(context: Context) {
      val intent = Intent(context, RemoteMediaService::class.java)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
      } else {
        context.startService(intent)
      }
    }

    fun stop(context: Context) {
      context.stopService(Intent(context, RemoteMediaService::class.java))
    }
  }

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private lateinit var core: RemoteCoreContainer
  private lateinit var mediaSession: MediaSession
  private lateinit var notificationManager: NotificationManager

  override fun onCreate() {
    super.onCreate()
    core = RemoteCoreContainer.get(applicationContext)
    notificationManager = getSystemService(NotificationManager::class.java)
    ensureNotificationChannel()

    mediaSession =
      MediaSession(this, "YouTubeRemoteSession").apply {
        setCallback(
          object : MediaSession.Callback() {
            override fun onPlay() {
              runCommand { core.commandManager.play() }
            }

            override fun onPause() {
              runCommand { core.commandManager.pause() }
            }

            override fun onSkipToNext() {
              runCommand { core.commandManager.nextVideo() }
            }

            override fun onSkipToPrevious() {
              runCommand { core.commandManager.previousVideo() }
            }

            override fun onSeekTo(pos: Long) {
              runCommand { core.commandManager.seekTo(pos / 1000.0) }
            }
          }
        )
        isActive = true
      }

    publishForeground(core.connectionManager.connectionState.value, core.latestPlayerStatus.value)

    serviceScope.launch {
      combine(core.connectionManager.connectionState, core.latestPlayerStatus) { conn, player ->
        conn to player
      }.collect { (conn, player) ->
        if (conn is ConnectionState.Disconnected || conn is ConnectionState.AuthenticationFailed) {
          stopForegroundCompat()
          stopSelf()
        } else {
          updateMediaSession(player)
          notificationManager.notify(NOTIFICATION_ID, buildNotification(conn, player))
        }
      }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_PLAY_PAUSE -> runCommand { core.commandManager.playPause() }
      ACTION_NEXT -> runCommand { core.commandManager.nextVideo() }
      ACTION_PREVIOUS -> runCommand { core.commandManager.previousVideo() }
      ACTION_DISCONNECT -> {
        core.connectionManager.disconnect()
        stopForegroundCompat()
        stopSelf()
      }
    }
    return START_NOT_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onDestroy() {
    serviceScope.cancel()
    mediaSession.isActive = false
    mediaSession.release()
    super.onDestroy()
  }

  private fun runCommand(block: suspend () -> Result<PlayerStatus>) {
    serviceScope.launch(Dispatchers.IO) {
      block().onSuccess { updated ->
        core.updatePlayerStatus(updated)
      }
    }
  }

  private fun publishForeground(conn: ConnectionState, player: PlayerStatus) {
    updateMediaSession(player)
    val notification = buildNotification(conn, player)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
  }

  private fun stopForegroundCompat() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      stopForeground(STOP_FOREGROUND_REMOVE)
    } else {
      @Suppress("DEPRECATION")
      stopForeground(true)
    }
  }

  private fun ensureNotificationChannel() {
    val channel =
      NotificationChannel(
        CHANNEL_ID,
        getString(R.string.media_channel_name),
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = getString(R.string.media_channel_description)
        setShowBadge(false)
      }
    notificationManager.createNotificationChannel(channel)
  }

  private fun updateMediaSession(player: PlayerStatus) {
    val playbackStateCode =
      when {
        !player.hasVideo -> PlaybackState.STATE_STOPPED
        player.buffering -> PlaybackState.STATE_BUFFERING
        player.playing -> PlaybackState.STATE_PLAYING
        else -> PlaybackState.STATE_PAUSED
      }
    val actions =
      PlaybackState.ACTION_PLAY or
        PlaybackState.ACTION_PAUSE or
        PlaybackState.ACTION_PLAY_PAUSE or
        PlaybackState.ACTION_SKIP_TO_NEXT or
        PlaybackState.ACTION_SKIP_TO_PREVIOUS or
        PlaybackState.ACTION_SEEK_TO

    val stateBuilder =
      PlaybackState.Builder()
        .setActions(actions)
        .setState(
          playbackStateCode,
          (player.currentTime * 1000.0).toLong().coerceAtLeast(0L),
          if (player.playing) player.playbackSpeed.toFloat() else 0f,
        )
    mediaSession.setPlaybackState(stateBuilder.build())

    val metadata =
      MediaMetadata.Builder()
        .putString(
          MediaMetadata.METADATA_KEY_TITLE,
          player.title.ifBlank { getString(R.string.no_video_title) },
        )
        .putString(
          MediaMetadata.METADATA_KEY_ARTIST,
          player.channelName ?: getString(R.string.app_name),
        )
        .putLong(
          MediaMetadata.METADATA_KEY_DURATION,
          (player.duration * 1000.0).toLong().coerceAtLeast(0L),
        )
        .build()
    mediaSession.setMetadata(metadata)
  }

  private fun buildNotification(conn: ConnectionState, player: PlayerStatus): Notification {
    val openAppIntent =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val prevPending = serviceActionPendingIntent(1, ACTION_PREVIOUS)
    val playPausePending = serviceActionPendingIntent(2, ACTION_PLAY_PAUSE)
    val nextPending = serviceActionPendingIntent(3, ACTION_NEXT)
    val disconnectPending = serviceActionPendingIntent(4, ACTION_DISCONNECT)

    val serverLabel =
      when (conn) {
        is ConnectionState.Connected -> conn.serverName
        is ConnectionState.Reconnecting -> "Reconnecting (${conn.host})"
        else -> getString(R.string.app_name)
      }

    val title = player.title.ifBlank { "Connected to $serverLabel" }
    val subtitle =
      listOfNotNull(player.channelName?.takeIf { it.isNotBlank() }, serverLabel).joinToString(" • ")

    val playPauseIcon =
      if (player.playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
    val playPauseLabel = if (player.playing) "Pause" else "Play"

    return Notification.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_remote_notification)
      .setContentTitle(title)
      .setContentText(subtitle)
      .setContentIntent(openAppIntent)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setVisibility(Notification.VISIBILITY_PUBLIC)
      .addAction(Notification.Action.Builder(android.R.drawable.ic_media_previous, "Previous", prevPending).build())
      .addAction(Notification.Action.Builder(playPauseIcon, playPauseLabel, playPausePending).build())
      .addAction(Notification.Action.Builder(android.R.drawable.ic_media_next, "Next", nextPending).build())
      .addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Disconnect", disconnectPending).build())
      .setStyle(
        Notification.MediaStyle()
          .setMediaSession(mediaSession.sessionToken)
          .setShowActionsInCompactView(0, 1, 2)
      )
      .build()
  }

  private fun serviceActionPendingIntent(requestCode: Int, action: String): PendingIntent {
    val intent = Intent(this, RemoteMediaService::class.java).apply { this.action = action }
    return PendingIntent.getService(
      this,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }
}
