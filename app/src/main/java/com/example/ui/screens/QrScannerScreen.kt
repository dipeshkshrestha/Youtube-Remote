package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.network.ProtocolParser
import com.example.network.QrCodeAnalyzer
import java.util.concurrent.Executors

@Composable
fun QrScannerScreen(
  onBack: () -> Unit,
  onQrPairingScanned: (String) -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    )
  }
  var permissionDeniedOnce by remember { mutableStateOf(false) }
  var torchEnabled by remember { mutableStateOf(false) }
  var scanHint by remember {
    mutableStateOf("Point your camera at the QR code shown in the desktop terminal or dashboard.")
  }
  var cameraRef by remember { mutableStateOf<Camera?>(null) }
  var hasHandledValidScan by remember { mutableStateOf(false) }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasCameraPermission = granted
      if (!granted) {
        permissionDeniedOnce = true
      }
    }

  LaunchedEffect(Unit) {
    if (!hasCameraPermission) {
      permissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
  DisposableEffect(Unit) {
    onDispose {
      analyzerExecutor.shutdown()
    }
  }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Black)
        .windowInsetsPadding(WindowInsets.safeDrawing),
  ) {
    if (hasCameraPermission) {
      AndroidView(
        factory = { ctx ->
          val previewView =
            PreviewView(ctx).apply {
              scaleType = PreviewView.ScaleType.FILL_CENTER
            }

          val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
          cameraProviderFuture.addListener(
            {
              val cameraProvider = cameraProviderFuture.get()
              val preview =
                Preview.Builder().build().also {
                  it.setSurfaceProvider(previewView.surfaceProvider)
                }
              val analysis =
                ImageAnalysis.Builder()
                  .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                  .build()
                  .also { imageAnalysis ->
                    imageAnalysis.setAnalyzer(
                      analyzerExecutor,
                      QrCodeAnalyzer { rawQrText ->
                        if (hasHandledValidScan) return@QrCodeAnalyzer
                        val parsed = ProtocolParser.parsePairingPayload(rawQrText)
                        if (parsed != null) {
                          hasHandledValidScan = true
                          previewView.post { onQrPairingScanned(rawQrText) }
                        } else {
                          previewView.post {
                            scanHint =
                              "QR detected, but it is not a YouTube Remote pairing code."
                          }
                        }
                      },
                    )
                  }

              try {
                cameraProvider.unbindAll()
                cameraRef =
                  cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                  )
              } catch (_: Exception) {
                scanHint = "Unable to open camera on this device. Use manual IP & PIN instead."
              }
            },
            ContextCompat.getMainExecutor(ctx),
          )
          previewView
        },
        modifier = Modifier.fillMaxSize().testTag("qr_camera_preview"),
      )

      ScannerOverlayViewfinder(accentColor = MaterialTheme.colorScheme.primary)

      Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp).align(Alignment.TopCenter),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onBack,
          colors =
            IconButtonDefaults.iconButtonColors(
              containerColor = Color.Black.copy(alpha = 0.55f),
              contentColor = Color.White,
            ),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_scanner_back"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.cd_back),
          )
        }

        IconButton(
          onClick = {
            val next = !torchEnabled
            torchEnabled = next
            cameraRef?.cameraControl?.enableTorch(next)
          },
          colors =
            IconButtonDefaults.iconButtonColors(
              containerColor = Color.Black.copy(alpha = 0.55f),
              contentColor = Color.White,
            ),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_scanner_torch"),
        ) {
          Icon(
            imageVector =
              if (torchEnabled) Icons.Rounded.FlashlightOff else Icons.Rounded.FlashlightOn,
            contentDescription = stringResource(R.string.cd_toggle_flashlight),
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Black.copy(alpha = 0.72f),
        modifier =
          Modifier
            .align(Alignment.BottomCenter)
            .padding(horizontal = 24.dp, vertical = 32.dp),
      ) {
        Text(
          text = scanHint,
          style = MaterialTheme.typography.bodyMedium,
          color = Color.White,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
        )
      }
    } else {
      Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Icon(
          imageVector = Icons.Rounded.CameraAlt,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
          text = "Camera Permission Required",
          style = MaterialTheme.typography.titleLarge,
          color = Color.White,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text =
            "Allow camera access to scan the desktop QR pairing code, or go back to enter the IP address and 6-digit PIN manually.",
          style = MaterialTheme.typography.bodyMedium,
          color = Color.White.copy(alpha = 0.78f),
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(22.dp))
        Button(
          onClick = {
            if (permissionDeniedOnce) {
              val intent =
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                  data = Uri.fromParts("package", context.packageName, null)
                }
              context.startActivity(intent)
            } else {
              permissionLauncher.launch(Manifest.permission.CAMERA)
            }
          },
          modifier = Modifier.fillMaxWidth().testTag("btn_grant_camera"),
        ) {
          Text(if (permissionDeniedOnce) "Open App Settings" else "Allow Camera")
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = onBack,
          modifier = Modifier.fillMaxWidth().testTag("btn_camera_cancel"),
        ) {
          Text("Use Manual IP & PIN", color = Color.White)
        }
      }
    }
  }
}

@Composable
private fun ScannerOverlayViewfinder(accentColor: Color) {
  Canvas(modifier = Modifier.fillMaxSize()) {
    val boxSize = size.minDimension * 0.64f
    val left = (size.width - boxSize) / 2f
    val top = (size.height - boxSize) / 2f
    val rect = Rect(left, top, left + boxSize, top + boxSize)
    val radius = 24.dp.toPx()

    val cutout =
      Path().apply {
        addRoundRect(RoundRect(rect, CornerRadius(radius, radius)))
      }

    clipPath(cutout, clipOp = ClipOp.Difference) {
      drawRect(Color.Black.copy(alpha = 0.58f))
    }

    val stroke = 4.dp.toPx()
    val cornerLen = 32.dp.toPx()

    // Top-left bracket
    drawLine(accentColor, Offset(left, top + cornerLen), Offset(left, top), stroke, StrokeCap.Round)
    drawLine(accentColor, Offset(left, top), Offset(left + cornerLen, top), stroke, StrokeCap.Round)

    // Top-right bracket
    drawLine(
      accentColor,
      Offset(rect.right - cornerLen, top),
      Offset(rect.right, top),
      stroke,
      StrokeCap.Round,
    )
    drawLine(
      accentColor,
      Offset(rect.right, top),
      Offset(rect.right, top + cornerLen),
      stroke,
      StrokeCap.Round,
    )

    // Bottom-left bracket
    drawLine(
      accentColor,
      Offset(left, rect.bottom - cornerLen),
      Offset(left, rect.bottom),
      stroke,
      StrokeCap.Round,
    )
    drawLine(
      accentColor,
      Offset(left, rect.bottom),
      Offset(left + cornerLen, rect.bottom),
      stroke,
      StrokeCap.Round,
    )

    // Bottom-right bracket
    drawLine(
      accentColor,
      Offset(rect.right - cornerLen, rect.bottom),
      Offset(rect.right, rect.bottom),
      stroke,
      StrokeCap.Round,
    )
    drawLine(
      accentColor,
      Offset(rect.right, rect.bottom - cornerLen),
      Offset(rect.right, rect.bottom),
      stroke,
      StrokeCap.Round,
    )

    drawRoundRect(
      color = Color.White.copy(alpha = 0.16f),
      topLeft = Offset(left, top),
      size = androidx.compose.ui.geometry.Size(boxSize, boxSize),
      cornerRadius = CornerRadius(radius, radius),
      style = Stroke(width = 1.dp.toPx()),
    )
  }
}
