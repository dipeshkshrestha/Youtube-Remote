package com.example.viewmodel

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.AppSettings
import com.example.model.ChaptersAndQueue
import com.example.model.ConnectionState
import com.example.model.ExtensionHostInfo
import com.example.model.PlayerStatus
import com.example.model.SearchResultItem
import com.example.model.YouTubeShareTarget
import com.example.model.YouTubeTab
import com.example.network.ProtocolParser
import com.example.remote.RemoteCoreContainer
import com.example.service.RemoteMediaService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RemoteUiState(
  val connectionState: ConnectionState = ConnectionState.Disconnected,
  val settings: AppSettings = AppSettings(),
  val browserConnected: Boolean = false,
  val cdpStatus: String = "extension",
  val browserGuidance: String? = null,
  val playerStatus: PlayerStatus = PlayerStatus(),
  val youtubeTabs: List<YouTubeTab> = emptyList(),
  val activeTabId: String? = null,
  val searchQuery: String = "",
  val searchResults: List<SearchResultItem> = emptyList(),
  val isSearchingYouTube: Boolean = false,
  val isBusyCommand: Boolean = false,
  val snackbarMessage: String? = null,
  val showTabPicker: Boolean = false,
  val showSpeedDialog: Boolean = false,
  val chaptersAndQueue: ChaptersAndQueue = ChaptersAndQueue(),
  val isLoadingChaptersQueue: Boolean = false,
  val showChaptersQueueSheet: Boolean = false,
  val showSleepTimerDialog: Boolean = false,
  val showSearchSheet: Boolean = false,
  val sleepTimerRemainingSeconds: Int? = null,
  val pendingSharedTarget: YouTubeShareTarget? = null,
  val extensionHostInfo: ExtensionHostInfo = ExtensionHostInfo(),
  val isTestingPing: Boolean = false,
  val lastPingSummary: String? = null,
)

class RemoteViewModel(application: Application) : AndroidViewModel(application) {

  private val core = RemoteCoreContainer.get(application)
  private val settingsRepository = core.settingsRepository
  private val discoveryManager = core.discoveryManager
  private val connectionManager = core.connectionManager
  private val commandManager = core.commandManager

  private val _uiState = MutableStateFlow(RemoteUiState())
  val uiState: StateFlow<RemoteUiState> = _uiState.asStateFlow()

  private var searchJob: Job? = null
  private var sleepTimerJob: Job? = null

  init {
    viewModelScope.launch {
      connectionManager.connectionState.collect { connState ->
        _uiState.update { state ->
          if (connState is ConnectionState.Disconnected) {
            state.copy(
              connectionState = connState,
              browserConnected = false,
              youtubeTabs = emptyList(),
              playerStatus = PlayerStatus(),
              chaptersAndQueue = ChaptersAndQueue(),
              isTestingPing = false,
              lastPingSummary = null,
            )
          } else {
            state.copy(connectionState = connState)
          }
        }
        syncMediaNotificationService()
        if (connState is ConnectionState.Connected) {
          flushPendingShareIfPresent()
        }
      }
    }

    viewModelScope.launch {
      connectionManager.browserStatusEvents.collect { snapshot ->
        _uiState.update { state ->
          val nextPlayer =
            when {
              snapshot.player != null -> snapshot.player
              !snapshot.browserConnected || snapshot.activeTabId == null -> PlayerStatus()
              else -> state.playerStatus
            }
          state.copy(
            browserConnected = snapshot.browserConnected,
            cdpStatus = snapshot.cdpStatus,
            browserGuidance = snapshot.guidance,
            activeTabId = snapshot.activeTabId,
            youtubeTabs = snapshot.tabs,
            playerStatus = nextPlayer,
          )
        }
      }
    }

    viewModelScope.launch {
      core.latestPlayerStatus.collect { status ->
        _uiState.update { state ->
          if (state.playerStatus != status) state.copy(playerStatus = status) else state
        }
      }
    }

    viewModelScope.launch {
      settingsRepository.appSettings.collect { prefs ->
        _uiState.update { it.copy(settings = prefs) }
        syncMediaNotificationService()
      }
    }

    viewModelScope.launch {
      combine(
        connectionManager.extensionHostListening,
        connectionManager.extensionHostPort,
        connectionManager.extensionPairingPin,
        connectionManager.connectionState,
      ) { listening, port, pin, connState ->
        ExtensionHostInfo(
          isListening = listening,
          ipAddresses = _uiState.value.extensionHostInfo.ipAddresses,
          port = port,
          pairingPin = pin,
          connectedExtensionName = (connState as? ConnectionState.Connected)?.serverName,
        )
      }.collect { hostInfo ->
        _uiState.update { state ->
          state.copy(
            extensionHostInfo =
              hostInfo.copy(ipAddresses = state.extensionHostInfo.ipAddresses)
          )
        }
      }
    }

    startExtensionHost(silent = true)
    refreshExtensionIps()
  }

