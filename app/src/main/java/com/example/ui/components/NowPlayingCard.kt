package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.PlayerStatus
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald

@Composable
fun NowPlayingCard(
  playerStatus: PlayerStatus,
  enabled: Boolean,
  onSeekTo: (Double) -> Unit,
  onOpenTabPicker: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val duration = playerStatus.duration.coerceAtLeast(0.0)
  val current =
    playerStatus.currentTime.coerceIn(0.0, if (duration > 0) duration else Double.MAX_VALUE)

  var isDragging by remember { mutableStateOf(false) }
  var sliderPosition by remember { mutableFloatStateOf(current.toFloat()) }

  LaunchedEffect(current, isDragging) {
    if (!isDragging) {
      sliderPosition = current.toFloat()
    }
  }

  Card(
    shape = MaterialTheme.shapes.large,
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
      ),
    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .aspectRatio(21f / 9f)
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)),
      ) {
        if (!playerStatus.thumbnailUrl.isNullOrBlank()) {
          AsyncImage(
            model = playerStatus.thumbnailUrl,
            contentDescription = stringResource(R.string.cd_thumbnail),
            placeholder = painterResource(id = R.drawable.img_remote_hero),
            error = painterResource(id = R.drawable.img_remote_hero),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Image(
            painter = painterResource(id = R.drawable.img_remote_hero),
            contentDescription = stringResource(R.string.cd_thumbnail),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        }

        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  colors =
                    listOf(
                      Color.Black.copy(alpha = 0.18f),
                      Color.Black.copy(alpha = 0.05f),
                      MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.96f),
                    )
                )
              )
        )

        Row(
          modifier = Modifier.fillMaxWidth().padding(10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val badgeLabel =
            when {
              playerStatus.adPlaying -> "Ad Playing"
              playerStatus.buffering -> "Buffering"
              playerStatus.playing -> "Playing"
              playerStatus.hasVideo -> "Paused"
              else -> "Idle"
            }
          val badgeTint =
            when {
              playerStatus.adPlaying -> StatusAmber
              playerStatus.playing -> StatusEmerald
              else -> MaterialTheme.colorScheme.onSurfaceVariant
            }

          Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.Black.copy(alpha = 0.65f),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.PlayCircle,
                contentDescription = null,
                tint = badgeTint,
                modifier = Modifier.size(14.dp),
              )
              Spacer(modifier = Modifier.width(5.dp))
              Text(
                text = badgeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
              )
            }
          }

          if (!playerStatus.tabTitle.isNullOrBlank()) {
            Surface(
              onClick = onOpenTabPicker,
              enabled = enabled,
              shape = RoundedCornerShape(999.dp),
              color = Color.Black.copy(alpha = 0.65f),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Tab,
                  contentDescription = stringResource(R.string.cd_switch_tab),
                  tint = Color.White,
                  modifier = Modifier.size(13.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                  text = "${playerStatus.playbackSpeed}x",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White,
                )
              }
            }
          }
        }
      }

      Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(
          text =
            playerStatus.title.takeIf { it.isNotBlank() }
              ?: stringResource(R.string.no_video_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("now_playing_title"),
        )
        Text(
          text =
            playerStatus.channelName?.takeIf { it.isNotBlank() }
              ?: stringResource(R.string.no_video_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("now_playing_channel"),
        )

        val maxRange = if (duration > 0.0) duration.toFloat() else 1f
        val displayPosition = if (isDragging) sliderPosition else current.toFloat()

        Slider(
          value = displayPosition.coerceIn(0f, maxRange),
          onValueChange = { next ->
            isDragging = true
            sliderPosition = next
          },
          onValueChangeFinished = {
            val target = sliderPosition.toDouble()
            isDragging = false
            onSeekTo(target)
          },
          valueRange = 0f..maxRange,
          enabled = enabled && playerStatus.hasVideo && duration > 0.0,
          colors =
            SliderDefaults.colors(
              thumbColor = MaterialTheme.colorScheme.primary,
              activeTrackColor = MaterialTheme.colorScheme.primary,
              inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
          modifier = Modifier.fillMaxWidth().height(32.dp).testTag("playback_progress_slider"),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = formatTimestamp(displayPosition.toDouble()),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = formatTimestamp(duration),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

fun formatTimestamp(totalSeconds: Double): String {
  val clamped = totalSeconds.toLong().coerceAtLeast(0L)
  val hours = clamped / 3600
  val minutes = (clamped % 3600) / 60
  val seconds = clamped % 60
  return if (hours > 0) {
    String.format("%d:%02d:%02d", hours, minutes, seconds)
  } else {
    String.format("%d:%02d", minutes, seconds)
  }
}
