package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ConnectionState
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.viewmodel.RemoteUiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ConnectScreen(
  uiState: RemoteUiState,
  onBack: () -> Unit,
  onOpenTutorial: () -> Unit,
  onStartExtensionHost: () -> Unit,
  onStopExtensionHost: () -> Unit,
  onRotateExtensionPin: () -> Unit,
  onRefreshLocalIps: () -> Unit,
  onTestPing: () -> Unit,
  onDisconnect: () -> Unit,
  onClearSnackbar: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  val hostInfo = uiState.extensionHostInfo

  LaunchedEffect(Unit) {
    onRefreshLocalIps()
    if (!hostInfo.isListening) {
      onStartExtensionHost()
    }
  }

  LaunchedEffect(uiState.snackbarMessage) {
    val msg = uiState.snackbarMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      onClearSnackbar()
    }
  }

  var wasNotConnected by remember {
    mutableStateOf(uiState.connectionState !is ConnectionState.Connected)
  }

  LaunchedEffect(uiState.connectionState) {
    if (uiState.connectionState !is ConnectionState.Connected) {
      wasNotConnected = true
    } else if (wasNotConnected) {
      wasNotConnected = false
      onBack()
    }
  }

  val primaryIp = hostInfo.ipAddresses.firstOrNull()
  val statusColor by
    animateColorAsState(
      targetValue =
        when {
          hostInfo.connectedExtensionName != null -> StatusEmerald
          hostInfo.isListening -> StatusAmber
          else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
      label = "extension_host_status_dot",
    )

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(R.string.connect_browser_extension),
            style = MaterialTheme.typography.titleLarge,
          )
        },
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_connect_back"),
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
          .padding(horizontal = 16.dp, vertical = 14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Surface(
          shape = MaterialTheme.shapes.large,
          color =
            if (hostInfo.connectedExtensionName != null) {
              MaterialTheme.colorScheme.primaryContainer
            } else {
              MaterialTheme.colorScheme.surfaceVariant
            },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
              ) {
                if (hostInfo.connectedExtensionName != null) {
                  Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = StatusEmerald,
                  )
                } else {
                  Box(
                    modifier =
                      Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                  )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                  Text(
                    text =
                      when {
                        hostInfo.connectedExtensionName != null ->
                          "Connected: ${hostInfo.connectedExtensionName}"
                        hostInfo.isListening -> "Waiting for Chrome / Edge Extension"
                        else -> "Extension Listener Paused"
                      },
                    style = MaterialTheme.typography.titleMedium,
                  )
                  Text(
                    text =
                      if (hostInfo.isListening) {
                        "Phone WebSocket host active on port ${hostInfo.port} (Wi-Fi LAN)"
                      } else {
                        "Start the listener so your browser extension can connect"
                      },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  if (hostInfo.connectedExtensionName != null && !uiState.lastPingSummary.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = uiState.lastPingSummary,
                      style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                      color =
                        if (uiState.lastPingSummary.startsWith("Ping failed")) {
                          MaterialTheme.colorScheme.error
                        } else {
                          StatusEmerald
                        },
                      modifier = Modifier.testTag("text_connect_ping_summary"),
                    )
                  }
                }
              }

              if (hostInfo.connectedExtensionName == null) {
                if (hostInfo.isListening) {
                  TextButton(
                    onClick = onStopExtensionHost,
                    modifier = Modifier.testTag("btn_stop_extension_host"),
                  ) {
                    Text("Stop")
                  }
                } else {
                  Button(
                    onClick = onStartExtensionHost,
                    modifier = Modifier.testTag("btn_start_extension_host"),
                  ) {
                    Text("Start")
                  }
                }
              }
            }

            if (hostInfo.connectedExtensionName != null) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                FilledTonalButton(
                  onClick = onTestPing,
                  enabled = !uiState.isTestingPing,
                  modifier =
                    Modifier
                      .weight(1f)
                      .minimumInteractiveComponentSize()
                      .testTag("btn_connect_test_ping"),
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
                  onClick = onDisconnect,
                  modifier =
                    Modifier
                      .weight(1f)
                      .minimumInteractiveComponentSize()
                      .testTag("btn_disconnect_extension"),
                ) {
                  Text("Disconnect")
                }
              }
            }
          }
        }

        Surface(
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Extension,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "Extension Pairing Details",
                  style = MaterialTheme.typography.titleMedium,
                )
              }
              IconButton(
                onClick = onRefreshLocalIps,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_refresh_ips"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Refresh,
                  contentDescription = "Refresh phone Wi-Fi IP address",
                )
              }
            }

            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Phone Wi-Fi IP & Port",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text =
                      if (primaryIp != null) "$primaryIp : ${hostInfo.port}"
                      else "No Wi-Fi IP found — connect to Wi-Fi",
                    style =
                      MaterialTheme.typography.titleLarge.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                      ),
                    modifier = Modifier.testTag("text_phone_ip"),
                  )
                }
                if (primaryIp != null) {
                  IconButton(
                    onClick = {
                      copyPlainText(context, "Phone IP", primaryIp)
                      scope.launch {
                        snackbarHostState.showSnackbar("Copied Phone IP: $primaryIp")
                      }
                    },
                    modifier =
                      Modifier.minimumInteractiveComponentSize().testTag("btn_copy_phone_ip"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.ContentCopy,
                      contentDescription = "Copy Phone IP",
                    )
                  }
                }
              }
            }

            if (hostInfo.ipAddresses.size > 1) {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                hostInfo.ipAddresses.forEach { ip ->
                  AssistChip(
                    onClick = {
                      copyPlainText(context, "Phone IP", ip)
                      scope.launch { snackbarHostState.showSnackbar("Copied Phone IP: $ip") }
                    },
                    label = { Text(ip, fontFamily = FontFamily.Monospace) },
                  )
                }
              }
            }

            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "6-Digit Pairing PIN",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = hostInfo.pairingPin.ifBlank { "------" },
                    style =
                      MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                      ),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("text_extension_pin"),
                  )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  if (hostInfo.pairingPin.isNotBlank()) {
                    IconButton(
                      onClick = {
                        copyPlainText(context, "Pairing PIN", hostInfo.pairingPin)
                        scope.launch {
                          snackbarHostState.showSnackbar("Copied Pairing PIN: ${hostInfo.pairingPin}")
                        }
                      },
                      modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_copy_pin"),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy 6-digit pairing PIN",
                      )
                    }
                  }
                  OutlinedButton(
                    onClick = onRotateExtensionPin,
                    modifier = Modifier.testTag("btn_rotate_pin"),
                  ) {
                    Text("New PIN")
                  }
                }
              }
            }
          }
        }

        Surface(
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "Chrome & Microsoft Edge Setup",
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = "1. Open chrome://extensions or edge://extensions on your computer and turn on Developer mode.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "2. Click Load unpacked and select the project's browser-extension folder.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "3. Open the YouTube Remote extension popup, enter your Phone IP, Port (${hostInfo.port}), and the 6-digit PIN.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "4. After pairing once, your extension saves a secure token and reconnects automatically whenever Chrome or Edge is open.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
              onClick = onOpenTutorial,
              modifier = Modifier.fillMaxWidth().testTag("btn_connect_open_tutorial"),
            ) {
              Icon(
                imageVector = Icons.Rounded.HelpOutline,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("IP & Port Setup Tutorial")
            }
          }
        }
      }
    }
  }
}

private fun copyPlainText(context: Context, label: String, value: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
  clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
}
