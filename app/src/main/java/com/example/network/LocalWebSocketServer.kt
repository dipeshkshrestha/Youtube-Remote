package com.example.network

import android.os.Build
import com.example.model.BrowserStatusSnapshot
import com.example.model.CommandResponse
import com.example.model.ConnectionState
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

object WebSocketCodec {
  private const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
  private const val MAX_PAYLOAD_BYTES = 2_000_000L

  const val OPCODE_CONTINUATION = 0x0
  const val OPCODE_TEXT = 0x1
  const val OPCODE_CLOSE = 0x8
  const val OPCODE_PING = 0x9
  const val OPCODE_PONG = 0xA

  data class Frame(val fin: Boolean, val opcode: Int, val payload: ByteArray)

  fun computeWebSocketAccept(clientKey: String): String {
    val digest =
      MessageDigest.getInstance("SHA-1")
        .digest((clientKey.trim() + WS_GUID).toByteArray(Charsets.US_ASCII))
    return Base64.getEncoder().encodeToString(digest)
  }

  fun encodeServerFrame(opcode: Int, payload: ByteArray): ByteArray {
    val len = payload.size
    val out = ByteArrayOutputStream(len + 10)
    out.write(0x80 or (opcode and 0x0F))
    when {
      len <= 125 -> out.write(len)
      len <= 65535 -> {
        out.write(126)
        out.write((len ushr 8) and 0xFF)
        out.write(len and 0xFF)
      }
      else -> {
        out.write(127)
        val longLen = len.toLong()
        for (shift in 56 downTo 0 step 8) {
          out.write(((longLen ushr shift) and 0xFFL).toInt())
        }
      }
    }
    out.write(payload)
    return out.toByteArray()
  }

  fun readFrame(input: DataInputStream): Frame {
    val b0 = input.readUnsignedByte()
    val b1 = input.readUnsignedByte()
    val fin = (b0 and 0x80) != 0
    val opcode = b0 and 0x0F
    val masked = (b1 and 0x80) != 0
    val len7 = b1 and 0x7F

    val payloadLen: Long =
      when (len7) {
        126 -> input.readUnsignedShort().toLong()
        127 -> input.readLong()
        else -> len7.toLong()
      }

    if (payloadLen < 0 || payloadLen > MAX_PAYLOAD_BYTES) {
      throw IOException("Frame payload size out of bounds: $payloadLen")
    }

    val maskKey =
      if (masked) {
        ByteArray(4).also { input.readFully(it) }
      } else {
        null
      }

    val payload = ByteArray(payloadLen.toInt())
    input.readFully(payload)
    if (maskKey != null) {
      for (i in payload.indices) {
        payload[i] = (payload[i].toInt() xor maskKey[i % 4].toInt()).toByte()
      }
    }
    return Frame(fin = fin, opcode = opcode, payload = payload)
  }

  fun isPrivateLanAddress(address: InetAddress?): Boolean {
    if (address == null) return false
    if (address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress) {
      return true
    }
    if (address is Inet4Address) {
      val b = address.address
      val first = b[0].toInt() and 0xFF
      val second = b[1].toInt() and 0xFF
      if (first == 10) return true
      if (first == 172 && second in 16..31) return true
      if (first == 192 && second == 168) return true
      if (first == 127) return true
    }
    return false
  }

  fun generateSixDigitPin(): String {
    val code = SecureRandom().nextInt(900_000) + 100_000
    return code.toString()
  }
}

