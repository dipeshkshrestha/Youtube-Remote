package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ConnectionState
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import com.example.ui.theme.StatusSky

@Composable
fun RemoteHeader(
  connectionState: ConnectionState,
  searchEnabled: Boolean,
  onSearchClick: () -> Unit,
  onConnectionBadgeClick: () -> Unit,
  onSettingsClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val (statusLabel, statusColor) =
    when (connectionState) {
      is ConnectionState.Connected -> connectionState.serverName to StatusEmerald
      is ConnectionState.Connecting -> "Connecting…" to StatusSky
      is ConnectionState.Searching -> "Searching…" to StatusSky
      is ConnectionState.Reconnecting -> "Retry #${connectionState.attempt}" to StatusAmber
      is ConnectionState.AuthenticationFailed -> "Auth failed" to StatusRose
      is ConnectionState.Disconnected -> "Connect" to MaterialTheme.colorScheme.onSurfaceVariant
    }

  val animatedDotColor by animateColorAsState(targetValue = statusColor, label = "status_dot")

  Row(
    modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.weight(1f),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(36.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector =
              if (connectionState is ConnectionState.Connected) {
                Icons.Rounded.CastConnected
              } else {
                Icons.Rounded.Cast
              },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(19.dp),
          )
        }
      }
      Spacer(modifier = Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier
              .testTag("connection_status_pill")
              .clip(RoundedCornerShape(6.dp))
              .clickable(onClick = onConnectionBadgeClick)
              .padding(vertical = 2.dp, horizontal = 2.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(animatedDotColor)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("header_computer_name"),
          )
        }
      }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(
        onClick = onSearchClick,
        enabled = searchEnabled,
        modifier = Modifier.testTag("btn_open_search").minimumInteractiveComponentSize(),
      ) {
        Icon(
          imageVector = Icons.Rounded.Search,
          contentDescription = stringResource(R.string.cd_search_youtube),
          tint =
            if (searchEnabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
        )
      }

      IconButton(
        onClick = onSettingsClick,
        modifier = Modifier.testTag("settings_button").minimumInteractiveComponentSize(),
      ) {
        Icon(
          imageVector = Icons.Outlined.Settings,
          contentDescription = stringResource(R.string.cd_settings),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
