package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.ChaptersAndQueue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChaptersAndQueueBottomSheet(
  data: ChaptersAndQueue,
  isLoading: Boolean,
  onJumpToChapter: (Int) -> Unit,
  onPlayQueueItem: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedTab by remember { mutableIntStateOf(if (data.chapters.isNotEmpty()) 0 else 1) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      PrimaryTabRow(selectedTabIndex = selectedTab) {
        Tab(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          text = { Text("Chapters (${data.chapters.size})") },
          icon = { Icon(Icons.Rounded.Bookmark, contentDescription = null) },
        )
        Tab(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          text = { Text("Up Next (${data.queue.size})") },
          icon = { Icon(Icons.Rounded.QueueMusic, contentDescription = null) },
        )
      }

      if (isLoading) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(24.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
          Spacer(modifier = Modifier.width(12.dp))
          Text("Reading YouTube chapters and queue…", style = MaterialTheme.typography.bodyMedium)
        }
      } else if (selectedTab == 0) {
        if (data.chapters.isEmpty()) {
          Text(
            text = "No chapter markers detected for this video. Expand Chapters in YouTube or try Up Next.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
          )
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(data.chapters, key = { "${it.timeSeconds}_${it.title}" }) { chapter ->
              Surface(
                onClick = { onJumpToChapter(chapter.timeSeconds) },
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = chapter.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                  )
                  Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                  ) {
                    Text(
                      text = chapter.timeText,
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                  }
                }
              }
            }
          }
        }
      } else {
        if (data.queue.isEmpty()) {
          Text(
            text = "No queued or Up Next videos found on this YouTube tab.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
          )
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(data.queue, key = { it.videoId }) { item ->
              Surface(
                onClick = { onPlayQueueItem(item.videoId) },
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  AsyncImage(
                    model = item.thumbnailUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier =
                      Modifier.size(width = 88.dp, height = 50.dp).clip(MaterialTheme.shapes.small),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = item.title,
                      style = MaterialTheme.typography.titleMedium,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                    val meta =
                      listOfNotNull(item.channelName, item.durationText).joinToString(" • ")
                    if (meta.isNotEmpty()) {
                      Text(
                        text = meta,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                  Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play on desktop",
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun SleepTimerDialog(
  remainingSeconds: Int?,
  onStartTimer: (Int) -> Unit,
  onCancelTimer: () -> Unit,
  onDismiss: () -> Unit,
) {
  val presets = listOf(10, 15, 30, 45, 60)
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = { Icon(Icons.Rounded.Bedtime, contentDescription = null) },
    title = { Text("Desktop Sleep Timer", style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text =
            if (remainingSeconds != null) {
              "Desktop playback will automatically pause in ${formatCountdown(remainingSeconds)}."
            } else {
              "Choose when to automatically pause your desktop YouTube video."
            },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        presets.forEach { minutes ->
          OutlinedButton(
            onClick = { onStartTimer(minutes) },
            modifier = Modifier.fillMaxWidth().testTag("btn_sleep_${minutes}m"),
          ) {
            Text("$minutes minutes")
          }
        }
        if (remainingSeconds != null) {
          Button(
            onClick = onCancelTimer,
            modifier = Modifier.fillMaxWidth().testTag("btn_sleep_cancel"),
          ) {
            Text("Cancel Active Timer")
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    },
  )
}

fun formatCountdown(totalSeconds: Int): String {
  val mins = (totalSeconds.coerceAtLeast(0)) / 60
  val secs = (totalSeconds.coerceAtLeast(0)) % 60
  return "%d:%02d".format(mins, secs)
}
