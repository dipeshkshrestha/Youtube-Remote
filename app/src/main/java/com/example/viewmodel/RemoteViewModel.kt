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
import com.example.model.DiscoveredDesktop
import com.example.model.PairedComputer
import com.example.model.PlayerStatus
import com.example.model.SearchResultItem
import com.example.model.YouTubeShareTarget
import com.example.model.YouTubeTab
import com.example.network.ProtocolParser
import com.example.remote.RemoteCoreContainer
import com.example.service.RemoteMediaService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RemoteUiState(
  val connectionState: ConnectionState = ConnectionState.Disconnected,
  val pairedComputer: PairedComputer? = null,
  val settings: AppSettings = AppSettings(),
  val browserConnected: Boolean = false,
  val cdpStatus: String = "unchecked",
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
  val discoveredDesktops: List<DiscoveredDesktop> = emptyList(),
  val isScanningLan: Boolean = false,
  val chaptersAndQueue: ChaptersAndQueue = ChaptersAndQueue(),
  val isLoadingChaptersQueue: Boolean = false,
  val showChaptersQueueSheet: Boolean = false,
  val showSleepTimerDialog: Boolean = false,
  val showSearchSheet: Boolean = false,
  val sleepTimerRemainingSeconds: Int? = null,
  val pendingSharedTarget: YouTubeShareTarget? = null,
)

class RemoteViewModel(application: Application) : AndroidViewModel(application) {

  private val core = RemoteCoreContainer.get(application)
  private val settingsRepository = core.settingsRepository
  private val discoveryManager = core.discoveryManager
  private val connectionManager = core.connectionManager
  private val commandManager = core.commandManager

  private val _uiState = MutableStateFlow(RemoteUiState())
  val uiState: StateFlow<RemoteUiState> = _uiState.asStateFlow()

