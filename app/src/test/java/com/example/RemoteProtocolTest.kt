package com.example

import com.example.network.ProtocolParser
import com.example.ui.components.formatTimestamp
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RemoteProtocolTest {

  @Test
  fun `parseBrowserStatusSnapshot decodes player state and tabs`() {
    val json =
      JSONObject(
        """
        {
          "browserConnected": true,
          "cdpStatus": "extension",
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
