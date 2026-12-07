package com.example

import com.example.network.ProtocolParser
import com.example.network.WebSocketCodec
import com.example.ui.components.formatCountdown
import com.example.ui.components.formatTimestamp
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.net.InetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteValidationTest {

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
  fun `WebSocketCodec computes RFC 6455 handshake accept header accurately`() {
    assertEquals(
      "s3pPLMBiTxaQ9kYGzzhZRbK+xOo=",
      WebSocketCodec.computeWebSocketAccept("dGhlIHNhbXBsZSBub25jZQ=="),
    )
  }

  @Test
  fun `WebSocketCodec encodes and decodes short and extended frames including client masking`() {
    val shortText = "hello extension"
    val shortEncoded =
      WebSocketCodec.encodeServerFrame(
        WebSocketCodec.OPCODE_TEXT,
        shortText.toByteArray(Charsets.UTF_8),
      )
    val shortFrame = WebSocketCodec.readFrame(DataInputStream(ByteArrayInputStream(shortEncoded)))
    assertTrue(shortFrame.fin)
    assertEquals(WebSocketCodec.OPCODE_TEXT, shortFrame.opcode)
    assertEquals(shortText, shortFrame.payload.toString(Charsets.UTF_8))

    val mediumText = "yt-remote-".repeat(25)
    val mediumEncoded =
      WebSocketCodec.encodeServerFrame(
        WebSocketCodec.OPCODE_TEXT,
        mediumText.toByteArray(Charsets.UTF_8),
      )
    val mediumFrame = WebSocketCodec.readFrame(DataInputStream(ByteArrayInputStream(mediumEncoded)))
    assertEquals(mediumText, mediumFrame.payload.toString(Charsets.UTF_8))

    val rawPayload = "ping".toByteArray(Charsets.UTF_8)
    val mask = byteArrayOf(0x12, 0x34, 0x56, 0x78)
    val maskedOut = ByteArrayOutputStream()
    maskedOut.write(0x81)
    maskedOut.write(0x80 or rawPayload.size)
    maskedOut.write(mask)
    for (i in rawPayload.indices) {
      maskedOut.write(rawPayload[i].toInt() xor mask[i % 4].toInt())
    }
    val unmasked = WebSocketCodec.readFrame(DataInputStream(ByteArrayInputStream(maskedOut.toByteArray())))
    assertEquals("ping", unmasked.payload.toString(Charsets.UTF_8))
  }

  @Test
  fun `WebSocketCodec validates private LAN addresses and 6-digit PINs`() {
    assertTrue(WebSocketCodec.isPrivateLanAddress(InetAddress.getByName("192.168.1.10")))
    assertTrue(WebSocketCodec.isPrivateLanAddress(InetAddress.getByName("10.0.0.5")))
    assertTrue(WebSocketCodec.isPrivateLanAddress(InetAddress.getByName("172.16.4.2")))
    assertFalse(WebSocketCodec.isPrivateLanAddress(InetAddress.getByName("8.8.8.8")))
    assertFalse(WebSocketCodec.isPrivateLanAddress(null))

    val pin = WebSocketCodec.generateSixDigitPin()
    assertEquals(6, pin.length)
    assertTrue(pin.all { it.isDigit() })
  }
}
