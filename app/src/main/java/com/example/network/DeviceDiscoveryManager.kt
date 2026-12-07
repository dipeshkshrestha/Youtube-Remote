package com.example.network

import java.net.Inet4Address
import java.net.NetworkInterface

class DeviceDiscoveryManager {

  fun getLocalWifiIpv4Addresses(): List<String> {
    val scored = mutableListOf<Pair<Int, String>>()
    runCatching {
      val interfaces = NetworkInterface.getNetworkInterfaces()
      while (interfaces != null && interfaces.hasMoreElements()) {
        val ni = interfaces.nextElement()
        if (!ni.isUp || ni.isLoopback) continue
        val name = ni.name.lowercase()
        val priority =
          when {
            name.contains("wlan") || name.contains("wifi") -> 0
            name.contains("eth") -> 1
            else -> 2
          }
        for (addr in ni.inetAddresses) {
          if (addr is Inet4Address && !addr.isLoopbackAddress && WebSocketCodec.isPrivateLanAddress(addr)) {
            val ip = addr.hostAddress
            if (!ip.isNullOrBlank()) {
              scored.add(priority to ip)
            }
          }
        }
      }
    }
    return scored.sortedBy { it.first }.map { it.second }.distinct()
  }
}
