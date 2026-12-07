package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.viewmodel.RemoteUiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TutorialScreen(
  uiState: RemoteUiState,
  onBack: () -> Unit,
) {
  val context = LocalContext.current
  val uriHandler = LocalUriHandler.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  val hostInfo = uiState.extensionHostInfo
  val detectedIp = hostInfo.ipAddresses.firstOrNull()

  fun copyText(label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
    scope.launch { snackbarHostState.showSnackbar("Copied $label: $value") }
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(R.string.tutorial_title),
            style = MaterialTheme.typography.titleLarge,
          )
        },
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_tutorial_back"),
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
        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Surface(
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.Wifi,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "This Phone's Live Address",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
            Text(
              text =
                if (detectedIp != null) "IP: $detectedIp   •   Port: ${hostInfo.port}"
                else "Connect this phone to Wi-Fi to detect its IP (Port ${hostInfo.port}).",
              style =
                MaterialTheme.typography.titleMedium.copy(
                  fontFamily = FontFamily.Monospace,
                  fontWeight = FontWeight.SemiBold,
                ),
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
              text = "Enter your Android IP, Port ${hostInfo.port}, and 6-digit PIN into the Chrome/Edge extension popup.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
            )
          }
        }

        TutorialSectionCard(
          icon = Icons.Rounded.PhoneAndroid,
          title = "1. Find Your Android IP & Port",
        ) {
          Text(
            text = "Method A — Inside This App (Fastest)",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text =
              "Open YouTube Remote and tap Connect. Your Phone Wi-Fi IP, Port (${hostInfo.port}), and 6-digit Pairing PIN appear automatically with 1-tap Copy buttons.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

          Text(
            text = "Method B — Android System Settings",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text =
              "1. Open Android Settings -> Network & internet (or Connections) -> Wi-Fi.\n" +
                "2. Tap your connected Wi-Fi network (or its gear icon).\n" +
                "3. Scroll to IP address (IPv4, e.g. 192.168.1.25).\n" +
                "4. Use Port ${hostInfo.port}, which is the built-in WebSocket listener port.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        TutorialSectionCard(
          icon = Icons.Rounded.Computer,
          title = "2. Find Your Desktop IP & Check Port",
        ) {
          Text(
            text =
              "Checking your computer's IP confirms both devices share the same Wi-Fi subnet (for example, both start with 192.168.1.x) and helps verify port ${hostInfo.port} connections.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Text(
            text = "Windows 10 / 11",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text =
              "Settings -> Network & internet -> Wi-Fi -> Hardware properties -> IPv4 address. Or run in CMD / PowerShell:",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          CopyableCommandRow(
            command = "ipconfig",
            onCopy = { copyText("Windows command", "ipconfig") },
          )
          CopyableCommandRow(
            command = "netstat -ano | findstr 8765",
            onCopy = { copyText("Port check command", "netstat -ano | findstr 8765") },
          )

          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

          Text(
            text = "macOS",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text =
              "System Settings -> Wi-Fi -> Details -> TCP/IP -> IP address. Or run in Terminal:",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          CopyableCommandRow(
            command = "ipconfig getifaddr en0",
            onCopy = { copyText("macOS command", "ipconfig getifaddr en0") },
          )
          CopyableCommandRow(
            command = "lsof -i :8765",
            onCopy = { copyText("macOS port check", "lsof -i :8765") },
          )

          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

          Text(
            text = "Linux",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
          )
          CopyableCommandRow(
            command = "hostname -I",
            onCopy = { copyText("Linux IP command", "hostname -I") },
          )
          CopyableCommandRow(
            command = "ss -tnp | grep 8765",
            onCopy = { copyText("Linux port check", "ss -tnp | grep 8765") },
          )
        }

        TutorialSectionCard(
          icon = Icons.Rounded.Extension,
          title = "3. Pair Chrome or Edge Extension",
        ) {
          Text(
            text =
              "1. Open chrome://extensions or edge://extensions on your computer and enable Developer mode.\n" +
                "2. Click Load unpacked and select the browser-extension folder.\n" +
                "3. Open a YouTube tab, click the YouTube Remote extension icon, and enter your Phone Wi-Fi IP, Port ${hostInfo.port}, and 6-digit PIN.\n" +
                "4. You can also click IP & Setup Tutorial inside the extension popup to open its built-in HTML guide.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Surface(
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.Code,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Developer",
                style = MaterialTheme.typography.titleMedium,
              )
            }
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
                modifier = Modifier.weight(1f).testTag("btn_tutorial_website"),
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
                modifier = Modifier.weight(1f).testTag("btn_tutorial_github"),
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
private fun TutorialSectionCard(
  icon: ImageVector,
  title: String,
  content: @Composable () -> Unit,
) {
  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceVariant,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium)
      }
      content()
    }
  }
}

@Composable
private fun CopyableCommandRow(
  command: String,
  onCopy: () -> Unit,
) {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = command,
        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        modifier = Modifier.weight(1f),
      )
      IconButton(
        onClick = onCopy,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(
          imageVector = Icons.Rounded.ContentCopy,
          contentDescription = "Copy $command",
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}
