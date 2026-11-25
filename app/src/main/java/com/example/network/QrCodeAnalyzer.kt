package com.example.network

import android.graphics.ImageFormat
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer

class QrCodeAnalyzer(
  private val onQrDetected: (String) -> Unit,
) : ImageAnalysis.Analyzer {

  private val reader =
    MultiFormatReader().apply {
      setHints(
        mapOf(
          DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
          DecodeHintType.TRY_HARDER to true,
        )
      )
    }

  @Volatile private var lastScanTimestampMs: Long = 0L

  override fun analyze(image: ImageProxy) {
    try {
      val now = System.currentTimeMillis()
      if (now - lastScanTimestampMs < 400L) {
        return
      }

      if (
        image.format != ImageFormat.YUV_420_888 &&
        image.format != ImageFormat.YUV_422_888 &&
        image.format != ImageFormat.YUV_444_888
      ) {
        return
      }

      val yPlane = image.planes.firstOrNull() ?: return
      val yBuffer = yPlane.buffer
      val rowStride = yPlane.rowStride
      val width = image.width
      val height = image.height

      val yBytes = ByteArray(width * height)
      if (rowStride == width) {
        yBuffer.get(yBytes, 0, yBytes.size)
      } else {
        val rowData = ByteArray(rowStride)
        for (row in 0 until height) {
          yBuffer.position(row * rowStride)
          val bytesToRead = minOf(rowStride, yBuffer.remaining())
          yBuffer.get(rowData, 0, bytesToRead)
          System.arraycopy(rowData, 0, yBytes, row * width, width)
        }
      }

      val source =
        PlanarYUVLuminanceSource(
          yBytes,
          width,
          height,
          0,
          0,
          width,
          height,
          false,
        )
      val bitmap = BinaryBitmap(HybridBinarizer(source))
      val result = reader.decodeWithState(bitmap)
      val text = result?.text?.trim().orEmpty()
      if (text.isNotEmpty()) {
        lastScanTimestampMs = now
        onQrDetected(text)
      }
    } catch (_: NotFoundException) {
      // No QR code in frame
    } catch (_: Exception) {
      // Ignore transient frame decode errors
    } finally {
      reader.reset()
      image.close()
    }
  }
}
