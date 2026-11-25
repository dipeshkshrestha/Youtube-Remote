package com.example

import com.example.network.DeviceDiscoveryManager
import com.example.network.ProtocolParser
import com.example.ui.components.formatCountdown
import com.example.ui.components.formatTimestamp
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteValidationTest {

  private val discoveryManager = DeviceDiscoveryManager()

  @Test
  fun `validateHostAndPort accepts LAN IP and rejects invalid ports or URLs`() {
    val valid = discoveryManager.validateHostAndPort("192.168.1.42", "8765")
    assertTrue(valid.isSuccess)
    assertEquals("192.168.1.42" to 8765, valid.getOrNull())

    assertTrue(discoveryManager.validateHostAndPort("ws://192.168.1.42", "8765").isFailure)
    assertTrue(discoveryManager.validateHostAndPort("192.168.1.42", "70000").isFailure)
    assertTrue(discoveryManager.validateHostAndPort("", "8765").isFailure)
  }

  @Test
  fun `formatTimestamp formats mm_ss and hh_mm_ss`() {
    assertEquals("0:05", formatTimestamp(5.0))
    assertEquals("2:05", formatTimestamp(125.0))
    assertEquals("1:01:01", formatTimestamp(3661.0))
    assertEquals("15:00", formatCountdown(900))
    assertEquals("0:05", formatCountdown(5))
  }

  @Test
  fun `extractYouTubeShareTarget extracts videoId from watch, youtu_be, shorts and rejects non-YouTube URLs`() {
    val shareMsg = "Check out this video https://youtu.be/dQw4w9WgXcQ?si=abc123"
    val shortTarget = ProtocolParser.extractYouTubeShareTarget(shareMsg)
    assertEquals("dQw4w9WgXcQ", shortTarget?.videoId)
    assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", shortTarget?.url)

    val watchTarget =
      ProtocolParser.extractYouTubeShareTarget("https://www.youtube.com/watch?v=abcDEF12345&t=42s")
    assertEquals("abcDEF12345", watchTarget?.videoId)

    val shortsTarget =
      ProtocolParser.extractYouTubeShareTarget("https://youtube.com/shorts/xyz987ABC")
    assertEquals("xyz987ABC", shortsTarget?.videoId)

    assertNull(ProtocolParser.extractYouTubeShareTarget("https://evil.example.com/watch?v=dQw4w9WgXcQ"))
    assertNull(ProtocolParser.extractYouTubeShareTarget("plain text with no links"))
  }

  @Test
  fun `zxing encodes and decodes desktop pairing QR payload cleanly`() {
    val pairingJson =
      """{"app":"youtube-remote","version":1,"host":"192.168.1.42","hosts":["192.168.1.42"],"port":8765,"token":"0123456789abcdef0123456789abcdef","serverName":"WIN-DESKTOP"}"""

    val size = 240
    val matrix = QRCodeWriter().encode(pairingJson, BarcodeFormat.QR_CODE, size, size)
    val pixels = IntArray(size * size)
    for (y in 0 until size) {
      for (x in 0 until size) {
        pixels[y * size + x] = if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
      }
    }

    val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(size, size, pixels)))
    val decoded = MultiFormatReader().decode(bitmap)
    assertEquals(pairingJson, decoded.text)
  }
}
