package com.example.network

import android.os.Build
import com.example.model.BrowserStatusSnapshot
import com.example.model.CommandResponse
import com.example.model.ConnectionState
import com.example.model.PairedComputer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

class WebSocketConnectionManager(
  private val okHttpClient: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(6, TimeUnit.SECONDS)
      .readTimeout(0, TimeUnit.MILLISECONDS)
      .pingInterval(15, TimeUnit.SECONDS)
      .build(),
  private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {

  private data class ActiveCredentials(
    val host: String,
    val port: Int,
    val token: String?,
    val pin: String?,
    val serverNameHint: String,
  )

  private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
  val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

  private val _browserStatusEvents = MutableSharedFlow<BrowserStatusSnapshot>(extraBufferCapacity = 16)
  val browserStatusEvents: SharedFlow<BrowserStatusSnapshot> = _browserStatusEvents.asSharedFlow()

  private val _pairedEvents = MutableSharedFlow<PairedComputer>(extraBufferCapacity = 4)
  val pairedEvents: SharedFlow<PairedComputer> = _pairedEvents.asSharedFlow()

  private val pendingRequests = ConcurrentHashMap<String, CompletableDeferred<CommandResponse>>()

  private var webSocket: WebSocket? = null
  private var activeCredentials: ActiveCredentials? = null
  private var manualDisconnect = false
  private var autoReconnectEnabled = true
  private var reconnectJob: Job? = null
  private var reconnectAttempt = 0
  private var connectionGeneration = 0

  fun setAutoReconnectEnabled(enabled: Boolean) {
    autoReconnectEnabled = enabled
    if (!enabled) {
      reconnectJob?.cancel()
      reconnectJob = null
    }
  }

  fun setSearchingState(target: String) {
    _connectionState.value = ConnectionState.Searching(target)
  }

  fun connect(
    host: String,
    port: Int,
    token: String? = null,
    pin: String? = null,
    serverNameHint: String = "Desktop",
  ) {
    reconnectJob?.cancel()
    reconnectJob = null
    manualDisconnect = false
    reconnectAttempt = 0

    activeCredentials =
      ActiveCredentials(
        host = host.trim(),
        port = port,
        token = token?.trim()?.takeIf { it.isNotEmpty() },
        pin = pin?.trim()?.takeIf { it.isNotEmpty() },
        serverNameHint = serverNameHint,
      )

    openSocket(activeCredentials!!, isReconnect = false)
  }

  fun disconnect() {
    manualDisconnect = true
    reconnectJob?.cancel()
    reconnectJob = null
    activeCredentials = null
    connectionGeneration++

    failAllPending("Disconnected from desktop server.")
    webSocket?.close(1000, "User disconnected")
    webSocket = null
    _connectionState.value = ConnectionState.Disconnected
  }

  suspend fun sendRawCommand(payload: JSONObject, requestId: String, timeoutMs: Long = 6500): CommandResponse {
    val socket = webSocket
    if (socket == null || _connectionState.value !is ConnectionState.Connected) {
      return CommandResponse(
        requestId = requestId,
        success = false,
        action = payload.optString("action"),
        resultJson = null,
        errorCode = "NOT_CONNECTED",
        errorMessage = "Connect to your desktop server first.",
      )
    }

    val deferred = CompletableDeferred<CommandResponse>()
    pendingRequests[requestId] = deferred

    val sent = socket.send(payload.toString())
    if (!sent) {
      pendingRequests.remove(requestId)
      return CommandResponse(
        requestId = requestId,
        success = false,
        action = payload.optString("action"),
        resultJson = null,
        errorCode = "SEND_FAILED",
        errorMessage = "Unable to send command over WebSocket.",
      )
    }

    return try {
      kotlinx.coroutines.withTimeout(timeoutMs) { deferred.await() }
    } catch (_: Exception) {
      pendingRequests.remove(requestId)
      CommandResponse(
        requestId = requestId,
        success = false,
        action = payload.optString("action"),
        resultJson = null,
        errorCode = "REQUEST_TIMEOUT",
        errorMessage = "Desktop server did not respond in time.",
      )
    }
  }

  private fun openSocket(creds: ActiveCredentials, isReconnect: Boolean) {
    connectionGeneration++
    val myGeneration = connectionGeneration

    webSocket?.cancel()
    webSocket = null

    if (!isReconnect) {
      _connectionState.value = ConnectionState.Connecting(creds.host, creds.port)
    }

    val request = Request.Builder().url("ws://${creds.host}:${creds.port}").build()

    webSocket =
      okHttpClient.newWebSocket(
        request,
        object : WebSocketListener() {
          override fun onMessage(ws: WebSocket, text: String) {
            if (myGeneration != connectionGeneration) return
            handleIncomingMessage(ws, creds, text)
          }

          override fun onClosed(ws: WebSocket, code: Int, reason: String) {
            if (myGeneration != connectionGeneration) return
            handleSocketEnded(creds, closeCode = code, reason = reason, isFailure = false)
          }

          override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
            if (myGeneration != connectionGeneration) return
            handleSocketEnded(
              creds,
              closeCode = -1,
              reason = t.message ?: "Connection lost",
              isFailure = true,
            )
          }
        },
      )
  }

  private fun handleIncomingMessage(ws: WebSocket, creds: ActiveCredentials, rawText: String) {
    val json =
      try {
        JSONObject(rawText)
      } catch (_: Exception) {
        return
      }

    when (json.optString("type")) {
      "hello" -> {
        val authJson =
          JSONObject().apply {
            put("type", "auth")
            if (!creds.token.isNullOrEmpty()) {
              put("token", creds.token)
            } else if (!creds.pin.isNullOrEmpty()) {
              put("pin", creds.pin)
            }
            put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
          }
        ws.send(authJson.toString())
      }

      "auth_result" -> {
        val success = json.optBoolean("success", false)
        if (success) {
          val serverName = json.optString("serverName", creds.serverNameHint).ifBlank { creds.serverNameHint }
          val issuedToken = json.optString("token", creds.token ?: "")
          activeCredentials = creds.copy(token = issuedToken.ifBlank { creds.token }, serverNameHint = serverName)
          reconnectAttempt = 0
          _connectionState.value = ConnectionState.Connected(serverName, creds.host, creds.port)

          if (issuedToken.isNotBlank()) {
            _pairedEvents.tryEmit(
              PairedComputer(
                host = creds.host,
                port = creds.port,
                token = issuedToken,
                serverName = serverName,
                lastConnectedAtMs = System.currentTimeMillis(),
              )
            )
          }
        } else {
          val errorMsg = json.optString("error", "Invalid pairing token or PIN.")
          manualDisconnect = true
          _connectionState.value = ConnectionState.AuthenticationFailed(errorMsg)
          ws.close(4001, "Auth failed")
        }
      }

      "response" -> {
        val response = ProtocolParser.parseCommandResponse(json)
        val reqId = response.requestId
        if (reqId != null) {
          pendingRequests.remove(reqId)?.complete(response)
        }
      }

      "event" -> {
        if (json.optString("event") == "player_status") {
          val data = json.optJSONObject("data") ?: return
          val snapshot = ProtocolParser.parseBrowserStatusSnapshot(data)
          _browserStatusEvents.tryEmit(snapshot)
        }
      }
    }
  }

  private fun handleSocketEnded(
    creds: ActiveCredentials,
    closeCode: Int,
    reason: String,
    isFailure: Boolean,
  ) {
    failAllPending(reason.ifBlank { "WebSocket disconnected." })
    webSocket = null

    if (manualDisconnect || closeCode == 4001 || closeCode == 4000) {
      if (_connectionState.value !is ConnectionState.AuthenticationFailed) {
        _connectionState.value = ConnectionState.Disconnected
      }
      return
    }

    if (!autoReconnectEnabled || creds.token.isNullOrEmpty()) {
      _connectionState.value = ConnectionState.Disconnected
      return
    }

    scheduleReconnect(creds)
  }

  private fun scheduleReconnect(creds: ActiveCredentials) {
    if (reconnectJob?.isActive == true) return
    reconnectJob =
      scope.launch {
        reconnectAttempt++
        val delayMs = min(15_000L, 1_500L * (1L shl min(reconnectAttempt - 1, 3)))
        _connectionState.value = ConnectionState.Reconnecting(creds.host, creds.port, reconnectAttempt)
        delay(delayMs)
        if (!manualDisconnect && activeCredentials != null) {
          openSocket(activeCredentials!!, isReconnect = true)
        }
      }
  }

  private fun failAllPending(message: String) {
    val entries = pendingRequests.entries.toList()
    pendingRequests.clear()
    for ((id, deferred) in entries) {
      deferred.complete(
        CommandResponse(
          requestId = id,
          success = false,
          action = null,
          resultJson = null,
          errorCode = "CONNECTION_CLOSED",
          errorMessage = message,
        )
      )
    }
  }
}