  fun startExtensionHost(silent: Boolean = false) {
    viewModelScope.launch {
      val token = settingsRepository.getOrCreateExtensionHostToken()
      val port = withContext(Dispatchers.IO) { connectionManager.startExtensionHost(token) }
      refreshExtensionIps()
      if (!silent) {
        showMessage("Extension listener active on port $port.")
      }
    }
  }

  fun stopExtensionHost() {
    connectionManager.stopExtensionHost()
    syncMediaNotificationService()
    showMessage("Browser extension listener stopped.")
  }

  fun rotateExtensionPin() {
    val newPin = connectionManager.rotateExtensionPin()
    showMessage("Generated new pairing PIN: $newPin")
  }

  fun revokeExtensionPairing() {
    viewModelScope.launch {
      withContext(Dispatchers.IO) { connectionManager.stopExtensionHost() }
      delay(80)
      val freshToken = settingsRepository.rotateExtensionHostToken()
      val newPin = connectionManager.rotateExtensionPin()
      withContext(Dispatchers.IO) { connectionManager.startExtensionHost(freshToken) }
      refreshExtensionIps()
      syncMediaNotificationService()
      showMessage("Previous extension pairing revoked. Enter PIN $newPin to pair again.")
    }
  }

  fun testExtensionPing() {
    if (_uiState.value.isTestingPing) return
    viewModelScope.launch {
      _uiState.update { it.copy(isTestingPing = true) }
      commandManager
        .ping()
        .onSuccess { result ->
          val tabLabel = if (result.tabCount == 1) "1 YouTube tab" else "${result.tabCount} YouTube tabs"
          val summary = "Pong in ${result.latencyMs} ms • $tabLabel"
          _uiState.update { it.copy(isTestingPing = false, lastPingSummary = summary) }
          showMessage("Test ping OK: $summary")
        }
        .onFailure { err ->
          val message = err.message ?: "Test ping failed."
          _uiState.update { it.copy(isTestingPing = false, lastPingSummary = "Ping failed: $message") }
          showMessage(message)
        }
    }
  }

  fun refreshExtensionIps() {
    viewModelScope.launch {
      val ips = withContext(Dispatchers.IO) { discoveryManager.getLocalWifiIpv4Addresses() }
      _uiState.update { state ->
        state.copy(extensionHostInfo = state.extensionHostInfo.copy(ipAddresses = ips))
      }
    }
  }

  fun syncMediaNotificationService() {
    val state = _uiState.value
    val activeConnection = state.connectionState is ConnectionState.Connected
    val hasPermission =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
          getApplication(),
          Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
      } else {
        true
      }

