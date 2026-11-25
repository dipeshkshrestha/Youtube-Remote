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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ConnectionState
import com.example.model.PairedComputer
import com.example.viewmodel.RemoteUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectScreen(
  uiState: RemoteUiState,
  onBack: () -> Unit,
  onScanQrClick: () -> Unit,
  onScanLan: () -> Unit,
  onConnectSaved: (PairedComputer) -> Unit,
  onConnectManual: (host: String, port: String, pinOrToken: String) -> Unit,
  onConnectPayload: (String) -> Unit,
  onDisconnect: () -> Unit,
  onClearSnackbar: () -> Unit,
) {
  val snackbarHostState = remember { SnackbarHostState() }
  val pinFocusRequester = remember { FocusRequester() }

  var hostInput by rememberSaveable {
    mutableStateOf(uiState.pairedComputer?.host ?: "192.168.1.")
  }
  var portInput by rememberSaveable {
    mutableStateOf((uiState.pairedComputer?.port ?: 8765).toString())
  }
  var pinOrTokenInput by rememberSaveable { mutableStateOf("") }
  var qrJsonPayloadInput by rememberSaveable { mutableStateOf("") }

  LaunchedEffect(Unit) {
    if (uiState.discoveredDesktops.isEmpty() && uiState.connectionState !is ConnectionState.Connected) {
      onScanLan()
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

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(R.string.connect_to_computer),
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
          .padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        if (uiState.connectionState is ConnectionState.AuthenticationFailed) {
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = uiState.connectionState.reason,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(14.dp),
            )
          }
        }

        Surface(
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.QrCodeScanner,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = "Pair Instantly with QR Code",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
            Text(
              text = "Scan the QR code displayed in the desktop terminal or companion dashboard (http://127.0.0.1:8765).",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
            )
            Button(
              onClick = onScanQrClick,
              modifier = Modifier.fillMaxWidth().testTag("btn_scan_qr"),
            ) {
              Icon(imageVector = Icons.Rounded.QrCodeScanner, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text(stringResource(R.string.scan_qr_code))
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Rounded.WifiFind,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "Nearby Computers on Wi-Fi",
                  style = MaterialTheme.typography.titleMedium,
                )
              }
              OutlinedButton(
                onClick = onScanLan,
                enabled = !uiState.isScanningLan,
                modifier = Modifier.testTag("btn_scan_lan"),
              ) {
                if (uiState.isScanningLan) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Scanning")
                } else {
                  Text("Scan Wi-Fi")
                }
              }
            }

            if (uiState.discoveredDesktops.isEmpty()) {
              Text(
                text =
                  if (uiState.isScanningLan) "Looking for running YouTube Remote servers on your Wi-Fi…"
                  else "Tap Scan Wi-Fi to auto-fill IP and port for any running desktop server.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              uiState.discoveredDesktops.forEach { desktop ->
                Surface(
                  onClick = {
                    hostInput = desktop.host
                    portInput = desktop.port.toString()
                    pinFocusRequester.requestFocus()
                  },
                  shape = MaterialTheme.shapes.medium,
                  color = MaterialTheme.colorScheme.surfaceContainerHigh,
                  modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(text = desktop.serverName, style = MaterialTheme.typography.titleMedium)
                      Text(
                        text = "${desktop.host}:${desktop.port}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    Text(
                      text = "Use IP",
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
              }
            }
          }
        }

        val saved = uiState.pairedComputer
        if (saved != null) {
          Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(18.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Rounded.Computer,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = saved.serverName,
                    style = MaterialTheme.typography.titleMedium,
                  )
                  Text(
                    text = "${saved.host}:${saved.port}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Spacer(modifier = Modifier.height(14.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                  onClick = { onConnectSaved(saved) },
                  modifier = Modifier.weight(1f).testTag("btn_reconnect_saved"),
                ) {
                  Text("Reconnect")
                }
                if (uiState.connectionState is ConnectionState.Connected) {
                  OutlinedButton(
                    onClick = onDisconnect,
                    modifier = Modifier.weight(1f).testTag("btn_disconnect_saved"),
                  ) {
                    Text("Disconnect")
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "Manual Wi-Fi Connection",
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = "Enter the Primary IPv4, WebSocket Port, and 6-digit Pairing PIN shown on the desktop server.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
              value = hostInput,
              onValueChange = { hostInput = it },
              label = { Text("Desktop IP Address") },
              placeholder = { Text("192.168.1.42") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("input_host"),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              OutlinedTextField(
                value = portInput,
                onValueChange = { portInput = it.filter { ch -> ch.isDigit() } },
                label = { Text("Port") },
                placeholder = { Text("8765") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f).testTag("input_port"),
              )
              OutlinedTextField(
                value = pinOrTokenInput,
                onValueChange = { pinOrTokenInput = it },
                label = { Text("6-Digit PIN") },
                placeholder = { Text("482910") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier =
                  Modifier.weight(1.4f).focusRequester(pinFocusRequester).testTag("input_pin"),
              )
            }

            Button(
              onClick = { onConnectManual(hostInput, portInput, pinOrTokenInput) },
              modifier = Modifier.fillMaxWidth().testTag("btn_manual_connect"),
            ) {
              Icon(imageVector = Icons.Rounded.Link, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Connect to Desktop")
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = "Pairing Payload Import",
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = "Paste a desktop QR pairing JSON payload directly if camera access is unavailable.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
              value = qrJsonPayloadInput,
              onValueChange = { qrJsonPayloadInput = it },
              label = { Text("QR JSON Payload") },
              maxLines = 3,
              modifier = Modifier.fillMaxWidth().testTag("input_qr_payload"),
            )
            OutlinedButton(
              onClick = { onConnectPayload(qrJsonPayloadInput) },
              enabled = qrJsonPayloadInput.isNotBlank(),
              modifier = Modifier.fillMaxWidth().testTag("btn_import_qr_payload"),
            ) {
              Text("Connect with Payload")
            }
          }
        }
      }
    }
  }
}
