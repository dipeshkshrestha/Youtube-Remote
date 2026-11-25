package com.example.network

import com.example.model.DiscoveredDesktop
import com.example.model.PairingQrPayload
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DeviceDiscoveryManager {

  companion object {
    const val DEFAULT_DISCOVERY_PORT = 8766
    const val DISCOVERY_MAGIC = "YT_REMOTE_DISCOVER_V1"
  }

  fun validateHostAndPort(hostInput: String, portInput: String): Result<Pair<String, Int>> {
    val cleanHost = hostInput.trim()
    if (cleanHost.isEmpty()) {
      return Result.failure(IllegalArgumentException("Enter the desktop IP address."))
    }
    if (cleanHost.contains("://") || cleanHost.contains("/") || cleanHost.contains(" ")) {
      return Result.failure(
        IllegalArgumentException("Enter only the IP address or local hostname (e.g. 192.168.1.42).")
      )
    }

    val port = portInput.trim().toIntOrNull()
    if (port == null || port !in 1..65535) {
      return Result.failure(
        IllegalArgumentException("Port must be a number between 1 and 65535.")
      )
    }
    return Result.success(cleanHost to port)
  }

  fun parseQrPayload(rawQrText: String): Result<PairingQrPayload> {
    val parsed = ProtocolParser.parsePairingPayload(rawQrText)
      ?: return Result.failure(
        IllegalArgumentException("Unrecognized QR code. Scan the QR code shown by the YouTube Remote desktop server.")
      )
    return Result.success(parsed)
  }

  suspend fun isHostReachable(host: String, port: Int, timeoutMs: Int = 1500): Boolean =
    withContext(Dispatchers.IO) {
      try {
        Socket().use { socket ->
          socket.connect(InetSocketAddress(host, port), timeoutMs)
          true
        }
      } catch (_: Exception) {
        false
      }
    }

  suspend fun resolveReachableHost(payload: PairingQrPayload): String {
    for (candidate in payload.hosts) {
      if (isHostReachable(candidate, payload.port, timeoutMs = 1200)) {
        return candidate
      }
    }
    return payload.host
  }

  suspend fun discoverDesktopsOnLan(
    discoveryPort: Int = DEFAULT_DISCOVERY_PORT,
    timeoutMs: Int = 1500,
  ): List<DiscoveredDesktop> =
    withContext(Dispatchers.IO) {
      val discovered = linkedMapOf<String, DiscoveredDesktop>()
      var socket: DatagramSocket? = null
      try {
        socket = DatagramSocket().apply {
          broadcast = true
          soTimeout = 300
        }

        val probeBytes = DISCOVERY_MAGIC.toByteArray(Charsets.UTF_8)
        val targets = collectBroadcastAddresses()
        for (addr in targets) {
          try {
            val packet = DatagramPacket(probeBytes, probeBytes.size, addr, discoveryPort)
            socket.send(packet)
          } catch (_: Exception) {
            // Skip unreachable interface broadcast address
          }
        }

        val deadline = System.currentTimeMillis() + timeoutMs
        val buffer = ByteArray(4096)
        while (System.currentTimeMillis() < deadline) {
          val reply = DatagramPacket(buffer, buffer.size)
          try {
            socket.receive(reply)
            val text = String(reply.data, 0, reply.length, Charsets.UTF_8)
            val parsed = ProtocolParser.parseDiscoveredDesktop(text)
            if (parsed != null) {
              val senderHost = reply.address?.hostAddress?.takeIf { it.isNotBlank() }
              val preferredHost =
                if (senderHost != null && senderHost in parsed.hosts) senderHost else parsed.host
              val entry = parsed.copy(host = preferredHost)
              val key = "${entry.serverName}:${entry.port}:${entry.host}"
              discovered[key] = entry
            }
          } catch (_: SocketTimeoutException) {
            // Poll loop continues until deadline
          }
        }
      } catch (_: Exception) {
        // Return whatever was discovered
      } finally {
        try {
          socket?.close()
        } catch (_: Exception) {}
      }
      discovered.values.toList()
    }

  private fun collectBroadcastAddresses(): List<InetAddress> {
    val result = linkedSetOf<InetAddress>()
    runCatching { result.add(InetAddress.getByName("255.255.255.255")) }
    runCatching {
      val interfaces = NetworkInterface.getNetworkInterfaces()
      while (interfaces != null && interfaces.hasMoreElements()) {
        val ni = interfaces.nextElement()
        if (!ni.isUp || ni.isLoopback) continue
        for (ifaceAddr in ni.interfaceAddresses) {
          ifaceAddr.broadcast?.let { result.add(it) }
        }
      }
    }
    return result.toList()
  }
}
