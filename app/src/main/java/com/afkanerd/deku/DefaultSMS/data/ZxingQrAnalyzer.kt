package com.afkanerd.deku.DefaultSMS.data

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

import java.nio.ByteBuffer

class ZxingQrCodeAnalyzer(
    // 0.65f means the scan area covers 65% of the screen's shorter side
    private val cropRatio: Float = 0.65f,
    private val onQrCodeScanned: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true
            )
        )
    }

    override fun analyze(image: ImageProxy) {
        if (image.format !in listOf(ImageFormat.YUV_420_888, ImageFormat.YUV_422_888, ImageFormat.YUV_444_888)) {
            image.close()
            return
        }

        val yPlane = image.planes[0]
        val yBuffer: ByteBuffer = yPlane.buffer
        val data = ByteArray(yBuffer.remaining())
        yBuffer.get(data)

        val width = image.width
        val height = image.height
        // Use rowStride instead of width to avoid skewed image bugs on certain devices
        val rowStride = yPlane.rowStride

        // 1. Calculate the centered square region
        val cropSize = (minOf(width, height) * cropRatio).toInt()
        val cropLeft = (width - cropSize) / 2
        val cropTop = (height - cropSize) / 2

        // 2. Pass the crop offsets directly to PlanarYUVLuminanceSource
        val source = PlanarYUVLuminanceSource(
            data,
            rowStride,
            height,
            cropLeft,
            cropTop,
            cropSize,
            cropSize,
            false
        )

        val binaryBitmap = BinaryBitmap(HybridBinarizer(source))

        try {
            val result = reader.decodeWithState(binaryBitmap)
            onQrCodeScanned(result.text)
        } catch (e: NotFoundException) {
            // No QR code found inside the cropped square
        } finally {
            reader.reset()
            image.close()
        }
    }
}