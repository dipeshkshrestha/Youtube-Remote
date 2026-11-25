package com.example.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun PlaybackControlDeck(
  isPlaying: Boolean,
  enabled: Boolean,
  hapticsEnabled: Boolean,
  onPrevious: () -> Unit,
  onRewind: () -> Unit,
  onPlayPause: () -> Unit,
  onForward: () -> Unit,
  onNext: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val view = LocalView.current
  val triggerHaptic = {
    if (hapticsEnabled) {
      view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
  }

  val playScale by animateFloatAsState(
    targetValue = if (isPlaying) 1.0f else 0.96f,
    animationSpec = spring(),
    label = "play_scale",
  )

  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceVariant,
    tonalElevation = 2.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FilledTonalIconButton(
        onClick = {
          triggerHaptic()
          onPrevious()
        },
        enabled = enabled,
        modifier = Modifier.size(44.dp).minimumInteractiveComponentSize().testTag("btn_previous"),
      ) {
        Icon(
          imageVector = Icons.Rounded.SkipPrevious,
          contentDescription = stringResource(R.string.cd_previous_video),
          modifier = Modifier.size(22.dp),
        )
      }

      FilledTonalIconButton(
        onClick = {
          triggerHaptic()
          onRewind()
        },
        enabled = enabled,
        modifier = Modifier.size(48.dp).minimumInteractiveComponentSize().testTag("btn_rewind"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Replay10,
          contentDescription = stringResource(R.string.cd_rewind_10),
          modifier = Modifier.size(24.dp),
        )
      }

      FilledIconButton(
        onClick = {
          triggerHaptic()
          onPlayPause()
        },
        enabled = enabled,
        shape = CircleShape,
        colors =
          IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
        modifier =
          Modifier
            .size(62.dp)
            .scale(playScale)
            .minimumInteractiveComponentSize()
            .testTag("btn_play_pause"),
      ) {
        Icon(
          imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
          contentDescription = stringResource(R.string.cd_play_pause),
          modifier = Modifier.size(32.dp),
        )
      }

      FilledTonalIconButton(
        onClick = {
          triggerHaptic()
          onForward()
        },
        enabled = enabled,
        modifier = Modifier.size(48.dp).minimumInteractiveComponentSize().testTag("btn_forward"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Forward10,
          contentDescription = stringResource(R.string.cd_forward_10),
          modifier = Modifier.size(24.dp),
        )
      }

      FilledTonalIconButton(
        onClick = {
          triggerHaptic()
          onNext()
        },
        enabled = enabled,
        modifier = Modifier.size(44.dp).minimumInteractiveComponentSize().testTag("btn_next"),
      ) {
        Icon(
          imageVector = Icons.Rounded.SkipNext,
          contentDescription = stringResource(R.string.cd_next_video),
          modifier = Modifier.size(22.dp),
        )
      }
    }
  }
}
