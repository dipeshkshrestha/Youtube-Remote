package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.ConnectionState
import com.example.model.SearchResultItem
import com.example.ui.components.ChaptersAndQueueBottomSheet
import com.example.ui.components.NowPlayingCard
import com.example.ui.components.PlaybackControlDeck
import com.example.ui.components.PlaybackSpeedDialog
import com.example.ui.components.QuickActionsGrid
import com.example.ui.components.RemoteHeader
import com.example.ui.components.SearchBottomSheet
import com.example.ui.components.SleepTimerDialog
import com.example.ui.components.VolumeControlPanel
import com.example.ui.components.YouTubeTabPickerDialog
import com.example.ui.components.formatCountdown
import com.example.viewmodel.RemoteUiState

@Composable
fun RemoteScreen(
  uiState: RemoteUiState,
  onNavigateConnect: () -> Unit,
  onNavigateSettings: () -> Unit,
  onDisconnect: () -> Unit,
  onPlayPause: () -> Unit,
  onPrevious: () -> Unit,
  onNext: () -> Unit,
  onRewind: () -> Unit,
  onForward: () -> Unit,
  onSeekTo: (Double) -> Unit,
  onVolumeUp: () -> Unit,
  onVolumeDown: () -> Unit,
  onToggleMute: () -> Unit,
  onSetVolume: (Int) -> Unit,
  onToggleFullscreen: () -> Unit,
  onToggleTheaterMode: () -> Unit,
  onToggleSubtitles: () -> Unit,
  onOpenSpeedDialog: () -> Unit,
  onCloseSpeedDialog: () -> Unit,
  onSelectSpeed: (Double) -> Unit,
  onOpenTabPicker: () -> Unit,
  onCloseTabPicker: () -> Unit,
  onSelectTab: (String) -> Unit,
  onRefreshStatus: () -> Unit,
  onOpenChaptersQueue: () -> Unit,
  onCloseChaptersQueue: () -> Unit,
  onJumpToChapter: (Int) -> Unit,
  onPlayQueueItem: (String) -> Unit,
  onOpenSleepTimer: () -> Unit,
  onCloseSleepTimer: () -> Unit,
  onStartSleepTimer: (Int) -> Unit,
  onCancelSleepTimer: () -> Unit,
  onOpenSearch: () -> Unit,
  onCloseSearch: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onSubmitSearch: () -> Unit,
  onClearSearch: () -> Unit,
  onSelectSearchResult: (SearchResultItem) -> Unit,
  onNotificationPermissionUpdated: () -> Unit,
  onClearSnackbar: () -> Unit,
) {
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val isConnected = uiState.connectionState is ConnectionState.Connected

  var askedNotifPermission by rememberSaveable { mutableStateOf(false) }
  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
      onNotificationPermissionUpdated()
    }

  LaunchedEffect(isConnected, uiState.settings.mediaNotificationEnabled) {
    if (
      isConnected &&
      uiState.settings.mediaNotificationEnabled &&
      !askedNotifPermission &&
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    ) {
      val granted =
        ContextCompat.checkSelfPermission(
          context,
          Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
      if (!granted) {
        askedNotifPermission = true
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }

  LaunchedEffect(uiState.snackbarMessage) {
    val msg = uiState.snackbarMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      onClearSnackbar()
    }
  }

  if (uiState.showSpeedDialog) {
    PlaybackSpeedDialog(
      currentSpeed = uiState.playerStatus.playbackSpeed,
      onSelectSpeed = onSelectSpeed,
      onDismiss = onCloseSpeedDialog,
    )
  }

  if (uiState.showTabPicker) {
    YouTubeTabPickerDialog(
      tabs = uiState.youtubeTabs,
      guidance = uiState.browserGuidance,
      onSelectTab = onSelectTab,
      onDismiss = onCloseTabPicker,
    )
  }

  if (uiState.showChaptersQueueSheet) {
    ChaptersAndQueueBottomSheet(
      data = uiState.chaptersAndQueue,
      isLoading = uiState.isLoadingChaptersQueue,
      onJumpToChapter = onJumpToChapter,
      onPlayQueueItem = onPlayQueueItem,
      onDismiss = onCloseChaptersQueue,
    )
  }

  if (uiState.showSleepTimerDialog) {
    SleepTimerDialog(
      remainingSeconds = uiState.sleepTimerRemainingSeconds,
      onStartTimer = onStartSleepTimer,
      onCancelTimer = onCancelSleepTimer,
      onDismiss = onCloseSleepTimer,
    )
  }

  if (uiState.showSearchSheet) {
    SearchBottomSheet(
      query = uiState.searchQuery,
      results = uiState.searchResults,
      isSearching = uiState.isSearchingYouTube,
      enabled = isConnected,
      onQueryChange = onSearchQueryChange,
      onSubmitSearch = onSubmitSearch,
      onClearSearch = onClearSearch,
      onSelectResult = onSelectSearchResult,
      onDismiss = onCloseSearch,
    )
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
    ) {
      val isWideLayout = maxWidth >= 700.dp

      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Column(
          modifier = Modifier.widthIn(max = if (isWideLayout) 1040.dp else 600.dp).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          RemoteHeader(
            connectionState = uiState.connectionState,
            searchEnabled = isConnected,
            onSearchClick = onOpenSearch,
            onConnectionBadgeClick = onNavigateConnect,
            onSettingsClick = onNavigateSettings,
          )

          AnimatedVisibility(visible = !isConnected) {
            ConnectPromptCard(
              connectionState = uiState.connectionState,
              hasSavedComputer = uiState.pairedComputer != null,
              savedComputerName = uiState.pairedComputer?.serverName,
              onConnectClick = onNavigateConnect,
            )
          }

          AnimatedVisibility(visible = uiState.sleepTimerRemainingSeconds != null) {
            val remaining = uiState.sleepTimerRemainingSeconds ?: 0
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.primaryContainer,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Bedtime,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                  text = "Sleep timer: ${formatCountdown(remaining)}",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCancelSleepTimer) {
                  Text("Cancel")
                }
              }
            }
          }

          AnimatedVisibility(visible = isConnected && !uiState.browserGuidance.isNullOrBlank()) {
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Info,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.secondary,
                )
                Text(
                  text = uiState.browserGuidance.orEmpty(),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }

          if (isWideLayout) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(14.dp),
              verticalAlignment = Alignment.Top,
            ) {
              NowPlayingCard(
                playerStatus = uiState.playerStatus,
                enabled = isConnected,
                onSeekTo = onSeekTo,
                onOpenTabPicker = onOpenTabPicker,
                modifier = Modifier.weight(1f),
              )

              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                PlaybackControlDeck(
                  isPlaying = uiState.playerStatus.playing,
                  enabled = isConnected,
                  hapticsEnabled = uiState.settings.hapticsEnabled,
                  onPrevious = onPrevious,
                  onRewind = onRewind,
                  onPlayPause = onPlayPause,
                  onForward = onForward,
                  onNext = onNext,
                )
                VolumeControlPanel(
                  volume = uiState.playerStatus.volume,
                  muted = uiState.playerStatus.muted,
                  enabled = isConnected,
                  onVolumeDown = onVolumeDown,
                  onVolumeUp = onVolumeUp,
                  onToggleMute = onToggleMute,
                  onSetVolume = onSetVolume,
                )
                QuickActionsGrid(
                  playerStatus = uiState.playerStatus,
                  tabCount = uiState.youtubeTabs.size,
                  sleepTimerRemainingSeconds = uiState.sleepTimerRemainingSeconds,
                  enabled = isConnected,
                  onFullscreen = onToggleFullscreen,
                  onSpeedClick = onOpenSpeedDialog,
                  onSubtitles = onToggleSubtitles,
                  onTheaterMode = onToggleTheaterMode,
                  onTabPickerClick = onOpenTabPicker,
                  onRefreshStatus = onRefreshStatus,
                  onChaptersQueueClick = onOpenChaptersQueue,
                  onSleepTimerClick = onOpenSleepTimer,
                )
                if (isConnected) {
                  OutlinedButton(
                    onClick = onDisconnect,
                    modifier = Modifier.fillMaxWidth().testTag("btn_disconnect_remote"),
                  ) {
                    Text(stringResource(R.string.disconnect))
                  }
                }
              }
            }
          } else {
            NowPlayingCard(
              playerStatus = uiState.playerStatus,
              enabled = isConnected,
              onSeekTo = onSeekTo,
              onOpenTabPicker = onOpenTabPicker,
            )

            PlaybackControlDeck(
              isPlaying = uiState.playerStatus.playing,
              enabled = isConnected,
              hapticsEnabled = uiState.settings.hapticsEnabled,
              onPrevious = onPrevious,
              onRewind = onRewind,
              onPlayPause = onPlayPause,
              onForward = onForward,
              onNext = onNext,
            )

            VolumeControlPanel(
              volume = uiState.playerStatus.volume,
              muted = uiState.playerStatus.muted,
              enabled = isConnected,
              onVolumeDown = onVolumeDown,
              onVolumeUp = onVolumeUp,
              onToggleMute = onToggleMute,
              onSetVolume = onSetVolume,
            )

            QuickActionsGrid(
              playerStatus = uiState.playerStatus,
              tabCount = uiState.youtubeTabs.size,
              sleepTimerRemainingSeconds = uiState.sleepTimerRemainingSeconds,
              enabled = isConnected,
              onFullscreen = onToggleFullscreen,
              onSpeedClick = onOpenSpeedDialog,
              onSubtitles = onToggleSubtitles,
              onTheaterMode = onToggleTheaterMode,
              onTabPickerClick = onOpenTabPicker,
              onRefreshStatus = onRefreshStatus,
              onChaptersQueueClick = onOpenChaptersQueue,
              onSleepTimerClick = onOpenSleepTimer,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ConnectPromptCard(
  connectionState: ConnectionState,
  hasSavedComputer: Boolean,
  savedComputerName: String?,
  onConnectClick: () -> Unit,
) {
  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceVariant,
    tonalElevation = 2.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.DesktopWindows,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text =
            when (connectionState) {
              is ConnectionState.AuthenticationFailed -> connectionState.reason
              is ConnectionState.Reconnecting ->
                "Reconnecting to ${connectionState.host}…"
              is ConnectionState.Connecting ->
                "Connecting to ${connectionState.host}:${connectionState.port}…"
              is ConnectionState.Searching ->
                "Checking ${connectionState.target} on Wi-Fi…"
              else ->
                if (hasSavedComputer) "Saved: $savedComputerName"
                else "Pair Windows desktop over Wi-Fi"
            },
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "Tap Connect to scan QR or Wi-Fi.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Button(
        onClick = onConnectClick,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
        modifier = Modifier.testTag("btn_connect_computer"),
      ) {
        Text("Connect")
      }
    }
  }
}
