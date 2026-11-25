package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ClosedCaptionOff
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.WidthWide
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.PlayerStatus
import com.example.model.YouTubeTab

@Composable
fun QuickActionsGrid(
  playerStatus: PlayerStatus,
  tabCount: Int,
  sleepTimerRemainingSeconds: Int?,
  enabled: Boolean,
  onFullscreen: () -> Unit,
  onSpeedClick: () -> Unit,
  onSubtitles: () -> Unit,
  onTheaterMode: () -> Unit,
  onTabPickerClick: () -> Unit,
  onRefreshStatus: () -> Unit,
  onChaptersQueueClick: () -> Unit,
  onSleepTimerClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    // Group 1: Display & Player Controls
    Surface(
      shape = MaterialTheme.shapes.large,
      color = MaterialTheme.colorScheme.surfaceVariant,
      tonalElevation = 1.dp,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        CompactPillAction(
          icon =
            if (playerStatus.isFullscreen) Icons.Rounded.FullscreenExit
            else Icons.Rounded.Fullscreen,
          label = "Full",
          active = playerStatus.isFullscreen,
          enabled = enabled,
          onClick = onFullscreen,
          testTag = "btn_fullscreen",
          modifier = Modifier.weight(1f),
        )
        CompactPillAction(
          icon = Icons.Rounded.WidthWide,
          label = "Theater",
          active = playerStatus.isTheaterMode,
          enabled = enabled,
          onClick = onTheaterMode,
          testTag = "btn_theater",
          modifier = Modifier.weight(1f),
        )
        CompactPillAction(
          icon =
            if (playerStatus.subtitlesEnabled) Icons.Rounded.ClosedCaption
            else Icons.Rounded.ClosedCaptionOff,
          label = "CC",
          active = playerStatus.subtitlesEnabled,
          enabled = enabled,
          onClick = onSubtitles,
          testTag = "btn_subtitles",
          modifier = Modifier.weight(1f),
        )
        CompactPillAction(
          icon = Icons.Rounded.Speed,
          label = "${playerStatus.playbackSpeed}x",
          active = playerStatus.playbackSpeed != 1.0,
          enabled = enabled,
          onClick = onSpeedClick,
          testTag = "btn_speed",
          modifier = Modifier.weight(1f),
        )
      }
    }

    // Group 2: Navigation & Utilities
    Surface(
      shape = MaterialTheme.shapes.large,
      color = MaterialTheme.colorScheme.surfaceVariant,
      tonalElevation = 1.dp,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        CompactPillAction(
          icon = Icons.Rounded.Tab,
          label = if (tabCount > 0) "Tabs($tabCount)" else "Tabs",
          active = tabCount > 1,
          enabled = enabled,
          onClick = onTabPickerClick,
          testTag = "btn_tabs",
          modifier = Modifier.weight(1f),
        )
        CompactPillAction(
          icon = Icons.Rounded.QueueMusic,
          label = "Queue",
          active = false,
          enabled = enabled,
          onClick = onChaptersQueueClick,
          testTag = "btn_chapters_queue",
          modifier = Modifier.weight(1f),
        )
        CompactPillAction(
          icon = Icons.Rounded.Bedtime,
          label =
            if (sleepTimerRemainingSeconds != null) {
              formatCountdown(sleepTimerRemainingSeconds)
            } else {
              "Sleep"
            },
          active = sleepTimerRemainingSeconds != null,
          enabled = enabled,
          onClick = onSleepTimerClick,
          testTag = "btn_sleep_timer",
          modifier = Modifier.weight(1f),
        )
        CompactPillAction(
          icon = Icons.Rounded.Refresh,
          label = "Sync",
          active = false,
          enabled = enabled,
          onClick = onRefreshStatus,
          testTag = "btn_refresh_status",
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun CompactPillAction(
  icon: ImageVector,
  label: String,
  active: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  val containerColor =
    if (active) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceContainerHigh
  val contentColor =
    if (active) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurface

  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = MaterialTheme.shapes.medium,
    color = containerColor,
    modifier = modifier.minimumInteractiveComponentSize().testTag(testTag),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 11.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (enabled) contentColor else contentColor.copy(alpha = 0.4f),
        modifier = Modifier.size(17.dp),
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (enabled) contentColor else contentColor.copy(alpha = 0.4f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun PlaybackSpeedDialog(
  currentSpeed: Double,
  onSelectSpeed: (Double) -> Unit,
  onDismiss: () -> Unit,
) {
  val speeds = listOf(0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0)
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Playback Speed", style = MaterialTheme.typography.titleLarge) },
    text = {
      Column {
        speeds.forEach { speed ->
          val selected = kotlin.math.abs(speed - currentSpeed) < 0.01
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .padding(vertical = 2.dp),
          ) {
            RadioButton(selected = selected, onClick = { onSelectSpeed(speed) })
            TextButton(onClick = { onSelectSpeed(speed) }) {
              Text("${speed}x", style = MaterialTheme.typography.bodyLarge)
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    },
  )
}

@Composable
fun YouTubeTabPickerDialog(
  tabs: List<YouTubeTab>,
  guidance: String?,
  onSelectTab: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("YouTube Browser Tabs", style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (tabs.isEmpty()) {
          Text(
            text = guidance ?: "No open YouTube tabs found in the connected browser.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          tabs.forEach { tab ->
            Surface(
              onClick = { onSelectTab(tab.tabId) },
              shape = MaterialTheme.shapes.small,
              color =
                if (tab.active) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Text(
                  text = if (tab.active) "• ${tab.title}" else tab.title,
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = tab.url,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = onDismiss) { Text("Done") }
    },
  )
}
