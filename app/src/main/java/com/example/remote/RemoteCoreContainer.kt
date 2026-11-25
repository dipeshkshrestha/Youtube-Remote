package com.example.remote

import android.content.Context
import com.example.data.SettingsRepository
import com.example.model.ConnectionState
import com.example.model.PlayerStatus
import com.example.network.DeviceDiscoveryManager
import com.example.network.WebSocketConnectionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class RemoteCoreContainer private constructor(context: Context) {

  val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  val settingsRepository = SettingsRepository(context.applicationContext)
  val discoveryManager = DeviceDiscoveryManager()
  val connectionManager = WebSocketConnectionManager(scope = appScope)
  val commandManager = RemoteCommandManager(connectionManager)

  private val _latestPlayerStatus = MutableStateFlow(PlayerStatus())
  val latestPlayerStatus: StateFlow<PlayerStatus> = _latestPlayerStatus.asStateFlow()

  init {
    appScope.launch {
      connectionManager.connectionState.collect { state ->
        if (state is ConnectionState.Disconnected || state is ConnectionState.AuthenticationFailed) {
          _latestPlayerStatus.value = PlayerStatus()
        }
      }
    }

    appScope.launch {
      connectionManager.browserStatusEvents.collect { snapshot ->
        if (snapshot.player != null) {
          _latestPlayerStatus.value = snapshot.player
        } else if (!snapshot.browserConnected || snapshot.activeTabId == null) {
          _latestPlayerStatus.value = PlayerStatus()
        }
      }
    }

    appScope.launch {
      connectionManager.pairedEvents.collect { paired ->
        settingsRepository.savePairedComputer(paired)
      }
    }
  }

  fun updatePlayerStatus(status: PlayerStatus) {
    _latestPlayerStatus.value = status
  }

  companion object {
    @Volatile private var instance: RemoteCoreContainer? = null

    fun get(context: Context): RemoteCoreContainer {
      return instance
        ?: synchronized(this) {
          instance ?: RemoteCoreContainer(context.applicationContext).also { instance = it }
        }
    }
  }
}
