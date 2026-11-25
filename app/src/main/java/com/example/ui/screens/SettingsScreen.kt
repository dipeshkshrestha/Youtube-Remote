package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.viewmodel.RemoteUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  uiState: RemoteUiState,
  onBack: () -> Unit,
  onUpdateSeekStep: (Int) -> Unit,
  onUpdateAutoReconnect: (Boolean) -> Unit,
  onUpdateHaptics: (Boolean) -> Unit,
  onUpdateDarkThemeOnly: (Boolean) -> Unit,
  onUpdateHardwareVolumeControl: (Boolean) -> Unit,
  onUpdateMediaNotificationEnabled: (Boolean) -> Unit,
  onUpdateKeepScreenOn: (Boolean) -> Unit,
  onForgetComputer: () -> Unit,
) {
  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(R.string.settings),
            style = MaterialTheme.typography.titleLarge,
          )
        },
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_settings_back"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.cd_back),
            )
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
          ),
      )
    },
  ) { innerPadding ->
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Surface(
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text = "Paired Computer", style = MaterialTheme.typography.titleMedium)
            val saved = uiState.pairedComputer
            if (saved == null) {
              Text(
                text = "No computer paired yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              Text(
                text = "${saved.serverName} (${saved.host}:${saved.port})",
                style = MaterialTheme.typography.bodyLarge,
              )
              OutlinedButton(
                onClick = onForgetComputer,
                modifier = Modifier.testTag("btn_forget_computer"),
              ) {
                Text("Forget Paired Computer")
              }
            }
          }
        }

        Surface(
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text = "Remote Behavior", style = MaterialTheme.typography.titleMedium)

            Text(
              text = "Seek Step Duration",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf(5, 10, 15, 30).forEach { seconds ->
                FilterChip(
                  selected = uiState.settings.seekStepSeconds == seconds,
                  onClick = { onUpdateSeekStep(seconds) },
                  label = { Text("${seconds}s") },
                )
              }
            }

            SettingToggleRow(
              title = "Hardware Volume Keys Control Desktop",
              subtitle = "Use phone volume up/down buttons to adjust desktop YouTube volume",
              checked = uiState.settings.hardwareVolumeControl,
              onCheckedChange = onUpdateHardwareVolumeControl,
              testTag = "switch_hardware_volume",
            )

            SettingToggleRow(
              title = "Lock-Screen Media Notification",
              subtitle = "Show persistent play/pause and skip controls in Android notification shade",
              checked = uiState.settings.mediaNotificationEnabled,
              onCheckedChange = onUpdateMediaNotificationEnabled,
              testTag = "switch_media_notification",
            )

            SettingToggleRow(
              title = "Keep Screen On",
              subtitle = "Prevent display sleep while viewing the remote",
              checked = uiState.settings.keepScreenOn,
              onCheckedChange = onUpdateKeepScreenOn,
              testTag = "switch_keep_screen_on",
            )

            SettingToggleRow(
              title = "Auto-Reconnect on Wi-Fi Drop",
              subtitle = "Automatically recover temporary WebSocket disconnects",
              checked = uiState.settings.autoReconnect,
              onCheckedChange = onUpdateAutoReconnect,
              testTag = "switch_auto_reconnect",
            )

            SettingToggleRow(
              title = "Haptic Button Feedback",
              subtitle = "Tactile vibration when pressing remote buttons",
              checked = uiState.settings.hapticsEnabled,
              onCheckedChange = onUpdateHaptics,
              testTag = "switch_haptics",
            )

            SettingToggleRow(
              title = "Always Dark TV Remote Theme",
              subtitle = "Keep dark obsidian surfaces regardless of system theme",
              checked = uiState.settings.darkThemeOnly,
              onCheckedChange = onUpdateDarkThemeOnly,
              testTag = "switch_dark_theme",
            )
          }
        }

        Surface(
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(text = "Desktop Browser Requirement", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = "Your phone controls YouTube via the Node.js desktop server attached to a debugging-enabled Chrome or Microsoft Edge window (port 9222). Use the desktop dashboard (http://127.0.0.1:8765) or Share from Android YouTube directly to your desktop.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SettingToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(text = title, style = MaterialTheme.typography.bodyLarge)
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}
