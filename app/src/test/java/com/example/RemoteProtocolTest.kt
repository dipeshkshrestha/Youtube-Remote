package com.example

import com.example.network.DeviceDiscoveryManager
import com.example.network.ProtocolParser
import com.example.ui.components.formatTimestamp
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RemoteProtocolTest {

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
  fun `parsePairingPayload decodes QR payload accurately`() {
    val raw =
      """
      {
        "app": "youtube-remote",
        "version": 1,
        "host": "192.168.1.105",
        "hosts": ["192.168.1.105", "10.0.0.12"],
        "port": 8765,
        "token": "abc123def456",
        "serverName": "OFFICE-PC"
      }
      """.trimIndent()

    val parsed = ProtocolParser.parsePairingPayload(raw)
    assertNotNull(parsed)
    assertEquals("192.168.1.105", parsed!!.host)
    assertEquals(listOf("192.168.1.105", "10.0.0.12"), parsed.hosts)
    assertEquals(8765, parsed.port)
    assertEquals("abc123def456", parsed.token)
    assertEquals("OFFICE-PC", parsed.serverName)

    assertNull(ProtocolParser.parsePairingPayload("""{"app":"other"}"""))
  }

  @Test
  fun `parseBrowserStatusSnapshot decodes player state and tabs`() {
    val json =
      JSONObject(
        """
        {
          "browserConnected": true,
          "cdpStatus": "ready",
          "activeTabId": "tab-1",
          "youtubeTabs": [
            {
              "tabId": "tab-1",
              "title": "Lofi Radio",
              "url": "https://www.youtube.com/watch?v=jfKfPfyJRdk",
              "pageType": "watch",
              "videoId": "jfKfPfyJRdk",
              "active": true
            }
          ],
          "player": {
            "hasVideo": true,
            "playing": true,
            "paused": false,
            "currentTime": 125.5,
            "duration": 3600.0,
            "volume": 65,
            "muted": false,
            "playbackSpeed": 1.25,
            "isFullscreen": true,
            "isTheaterMode": false,
            "subtitlesEnabled": true,
            "title": "Lofi Hip Hop Radio",
            "channelName": "Lofi Girl",
            "videoId": "jfKfPfyJRdk"
          }
        }
        """.trimIndent()
      )

    val snapshot = ProtocolParser.parseBrowserStatusSnapshot(json)
    assertTrue(snapshot.browserConnected)
    assertEquals(1, snapshot.tabs.size)
    val player = snapshot.player
    assertNotNull(player)
    assertTrue(player!!.playing)
    assertFalse(player.paused)
    assertEquals(65, player.volume)
    assertEquals(1.25, player.playbackSpeed, 0.01)
    assertTrue(player.isFullscreen)
    assertTrue(player.subtitlesEnabled)
    assertEquals("Lofi Girl", player.channelName)
  }

  @Test
  fun `formatTimestamp formats mm_ss and hh_mm_ss`() {
    assertEquals("0:05", formatTimestamp(5.0))
    assertEquals("2:05", formatTimestamp(125.0))
    assertEquals("1:01:01", formatTimestamp(3661.0))
  }
}
