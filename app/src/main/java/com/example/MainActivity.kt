package com.example

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.model.ConnectionState
import com.example.ui.screens.ConnectScreen
import com.example.ui.screens.RemoteScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TutorialScreen
import com.example.ui.theme.YouTubeRemoteTheme
import com.example.viewmodel.RemoteViewModel
import kotlinx.coroutines.flow.MutableStateFlow

object Routes {
  const val ROUTE_REMOTE = "remote"
  const val ROUTE_CONNECT = "connect"
  const val ROUTE_SETTINGS = "settings"
  const val ROUTE_TUTORIAL = "tutorial"
}

class MainActivity : ComponentActivity() {

  private val pendingShareTextFlow = MutableStateFlow<String?>(null)
  private var remoteViewModelRef: RemoteViewModel? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    extractSharePayload(intent)?.let { pendingShareTextFlow.value = it }

    setContent {
      val viewModel: RemoteViewModel = viewModel()
      remoteViewModelRef = viewModel
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()
      val pendingShareText by pendingShareTextFlow.collectAsStateWithLifecycle()
      val useDark = uiState.settings.darkThemeOnly || isSystemInDarkTheme()

      LaunchedEffect(pendingShareText) {
        val text = pendingShareText
        if (!text.isNullOrBlank()) {
          pendingShareTextFlow.value = null
          viewModel.handleIncomingShare(text)
        }
      }

      DisposableEffect(uiState.settings.keepScreenOn) {
        if (uiState.settings.keepScreenOn) {
          window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
          window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
          window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
      }

      YouTubeRemoteTheme(darkTheme = useDark) {
        val navController = rememberNavController()

        NavHost(
          navController = navController,
          startDestination = Routes.ROUTE_REMOTE,
        ) {
          composable(Routes.ROUTE_REMOTE) {
            RemoteScreen(
              uiState = uiState,
              onNavigateConnect = { navController.navigate(Routes.ROUTE_CONNECT) },
              onNavigateSettings = { navController.navigate(Routes.ROUTE_SETTINGS) },
              onDisconnect = viewModel::disconnect,
              onPlayPause = viewModel::playPause,
              onPrevious = viewModel::previousVideo,
              onNext = viewModel::nextVideo,
              onRewind = viewModel::seekBackward,
              onForward = viewModel::seekForward,
              onSeekTo = viewModel::seekTo,
              onVolumeUp = viewModel::volumeUp,
              onVolumeDown = viewModel::volumeDown,
              onToggleMute = viewModel::toggleMute,
              onSetVolume = viewModel::setVolume,
              onToggleFullscreen = viewModel::toggleFullscreen,
              onToggleTheaterMode = viewModel::toggleTheaterMode,
              onToggleSubtitles = viewModel::toggleSubtitles,
              onOpenSpeedDialog = viewModel::openSpeedDialog,
              onCloseSpeedDialog = viewModel::closeSpeedDialog,
              onSelectSpeed = viewModel::setPlaybackSpeed,
              onOpenTabPicker = viewModel::openTabPicker,
              onCloseTabPicker = viewModel::closeTabPicker,
              onSelectTab = viewModel::selectYouTubeTab,
              onRefreshStatus = viewModel::refreshPlayerStatus,
              onOpenChaptersQueue = viewModel::openChaptersQueueSheet,
              onCloseChaptersQueue = viewModel::closeChaptersQueueSheet,
              onJumpToChapter = viewModel::jumpToChapter,
              onPlayQueueItem = viewModel::playQueueItem,
              onOpenSleepTimer = viewModel::openSleepTimerDialog,
              onCloseSleepTimer = viewModel::closeSleepTimerDialog,
              onStartSleepTimer = viewModel::startSleepTimer,
              onCancelSleepTimer = viewModel::cancelSleepTimer,
              onOpenSearch = viewModel::openSearchSheet,
              onCloseSearch = viewModel::closeSearchSheet,
              onSearchQueryChange = viewModel::updateSearchQuery,
              onSubmitSearch = viewModel::submitSearch,
              onClearSearch = viewModel::clearSearchResults,
              onSelectSearchResult = viewModel::selectSearchResult,
              onNotificationPermissionUpdated = viewModel::syncMediaNotificationService,
              onClearSnackbar = viewModel::clearMessage,
            )
          }

          composable(Routes.ROUTE_CONNECT) {
            ConnectScreen(
              uiState = uiState,
              onBack = { navController.popBackStack() },
              onOpenTutorial = { navController.navigate(Routes.ROUTE_TUTORIAL) },
              onStartExtensionHost = { viewModel.startExtensionHost(silent = false) },
              onStopExtensionHost = viewModel::stopExtensionHost,
              onRotateExtensionPin = viewModel::rotateExtensionPin,
              onRefreshLocalIps = viewModel::refreshExtensionIps,
              onTestPing = viewModel::testExtensionPing,
              onDisconnect = viewModel::disconnect,
              onClearSnackbar = viewModel::clearMessage,
            )
          }

          composable(Routes.ROUTE_SETTINGS) {
            SettingsScreen(
              uiState = uiState,
              onBack = { navController.popBackStack() },
              onOpenTutorial = { navController.navigate(Routes.ROUTE_TUTORIAL) },
              onUpdateSeekStep = viewModel::updateSeekStep,
              onUpdateHaptics = viewModel::updateHapticsEnabled,
              onUpdateDarkThemeOnly = viewModel::updateDarkThemeOnly,
              onUpdateHardwareVolumeControl = viewModel::updateHardwareVolumeControl,
              onUpdateMediaNotificationEnabled = viewModel::updateMediaNotificationEnabled,
              onUpdateKeepScreenOn = viewModel::updateKeepScreenOn,
              onTestPing = viewModel::testExtensionPing,
              onRevokeExtensionPairing = viewModel::revokeExtensionPairing,
              onClearSnackbar = viewModel::clearMessage,
            )
          }

          composable(Routes.ROUTE_TUTORIAL) {
            TutorialScreen(
              uiState = uiState,
              onBack = { navController.popBackStack() },
            )
          }
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractSharePayload(intent)?.let { pendingShareTextFlow.value = it }
  }

  override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
    val vm = remoteViewModelRef
    val state = vm?.uiState?.value
    if (
      vm != null &&
      state != null &&
      state.connectionState is ConnectionState.Connected &&
      state.settings.hardwareVolumeControl
    ) {
      when (keyCode) {
        KeyEvent.KEYCODE_VOLUME_UP -> {
          vm.volumeUp()
          return true
        }
        KeyEvent.KEYCODE_VOLUME_DOWN -> {
          vm.volumeDown()
          return true
        }
      }
    }
    return super.onKeyDown(keyCode, event)
  }

  private fun extractSharePayload(intent: Intent?): String? {
    if (intent == null) return null
    return when (intent.action) {
      Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
      Intent.ACTION_VIEW -> intent.dataString
      else -> null
    }
  }
}