class LocalWebSocketServer(
  private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {

  private val _isListening = MutableStateFlow(false)
  val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

  private val _listenPort = MutableStateFlow(8765)
  val listenPort: StateFlow<Int> = _listenPort.asStateFlow()

  private val _pairingPin = MutableStateFlow(WebSocketCodec.generateSixDigitPin())
  val pairingPin: StateFlow<String> = _pairingPin.asStateFlow()

  private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
  val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

  private val _browserStatusEvents = MutableSharedFlow<BrowserStatusSnapshot>(extraBufferCapacity = 16)
  val browserStatusEvents: SharedFlow<BrowserStatusSnapshot> = _browserStatusEvents.asSharedFlow()

  private var serverSocket: ServerSocket? = null
  private var acceptJob: Job? = null
  private var activeClientSocket: Socket? = null
  private var activeClientOutput: OutputStream? = null
  private val writeLock = Any()
  private var pairingToken: String = ""
  private val pendingRequests = ConcurrentHashMap<String, CompletableDeferred<CommandResponse>>()
  private var failedAttempts = 0
  private var lockoutUntilMs = 0L

  fun rotatePin(): String {
    val next = WebSocketCodec.generateSixDigitPin()
    _pairingPin.value = next
    return next
  }

  fun start(token: String, preferredPort: Int = 8765): Int {
    pairingToken = token
    if (_isListening.value && serverSocket?.isClosed == false) {
      return _listenPort.value
    }
    stopInternal()

    val socket =
      runCatching { ServerSocket(preferredPort) }.getOrElse { ServerSocket(0) }
    serverSocket = socket
    _listenPort.value = socket.localPort
    _isListening.value = true

    acceptJob =
      scope.launch {
        while (isActive && !socket.isClosed) {
          try {
            val client = socket.accept()
            launch { handleClient(client) }
          } catch (_: Exception) {
            break
          }
        }
      }
    return socket.localPort
  }

  fun stop() {
    acceptJob?.cancel()
    acceptJob = null
    val oldServer = serverSocket
    serverSocket = null
    _isListening.value = false
    scope.launch(Dispatchers.IO) { runCatching { oldServer?.close() } }
    closeActiveClient("Host stopped")
  }

  private fun stopInternal() {
    acceptJob?.cancel()
    acceptJob = null
    val oldServer = serverSocket
    serverSocket = null
    _isListening.value = false
    runCatching { oldServer?.close() }
    closeActiveClientSync("Host stopped", emitDisconnected = true)
  }

  fun closeActiveClient(reason: String = "Disconnected", emitDisconnected: Boolean = true) {
    failAllPending(reason)
    val oldOutput: OutputStream?
    val oldSocket: Socket?
    synchronized(writeLock) {
      oldOutput = activeClientOutput
      activeClientOutput = null
      oldSocket = activeClientSocket
      activeClientSocket = null
    }
    if (emitDisconnected) {
      _connectionState.value = ConnectionState.Disconnected
    }
    scope.launch(Dispatchers.IO) {
      closeQuietly(oldOutput, oldSocket)
    }
  }

  private fun closeActiveClientSync(reason: String, emitDisconnected: Boolean) {
    failAllPending(reason)
    val oldOutput: OutputStream?
    val oldSocket: Socket?
    synchronized(writeLock) {
      oldOutput = activeClientOutput
      activeClientOutput = null
      oldSocket = activeClientSocket
      activeClientSocket = null
    }
    if (emitDisconnected) {
      _connectionState.value = ConnectionState.Disconnected
    }
    closeQuietly(oldOutput, oldSocket)
  }

  private fun closeQuietly(output: OutputStream?, socket: Socket?) {
    synchronized(writeLock) {
      runCatching {
        output?.let {
          val closePayload = byteArrayOf(((4000 ushr 8) and 0xFF).toByte(), (4000 and 0xFF).toByte())
          it.write(WebSocketCodec.encodeServerFrame(WebSocketCodec.OPCODE_CLOSE, closePayload))
          it.flush()
        }
      }
    }
    runCatching { socket?.close() }
  }

  suspend fun sendCommand(payload: JSONObject, requestId: String, timeoutMs: Long = 6500): CommandResponse {
    if (_connectionState.value !is ConnectionState.Connected) {
      return CommandResponse(
        requestId = requestId,
        success = false,
        action = payload.optString("action"),
        resultJson = null,
        errorCode = "NOT_CONNECTED",
        errorMessage = "Connect the Chrome/Edge browser extension first.",
      )
    }

    val deferred = CompletableDeferred<CommandResponse>()
    pendingRequests[requestId] = deferred

    val encodedFrame =
      WebSocketCodec.encodeServerFrame(
        WebSocketCodec.OPCODE_TEXT,
        payload.toString().toByteArray(Charsets.UTF_8),
      )

    val writeFailure: String? =
      withContext(Dispatchers.IO) {
        synchronized(writeLock) {
          val out = activeClientOutput
          if (out == null || _connectionState.value !is ConnectionState.Connected) {
            return@synchronized "NOT_CONNECTED"
          }
          try {
            out.write(encodedFrame)
            out.flush()
            null
          } catch (e: Exception) {
            e.message ?: e::class.java.simpleName
          }
        }
      }

    if (writeFailure == "NOT_CONNECTED") {
      pendingRequests.remove(requestId)
      return CommandResponse(
        requestId = requestId,
        success = false,
        action = payload.optString("action"),
        resultJson = null,
        errorCode = "NOT_CONNECTED",
        errorMessage = "Connect the Chrome/Edge browser extension first.",
      )
    }

    if (writeFailure != null) {
      pendingRequests.remove(requestId)
      closeActiveClient("Connection write failed: $writeFailure")
      return CommandResponse(
        requestId = requestId,
        success = false,
        action = payload.optString("action"),
        resultJson = null,
        errorCode = "SEND_FAILED",
        errorMessage = "Unable to send command to browser extension ($writeFailure).",
      )
    }

    return try {
      withTimeout(timeoutMs) { deferred.await() }
    } catch (_: Exception) {
      pendingRequests.remove(requestId)
      CommandResponse(
        requestId = requestId,
        success = false,
        action = payload.optString("action"),
        resultJson = null,
        errorCode = "REQUEST_TIMEOUT",
        errorMessage = "Browser extension did not respond in time.",
      )
    }
  }

  private fun sendText(output: OutputStream, text: String) {
    synchronized(writeLock) {
      output.write(
        WebSocketCodec.encodeServerFrame(
          WebSocketCodec.OPCODE_TEXT,
          text.toByteArray(Charsets.UTF_8),
        )
      )
      output.flush()
    }
  }

  private fun handleClient(socket: Socket) {
    try {
      socket.tcpNoDelay = true
      if (!WebSocketCodec.isPrivateLanAddress(socket.inetAddress)) {
        socket.getOutputStream().write("HTTP/1.1 403 Forbidden\r\n\r\n".toByteArray(Charsets.US_ASCII))
        socket.close()
        return
      }

      val bufferedIn = BufferedInputStream(socket.getInputStream())
      val headerText = readHttpUpgradeHeaders(bufferedIn)
      if (headerText == null) {
        socket.close()
        return
      }

      val wsKey = extractHeader(headerText, "Sec-WebSocket-Key")
      if (wsKey.isNullOrBlank()) {
        socket.getOutputStream().write("HTTP/1.1 400 Bad Request\r\n\r\n".toByteArray(Charsets.US_ASCII))
        socket.close()
        return
      }

      val accept = WebSocketCodec.computeWebSocketAccept(wsKey)
      val response =
        "HTTP/1.1 101 Switching Protocols\r\n" +
          "Upgrade: websocket\r\n" +
          "Connection: Upgrade\r\n" +
          "Sec-WebSocket-Accept: $accept\r\n\r\n"
      val out = socket.getOutputStream()
      out.write(response.toByteArray(Charsets.US_ASCII))
      out.flush()

      val remoteIp = socket.inetAddress?.hostAddress ?: "Desktop"
      val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
      val helloJson =
        JSONObject().apply {
          put("type", "hello")
          put("protocolVersion", "1.0.0")
          put("serverName", deviceName)
          put("authRequired", true)
          put("authTimeoutMs", 15000)
        }
      sendText(out, helloJson.toString())

      val dataIn = DataInputStream(bufferedIn)
      var authenticated = false
      var extensionLabel = "Browser Extension"
      val messageBuffer = ByteArrayOutputStream()

      while (!socket.isClosed) {
        val frame = WebSocketCodec.readFrame(dataIn)
        when (frame.opcode) {
          WebSocketCodec.OPCODE_CLOSE -> break
          WebSocketCodec.OPCODE_PING -> {
            synchronized(writeLock) {
              out.write(WebSocketCodec.encodeServerFrame(WebSocketCodec.OPCODE_PONG, frame.payload))
              out.flush()
            }
          }
          WebSocketCodec.OPCODE_PONG -> Unit
          WebSocketCodec.OPCODE_TEXT,
          WebSocketCodec.OPCODE_CONTINUATION -> {
            messageBuffer.write(frame.payload)
            if (frame.fin) {
              val rawText = messageBuffer.toString("UTF-8")
              messageBuffer.reset()
              val json = runCatching { JSONObject(rawText) }.getOrNull() ?: continue
              val msgType = json.optString("type")

              if (!authenticated) {
                if (msgType == "ping") {
                  val pong = JSONObject().put("type", "pong")
                  json.optString("id").takeIf { it.isNotBlank() }?.let { pong.put("id", it) }
                  sendText(out, pong.toString())
                  continue
                }
                if (msgType == "auth") {
                  val now = System.currentTimeMillis()
                  if (now < lockoutUntilMs) {
                    sendText(
                      out,
                      JSONObject()
                        .put("type", "auth_result")
                        .put("success", false)
                        .put("error", "Too many failed attempts. Wait a moment and retry.")
                        .toString(),
                    )
                    break
                  }

                  val providedPin = json.optString("pin").trim()
                  val providedToken = json.optString("token").trim()
                  val validPin = providedPin.isNotEmpty() && providedPin == _pairingPin.value
                  val validToken = providedToken.isNotEmpty() && providedToken == pairingToken

                  if (validPin || validToken) {
                    failedAttempts = 0
                    authenticated = true
                    extensionLabel =
                      json.optString("deviceName", "Browser Extension").ifBlank { "Browser Extension" }

                    if (activeClientSocket != null && activeClientSocket !== socket) {
                      closeActiveClientSync("Replaced by new extension session", emitDisconnected = false)
                    }
                    synchronized(writeLock) {
                      activeClientSocket = socket
                      activeClientOutput = out
                    }
                    _connectionState.value =
                      ConnectionState.Connected(
                        serverName = extensionLabel,
                        host = remoteIp,
                        port = _listenPort.value,
                      )

                    sendText(
                      out,
                      JSONObject()
                        .put("type", "auth_result")
                        .put("success", true)
                        .put("serverName", deviceName)
                        .put("token", pairingToken)
                        .toString(),
                    )
                  } else {
                    failedAttempts++
                    if (failedAttempts >= 5) {
                      lockoutUntilMs = now + 30_000L
                    }
                    sendText(
                      out,
                      JSONObject()
                        .put("type", "auth_result")
                        .put("success", false)
                        .put("error", "Invalid 6-digit pairing PIN or token.")
                        .toString(),
                    )
                    break
                  }
                }
              } else {
                when (msgType) {
                  "ping" -> {
                    val pong = JSONObject().put("type", "pong")
                    json.optString("id").takeIf { it.isNotBlank() }?.let { pong.put("id", it) }
                    sendText(out, pong.toString())
                  }
                  "response" -> {
                    val parsed = ProtocolParser.parseCommandResponse(json)
                    val reqId = parsed.requestId
                    if (reqId != null) {
                      pendingRequests.remove(reqId)?.complete(parsed)
                    }
                  }
                  "event" -> {
                    if (json.optString("event") == "player_status") {
                      val data = json.optJSONObject("data") ?: continue
                      _browserStatusEvents.tryEmit(ProtocolParser.parseBrowserStatusSnapshot(data))
                    }
                  }
                }
              }
            }
          }
        }
      }
    } catch (_: EOFException) {
      // Client closed socket normally
    } catch (_: Exception) {
      // Socket closed or reset
    } finally {
      val wasActive =
        synchronized(writeLock) {
          if (activeClientSocket === socket) {
            activeClientSocket = null
            activeClientOutput = null
            true
          } else {
            false
          }
        }
      if (wasActive) {
        failAllPending("Browser extension disconnected.")
        _connectionState.value = ConnectionState.Disconnected
      }
      runCatching { socket.close() }
    }
  }

  private fun readHttpUpgradeHeaders(input: BufferedInputStream): String? {
    val buffer = ByteArrayOutputStream(512)
    var matched = 0
    while (buffer.size() < 8192) {
      val b = input.read()
      if (b == -1) return null
      buffer.write(b)
      matched =
        when {
          (matched == 0 || matched == 2) && b == '\r'.code -> matched + 1
          matched == 1 && b == '\n'.code -> 2
          matched == 3 && b == '\n'.code -> 4
          else -> if (b == '\r'.code) 1 else 0
        }
      if (matched == 4) {
        return buffer.toString("ISO_8859_1")
      }
    }
    return null
  }

  private fun extractHeader(rawHeaders: String, targetName: String): String? {
    val lines = rawHeaders.split("\r\n")
    for (line in lines) {
      val colon = line.indexOf(':')
      if (colon > 0) {
        val name = line.substring(0, colon).trim()
        if (name.equals(targetName, ignoreCase = true)) {
          return line.substring(colon + 1).trim()
        }
      }
    }
    return null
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
