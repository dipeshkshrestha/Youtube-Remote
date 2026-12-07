package com.example.network

import com.example.model.BrowserStatusSnapshot
import com.example.model.CommandResponse
import com.example.model.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

class WebSocketConnectionManager(
  scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {

  private val localServer = LocalWebSocketServer(scope)

  val connectionState: StateFlow<ConnectionState> = localServer.connectionState
  val browserStatusEvents: SharedFlow<BrowserStatusSnapshot> = localServer.browserStatusEvents
  val extensionHostListening: StateFlow<Boolean> = localServer.isListening
  val extensionHostPort: StateFlow<Int> = localServer.listenPort
  val extensionPairingPin: StateFlow<String> = localServer.pairingPin

  fun startExtensionHost(token: String, preferredPort: Int = 8765): Int {
    return localServer.start(token = token, preferredPort = preferredPort)
  }

  fun stopExtensionHost() {
    localServer.stop()
  }

  fun rotateExtensionPin(): String = localServer.rotatePin()

  fun disconnect() {
    localServer.closeActiveClient("Disconnected by user")
  }

  suspend fun sendRawCommand(
    payload: JSONObject,
    requestId: String,
    timeoutMs: Long = 6500,
  ): CommandResponse {
    return localServer.sendCommand(payload, requestId, timeoutMs)
  }
}
