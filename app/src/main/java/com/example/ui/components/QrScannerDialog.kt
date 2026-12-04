package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors

/**
 * Live CameraX + ZXing QR Code Scanner with runtime CAMERA permission flow
 * and manual QR token / phone entry fallback for emulators or non-camera devices.
 */
@Composable
fun QrCheckInDialog(
    onCodeDetected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var manualCode by remember { mutableStateOf("") }
    var alreadyScanned by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteCard,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, tint = PulseOrange)
                Text("QR Code Check-In", style = MaterialTheme.typography.headlineSmall, color = PureWhite)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (hasCameraPermission && cameraError == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(ObsidianBlack)
                            .border(2.dp, PulseOrange.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        CameraQrPreview(
                            onQrDecoded = { token ->
                                if (!alreadyScanned) {
                                    alreadyScanned = true
                                    onCodeDetected(token)
                                }
                            },
                            onCameraError = { err -> cameraError = err }
                        )
                        Box(
                            modifier = Modifier
                                .size(140.dp)
                                .border(2.dp, PulseOrange, RoundedCornerShape(14.dp))
                        )
                    }
                    Text(
                        "Point camera at the member's IronPulse QR pass.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AshText
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CarbonSurface,
                        border = BorderStroke(1.dp, SteelBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                tint = PulseOrange,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = cameraError ?: "Camera permission is required for live QR scanning.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AshText
                            )
                            if (cameraError == null) {
                                Button(
                                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("grant_camera_qr_button")
                                ) {
                                    Text("Enable Camera Scanner")
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = SteelBorderSubtle)
                Text(
                    "Or enter QR token / Member ID / Phone",
                    style = MaterialTheme.typography.labelMedium,
                    color = AshText
                )
                OutlinedTextField(
                    value = manualCode,
                    onValueChange = { manualCode = it },
                    placeholder = { Text("IRONPULSE:gym_...:mem_...") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("manual_qr_input")
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = AshText) }
        },
        confirmButton = {
            Button(
                onClick = { if (manualCode.isNotBlank()) onCodeDetected(manualCode.trim()) },
                enabled = manualCode.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("submit_manual_qr_button")
            ) {
                Text("Check In")
            }
        }
    )
}

@Composable
private fun CameraQrPreview(
    onQrDecoded: (String) -> Unit,
    onCameraError: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    val reader = remember {
        MultiFormatReader().apply {
            setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)))
        }
    }

    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    AndroidView(
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val providerFuture = ProcessCameraProvider.getInstance(ctx)
            providerFuture.addListener({
                try {
                    val provider = providerFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                        decodeQrFromProxy(imageProxy, reader)?.let { code ->
                            mainExecutor.execute { onQrDecoded(code) }
                        }
                    }
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis
                    )
                } catch (e: Exception) {
                    Log.w("QrScanner", "Camera binding failed: ${e.message}")
                    onCameraError("Camera unavailable on this device. Use manual QR code entry below.")
                }
            }, mainExecutor)
            previewView
        },
        modifier = Modifier.fillMaxSize()
    )
}

private fun decodeQrFromProxy(imageProxy: ImageProxy, reader: MultiFormatReader): String? {
    return try {
        val plane = imageProxy.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val data = ByteArray(buffer.remaining())
        buffer.get(data)
        val rowStride = plane.rowStride.coerceAtLeast(imageProxy.width)
        val width = imageProxy.width
        val height = imageProxy.height
        val usableHeight = (data.size / rowStride).coerceAtMost(height).coerceAtLeast(1)
        val source = PlanarYUVLuminanceSource(data, rowStride, usableHeight, 0, 0, width, usableHeight, false)
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        reader.decodeWithState(bitmap).text
    } catch (_: Exception) {
        null
    } finally {
        reader.reset()
        imageProxy.close()
    }
}
