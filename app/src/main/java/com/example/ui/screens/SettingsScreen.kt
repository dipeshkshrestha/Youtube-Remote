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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.StatusEmerald
import com.example.viewmodel.RemoteUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  uiState: RemoteUiState,
  onBack: () -> Unit,
  onOpenTutorial: () -> Unit,
  onUpdateSeekStep: (Int) -> Unit,
  onUpdateHaptics: (Boolean) -> Unit,
  onUpdateDarkThemeOnly: (Boolean) -> Unit,
  onUpdateHardwareVolumeControl: (Boolean) -> Unit,
  onUpdateMediaNotificationEnabled: (Boolean) -> Unit,
  onUpdateKeepScreenOn: (Boolean) -> Unit,
  onTestPing: () -> Unit,
  onRevokeExtensionPairing: () -> Unit,
  onClearSnackbar: () -> Unit,
) {
  val uriHandler = LocalUriHandler.current
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(uiState.snackbarMessage) {
    val msg = uiState.snackbarMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      onClearSnackbar()
    }
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
            Text(text = "Paired Browser Extension", style = MaterialTheme.typography.titleMedium)
            val connectedExt = uiState.extensionHostInfo.connectedExtensionName
            Text(
              text =
                if (connectedExt != null) {
                  "Currently connected: $connectedExt on port ${uiState.extensionHostInfo.port}"
                } else {
                  "Extension listener ${if (uiState.extensionHostInfo.isListening) "active" else "paused"} on port ${uiState.extensionHostInfo.port}."
                },
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (connectedExt != null && !uiState.lastPingSummary.isNullOrBlank()) {
              Text(
                text = uiState.lastPingSummary,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color =
                  if (uiState.lastPingSummary.startsWith("Ping failed")) {
                    MaterialTheme.colorScheme.error
                  } else {
                    StatusEmerald
                  },
                modifier = Modifier.testTag("text_settings_ping_summary"),
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              FilledTonalButton(
                onClick = onTestPing,
                enabled = connectedExt != null && !uiState.isTestingPing,
                modifier =
                  Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("btn_settings_test_ping"),
              ) {
                if (uiState.isTestingPing) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                  )
                } else {
                  Icon(
                    imageVector = Icons.Rounded.NetworkCheck,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (uiState.isTestingPing) "Pinging..." else "Test Ping")
              }
              OutlinedButton(
                onClick = onRevokeExtensionPairing,
                modifier =
                  Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("btn_revoke_pairing"),
              ) {
                Text("Reset Pairing")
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
              title = "Hardware Volume Keys Control Browser",
              subtitle = "Use phone volume up/down buttons to adjust browser YouTube volume",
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
            Text(text = "Browser Extension Connection", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = "Your phone hosts a private local Wi-Fi WebSocket server on port ${uiState.extensionHostInfo.port}. Install the YouTube Remote extension in Chrome or Microsoft Edge and pair once using your Phone IP and 6-digit PIN—no desktop server needed.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
              onClick = onOpenTutorial,
              modifier = Modifier.fillMaxWidth().testTag("btn_settings_open_tutorial"),
            ) {
              Icon(
                imageVector = Icons.Rounded.HelpOutline,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Open IP & Setup Tutorial")
            }
          }
        }

        Surface(
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = "About Developer", style = MaterialTheme.typography.titleMedium)
            Text(
              text = stringResource(R.string.developer_name),
              style = MaterialTheme.typography.titleLarge,
            )
            Text(
              text = "${stringResource(R.string.developer_website_display)}  •  ${stringResource(R.string.developer_github_display)}",
              style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val websiteUrl = stringResource(R.string.developer_website_url)
            val githubUrl = stringResource(R.string.developer_github_url)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = { uriHandler.openUri(websiteUrl) },
                modifier = Modifier.weight(1f).testTag("btn_settings_website"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Language,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Website")
              }
              Button(
                onClick = { uriHandler.openUri(githubUrl) },
                modifier = Modifier.weight(1f).testTag("btn_settings_github"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("GitHub")
              }
            }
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