    if (activeConnection && state.settings.mediaNotificationEnabled && hasPermission) {
      runCatching { RemoteMediaService.startOrUpdate(getApplication()) }
    } else {
      runCatching { RemoteMediaService.stop(getApplication()) }
    }
  }

  fun disconnect() {
    sleepTimerJob?.cancel()
    sleepTimerJob = null
    _uiState.update { it.copy(sleepTimerRemainingSeconds = null) }
    connectionManager.disconnect()
    syncMediaNotificationService()
    showMessage("Disconnected from browser extension.")
  }

  // Share to Browser

  fun handleIncomingShare(rawText: String?) {
    val target = ProtocolParser.extractYouTubeShareTarget(rawText)
    if (target == null) {
      if (!rawText.isNullOrBlank()) {
        showMessage("Shared text does not contain a supported YouTube link.")
      }
      return
    }

    if (_uiState.value.connectionState is ConnectionState.Connected) {
      openSharedTargetOnBrowser(target)
    } else {
      _uiState.update { it.copy(pendingSharedTarget = target) }
      showMessage("YouTube link queued. Will open as soon as Chrome/Edge connects.")
    }
  }

  private fun flushPendingShareIfPresent() {
    val pending = _uiState.value.pendingSharedTarget ?: return
    _uiState.update { it.copy(pendingSharedTarget = null) }
    openSharedTargetOnBrowser(pending)
  }

  private fun openSharedTargetOnBrowser(target: YouTubeShareTarget) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusyCommand = true) }
      commandManager
        .selectVideoTarget(target)
        .onSuccess { status ->
          core.updatePlayerStatus(status)
          _uiState.update { it.copy(playerStatus = status, isBusyCommand = false) }
          showMessage("Opened shared video in browser.")
        }
        .onFailure { err ->
          _uiState.update { it.copy(isBusyCommand = false) }
          showMessage(err.message ?: "Unable to open shared YouTube link in browser.")
        }
    }
  }

  // Playback Controls

  fun playPause() = runPlayerCommand { commandManager.playPause() }

  fun nextVideo() = runPlayerCommand { commandManager.nextVideo() }

  fun previousVideo() = runPlayerCommand { commandManager.previousVideo() }

  fun seekForward() {
    val step = _uiState.value.settings.seekStepSeconds
    runPlayerCommand { commandManager.seekForward(step) }
  }

  fun seekBackward() {
    val step = _uiState.value.settings.seekStepSeconds
    runPlayerCommand { commandManager.seekBackward(step) }
  }

  fun seekTo(seconds: Double) {
    _uiState.update { it.copy(playerStatus = it.playerStatus.copy(currentTime = seconds)) }
    runPlayerCommand { commandManager.seekTo(seconds) }
  }

  fun volumeUp() = runPlayerCommand { commandManager.volumeUp() }

  fun volumeDown() = runPlayerCommand { commandManager.volumeDown() }

  fun setVolume(volume: Int) {
    _uiState.update {
      it.copy(playerStatus = it.playerStatus.copy(volume = volume.coerceIn(0, 100), muted = volume == 0))
    }
    runPlayerCommand { commandManager.setVolume(volume) }
  }

  fun toggleMute() {
    val currentlyMuted = _uiState.value.playerStatus.muted
    runPlayerCommand {
      if (currentlyMuted) commandManager.unmute() else commandManager.mute()
    }
  }

  fun toggleFullscreen() = runPlayerCommand { commandManager.toggleFullscreen() }

  fun toggleTheaterMode() = runPlayerCommand { commandManager.toggleTheaterMode() }

  fun toggleSubtitles() = runPlayerCommand { commandManager.toggleSubtitles() }

  fun setPlaybackSpeed(speed: Double) {
    _uiState.update { it.copy(showSpeedDialog = false) }
    runPlayerCommand { commandManager.setPlaybackSpeed(speed) }
  }

  fun refreshPlayerStatus() {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusyCommand = true) }
      val tabsResult = commandManager.listYouTubeTabs()
      tabsResult.onSuccess { snapshot ->
        _uiState.update {
          it.copy(
            browserConnected = snapshot.browserConnected,
            cdpStatus = snapshot.cdpStatus,
            browserGuidance = snapshot.guidance,
            youtubeTabs = snapshot.tabs,
            activeTabId = snapshot.activeTabId,
          )
        }
      }
      val statusResult = commandManager.getPlayerStatus()
      statusResult
        .onSuccess { status ->
          core.updatePlayerStatus(status)
          _uiState.update { it.copy(playerStatus = status, isBusyCommand = false) }
        }
        .onFailure { err ->
          _uiState.update { it.copy(isBusyCommand = false) }
          showMessage(err.message ?: "Failed to refresh status.")
        }
    }
  }

  fun openTabPicker() {
    _uiState.update { it.copy(showTabPicker = true) }
    viewModelScope.launch {
      commandManager.listYouTubeTabs().onSuccess { snapshot ->
        _uiState.update {
          it.copy(
            browserConnected = snapshot.browserConnected,
            youtubeTabs = snapshot.tabs,
            activeTabId = snapshot.activeTabId,
            browserGuidance = snapshot.guidance,
          )
        }
      }
    }
  }

  fun closeTabPicker() {
    _uiState.update { it.copy(showTabPicker = false) }
  }

  fun selectYouTubeTab(tabId: String) {
    _uiState.update { it.copy(showTabPicker = false) }
    viewModelScope.launch {
      commandManager
        .selectYouTubeTab(tabId)
        .onSuccess { tabs ->
          _uiState.update { it.copy(youtubeTabs = tabs, activeTabId = tabId) }
          refreshPlayerStatus()
        }
        .onFailure { err -> showMessage(err.message ?: "Unable to switch tab.") }
    }
  }

  fun openSpeedDialog() {
    _uiState.update { it.copy(showSpeedDialog = true) }
  }

  fun closeSpeedDialog() {
    _uiState.update { it.copy(showSpeedDialog = false) }
  }

  // Chapters & Up Next Queue

  fun openChaptersQueueSheet() {
    _uiState.update { it.copy(showChaptersQueueSheet = true, isLoadingChaptersQueue = true) }
    viewModelScope.launch {
      commandManager
        .getChaptersAndQueue()
        .onSuccess { data ->
          _uiState.update { it.copy(chaptersAndQueue = data, isLoadingChaptersQueue = false) }
        }
        .onFailure { err ->
          _uiState.update { it.copy(isLoadingChaptersQueue = false) }
          showMessage(err.message ?: "Unable to load chapters or queue.")
        }
    }
  }

  fun closeChaptersQueueSheet() {
    _uiState.update { it.copy(showChaptersQueueSheet = false) }
  }

  fun jumpToChapter(seconds: Int) {
    _uiState.update { it.copy(showChaptersQueueSheet = false) }
    seekTo(seconds.toDouble())
  }

  fun playQueueItem(videoId: String) {
    _uiState.update { it.copy(showChaptersQueueSheet = false, isBusyCommand = true) }
    viewModelScope.launch {
      commandManager
        .selectVideo(videoId)
        .onSuccess { status ->
          core.updatePlayerStatus(status)
          _uiState.update { it.copy(playerStatus = status, isBusyCommand = false) }
        }
        .onFailure { err ->
          _uiState.update { it.copy(isBusyCommand = false) }
          showMessage(err.message ?: "Unable to play queued video.")
        }
    }
  }

  // Sleep Timer

  fun openSleepTimerDialog() {
    _uiState.update { it.copy(showSleepTimerDialog = true) }
  }

  fun closeSleepTimerDialog() {
    _uiState.update { it.copy(showSleepTimerDialog = false) }
  }

  fun startSleepTimer(minutes: Int) {
    val totalSeconds = minutes.coerceAtLeast(1) * 60
    sleepTimerJob?.cancel()
    _uiState.update {
      it.copy(showSleepTimerDialog = false, sleepTimerRemainingSeconds = totalSeconds)
    }
    sleepTimerJob =
      viewModelScope.launch {
        var remaining = totalSeconds
        while (remaining > 0) {
          delay(1000L)
          remaining--
          _uiState.update { it.copy(sleepTimerRemainingSeconds = remaining) }
        }
        _uiState.update { it.copy(sleepTimerRemainingSeconds = null) }
        if (_uiState.value.connectionState is ConnectionState.Connected) {
          commandManager.pause().onSuccess { status ->
            core.updatePlayerStatus(status)
            _uiState.update { it.copy(playerStatus = status) }
          }
          showMessage("Sleep timer ended — browser playback paused.")
        }
      }
  }

  fun cancelSleepTimer() {
    sleepTimerJob?.cancel()
    sleepTimerJob = null
    _uiState.update {
      it.copy(showSleepTimerDialog = false, sleepTimerRemainingSeconds = null)
    }
    showMessage("Sleep timer canceled.")
  }

  // Search

  fun openSearchSheet() {
    _uiState.update { it.copy(showSearchSheet = true) }
  }

  fun closeSearchSheet() {
    _uiState.update { it.copy(showSearchSheet = false) }
  }

  fun updateSearchQuery(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
  }

  fun submitSearch() {
    val query = _uiState.value.searchQuery.trim()
    if (query.isEmpty()) return
    searchJob?.cancel()
    searchJob =
      viewModelScope.launch {
        _uiState.update { it.copy(isSearchingYouTube = true) }
        commandManager
          .searchYouTube(query)
          .onSuccess { items ->
            _uiState.update { it.copy(searchResults = items, isSearchingYouTube = false) }
            if (items.isEmpty()) {
              showMessage("No YouTube videos found for \"$query\".")
            }
          }
          .onFailure { err ->
            _uiState.update { it.copy(isSearchingYouTube = false) }
            showMessage(err.message ?: "YouTube search failed.")
          }
      }
  }

  fun selectSearchResult(item: SearchResultItem) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusyCommand = true, showSearchSheet = false) }
      commandManager
        .selectVideo(item.videoId)
        .onSuccess { status ->
          core.updatePlayerStatus(status)
          _uiState.update {
            it.copy(
              playerStatus = status,
              isBusyCommand = false,
              searchResults = emptyList(),
              searchQuery = "",
            )
          }
        }
        .onFailure { err ->
          _uiState.update { it.copy(isBusyCommand = false) }
          showMessage(err.message ?: "Unable to open selected video.")
        }
    }
  }

  fun clearSearchResults() {
    _uiState.update { it.copy(searchResults = emptyList(), searchQuery = "") }
  }

  // Settings Updates

  fun updateSeekStep(seconds: Int) {
    viewModelScope.launch { settingsRepository.updateSeekStep(seconds) }
  }

  fun updateHapticsEnabled(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.updateHapticsEnabled(enabled) }
  }

  fun updateDarkThemeOnly(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.updateDarkThemeOnly(enabled) }
  }

  fun updateKeepScreenOn(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.updateKeepScreenOn(enabled) }
  }

  fun updateHardwareVolumeControl(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.updateHardwareVolumeControl(enabled) }
  }

  fun updateMediaNotificationEnabled(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.updateMediaNotificationEnabled(enabled) }
  }

  fun clearMessage() {
    _uiState.update { it.copy(snackbarMessage = null) }
  }

  private fun showMessage(msg: String) {
    _uiState.update { it.copy(snackbarMessage = msg) }
  }

  private fun runPlayerCommand(block: suspend () -> Result<PlayerStatus>) {
    viewModelScope.launch {
      block()
        .onSuccess { status ->
          core.updatePlayerStatus(status)
          _uiState.update { it.copy(playerStatus = status, browserGuidance = null) }
        }
        .onFailure { err -> showMessage(err.message ?: "Command failed.") }
    }
  }
}
