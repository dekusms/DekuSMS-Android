package com.afkanerd.deku.DefaultSMS.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PaintingStyle.Companion.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.afkanerd.deku.DefaultSMS.R
import com.afkanerd.deku.DefaultSMS.data.ZxingQrCodeAnalyzer
import java.util.concurrent.Executors

@Composable
fun QrScannerScreen(
    onBackNavigationCallback: () -> Unit,
    onScanCallback: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val configuration = LocalConfiguration.current
    val cropRatio = 0.65f

    // Match visual cutout size to the analyzer's cropRatio
    val boxSize = (configuration.screenWidthDp * cropRatio).dp

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    BackHandler {
        onBackNavigationCallback()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (hasCameraPermission) {
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

                    cameraProviderFuture.addListener({
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }

                        val imageAnalysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also {
                                it.setAnalyzer(
                                    Executors.newSingleThreadExecutor(),
                                    ZxingQrCodeAnalyzer { result ->
                                        onScanCallback(result)
                                        onBackNavigationCallback()
                                    }
                                )
                            }

                        try {
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                imageAnalysis
                            )
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }, ContextCompat.getMainExecutor(ctx))

                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )

            QrViewfinderOverlay(
                boxSize = boxSize,
                borderColor = Color.Green
            )
        } else {
            Text(
                text = stringResource(R.string.camera_permission_is_required_to_scan_qr_codes),
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

@Composable
fun QrViewfinderOverlay(
    modifier: Modifier = Modifier,
    boxSize: Dp = 250.dp,
    cornerRadius: Dp = 16.dp,
    borderColor: Color = Color.White,
    overlayColor: Color = Color.Black.copy(alpha = 0.6f)
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            // Required so BlendMode.Clear punches through to the camera feed below
            .graphicsLayer(alpha = 0.99f)
    ) {
        val boxPx = boxSize.toPx()
        val radiusPx = cornerRadius.toPx()
        val left = (size.width - boxPx) / 2f
        val top = (size.height - boxPx) / 2f

        // 1. Draw the dimmed background
        drawRect(color = overlayColor)

        // 2. Cut out the transparent square in the center
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = Size(boxPx, boxPx),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            blendMode = BlendMode.Clear
        )

        // 3. Draw a border around the square (or corner brackets)
        drawRoundRect(
            color = borderColor,
            topLeft = Offset(left, top),
            size = Size(boxPx, boxPx),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}