package com.example.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun VolumeControlPanel(
  volume: Int,
  muted: Boolean,
  enabled: Boolean,
  onVolumeDown: () -> Unit,
  onVolumeUp: () -> Unit,
  onToggleMute: () -> Unit,
  onSetVolume: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  var isDragging by remember { mutableStateOf(false) }
  var sliderVal by remember { mutableFloatStateOf(if (muted) 0f else volume.toFloat()) }

  LaunchedEffect(volume, muted, isDragging) {
    if (!isDragging) {
      sliderVal = if (muted) 0f else volume.toFloat()
    }
  }

  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceVariant,
    tonalElevation = 1.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FilledTonalIconButton(
        onClick = onToggleMute,
        enabled = enabled,
        colors =
          if (muted) {
            IconButtonDefaults.filledTonalIconButtonColors(
              containerColor = MaterialTheme.colorScheme.primaryContainer,
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          } else {
            IconButtonDefaults.filledTonalIconButtonColors()
          },
        modifier = Modifier.size(40.dp).minimumInteractiveComponentSize().testTag("btn_mute"),
      ) {
        Icon(
          imageVector =
            if (muted) Icons.AutoMirrored.Rounded.VolumeOff
            else Icons.AutoMirrored.Rounded.VolumeUp,
          contentDescription = stringResource(R.string.cd_mute_toggle),
          modifier = Modifier.size(20.dp),
        )
      }

      Spacer(modifier = Modifier.width(4.dp))

      FilledTonalIconButton(
        onClick = onVolumeDown,
        enabled = enabled,
        modifier = Modifier.size(40.dp).minimumInteractiveComponentSize().testTag("btn_volume_down"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.VolumeDown,
          contentDescription = stringResource(R.string.cd_volume_down),
          modifier = Modifier.size(20.dp),
        )
      }

      Slider(
        value = sliderVal.coerceIn(0f, 100f),
        onValueChange = { next ->
          isDragging = true
          sliderVal = next
        },
        onValueChangeFinished = {
          val target = sliderVal.toInt().coerceIn(0, 100)
          isDragging = false
          onSetVolume(target)
        },
        valueRange = 0f..100f,
        enabled = enabled,
        colors =
          SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary,
            activeTrackColor = MaterialTheme.colorScheme.primary,
            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          ),
        modifier = Modifier.weight(1f).padding(horizontal = 6.dp).testTag("volume_slider"),
      )

      FilledTonalIconButton(
        onClick = onVolumeUp,
        enabled = enabled,
        modifier = Modifier.size(40.dp).minimumInteractiveComponentSize().testTag("btn_volume_up"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
          contentDescription = stringResource(R.string.cd_volume_up),
          modifier = Modifier.size(20.dp),
        )
      }

      Text(
        text = if (muted) "Mute" else "${sliderVal.toInt()}%",
        style = MaterialTheme.typography.labelSmall,
        color =
          if (muted) MaterialTheme.colorScheme.error
          else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.End,
        modifier = Modifier.width(36.dp).testTag("volume_percentage_label"),
      )
    }
  }
}