  private var autoConnectAttempted = false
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
      settingsRepository.pairedComputer.collect { saved ->
        _uiState.update { it.copy(pairedComputer = saved) }
        if (
          !autoConnectAttempted &&
          saved != null &&
          _uiState.value.connectionState is ConnectionState.Disconnected
        ) {
          autoConnectAttempted = true
          connectSavedComputer(saved)
        }
      }
    }

    viewModelScope.launch {
      settingsRepository.appSettings.collect { prefs ->
        connectionManager.setAutoReconnectEnabled(prefs.autoReconnect)
        _uiState.update { it.copy(settings = prefs) }
        syncMediaNotificationService()
      }
    }
  }

  fun syncMediaNotificationService() {
    val state = _uiState.value
    val activeConnection =
      state.connectionState is ConnectionState.Connected ||
        state.connectionState is ConnectionState.Reconnecting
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

  fun discoverDesktops() {
    if (_uiState.value.isScanningLan) return
    viewModelScope.launch {
      _uiState.update { it.copy(isScanningLan = true) }
      val found = discoveryManager.discoverDesktopsOnLan()
      _uiState.update { it.copy(discoveredDesktops = found, isScanningLan = false) }
      if (found.isEmpty()) {
        showMessage("No desktops answered Wi-Fi scan. Make sure the desktop server is running.")
      }
    }
  }

  fun connectSavedComputer(computer: PairedComputer? = _uiState.value.pairedComputer) {
    if (computer == null) {
      showMessage("No saved desktop found. Pair using QR code or manual IP.")
      return
    }
    viewModelScope.launch {
      connectionManager.setSearchingState("${computer.host}:${computer.port}")
      val reachable = discoveryManager.isHostReachable(computer.host, computer.port)
      if (!reachable) {
        connectionManager.connect(
          host = computer.host,
          port = computer.port,
          token = computer.token,
          serverNameHint = computer.serverName,
        )
        showMessage("Desktop not responding on ${computer.host}:${computer.port}. Trying connection…")
      } else {
        connectionManager.connect(
          host = computer.host,
          port = computer.port,
          token = computer.token,
          serverNameHint = computer.serverName,
        )
      }
    }
  }

  fun connectManual(hostInput: String, portInput: String, pinOrToken: String) {
    val hostPortResult = discoveryManager.validateHostAndPort(hostInput, portInput)
    hostPortResult.onFailure { err ->
      showMessage(err.message ?: "Invalid host or port.")
      return
    }

    val cleanSecret = pinOrToken.trim()
    if (cleanSecret.isEmpty()) {
      showMessage("Enter the 6-digit pairing PIN shown on your desktop.")
      return
    }

    val (host, port) = hostPortResult.getOrThrow()
    val isPin = cleanSecret.length == 6 && cleanSecret.all { it.isDigit() }

    viewModelScope.launch {
      connectionManager.setSearchingState("$host:$port")
      val reachable = discoveryManager.isHostReachable(host, port)
      if (!reachable) {
        showMessage("Cannot reach $host:$port on Wi-Fi. Check IP, port, and Windows Firewall.")
      }
      connectionManager.connect(
        host = host,
        port = port,
        token = if (isPin) null else cleanSecret,
        pin = if (isPin) cleanSecret else null,
        serverNameHint = host,
      )
    }
  }

  fun connectFromQrPayload(rawQrText: String) {
    val parsed = discoveryManager.parseQrPayload(rawQrText)
    parsed.onFailure { err ->
      showMessage(err.message ?: "Invalid QR pairing payload.")
      return
    }

    val payload = parsed.getOrThrow()
    viewModelScope.launch {
      connectionManager.setSearchingState(payload.serverName)
      val reachableHost = discoveryManager.resolveReachableHost(payload)
      connectionManager.connect(
        host = reachableHost,
        port = payload.port,
        token = payload.token,
        serverNameHint = payload.serverName,
      )
    }
  }

  fun disconnect() {
    sleepTimerJob?.cancel()
    sleepTimerJob = null
    _uiState.update { it.copy(sleepTimerRemainingSeconds = null) }
    connectionManager.disconnect()
    syncMediaNotificationService()
    showMessage("Disconnected from desktop.")
  }

  fun forgetPairedComputer() {
    viewModelScope.launch {
      connectionManager.disconnect()
      settingsRepository.clearPairedComputer()
      syncMediaNotificationService()
      showMessage("Saved desktop removed.")
    }
  }

  // Share to Desktop

  fun handleIncomingShare(rawText: String?) {
    val target = ProtocolParser.extractYouTubeShareTarget(rawText)
    if (target == null) {
      if (!rawText.isNullOrBlank()) {
        showMessage("Shared text does not contain a supported YouTube link.")
      }
      return
    }

    if (_uiState.value.connectionState is ConnectionState.Connected) {
      openSharedTargetOnDesktop(target)
    } else {
      _uiState.update { it.copy(pendingSharedTarget = target) }
      showMessage("YouTube link queued. Will open as soon as desktop connects.")
      val saved = _uiState.value.pairedComputer
      if (saved != null && _uiState.value.connectionState is ConnectionState.Disconnected) {
        connectSavedComputer(saved)
      }
    }
  }

  private fun flushPendingShareIfPresent() {
    val pending = _uiState.value.pendingSharedTarget ?: return
    _uiState.update { it.copy(pendingSharedTarget = null) }
    openSharedTargetOnDesktop(pending)
  }

  private fun openSharedTargetOnDesktop(target: YouTubeShareTarget) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusyCommand = true) }
      commandManager
        .selectVideoTarget(target)
        .onSuccess { status ->
          core.updatePlayerStatus(status)
          _uiState.update { it.copy(playerStatus = status, isBusyCommand = false) }
          showMessage("Opened shared video on desktop.")
        }
        .onFailure { err ->
          _uiState.update { it.copy(isBusyCommand = false) }
          showMessage(err.message ?: "Unable to open shared YouTube link on desktop.")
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
          showMessage("Sleep timer ended — desktop playback paused.")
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

  fun updateAutoReconnect(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.updateAutoReconnect(enabled) }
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
