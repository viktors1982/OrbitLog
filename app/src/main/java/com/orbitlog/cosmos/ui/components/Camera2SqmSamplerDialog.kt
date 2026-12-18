package com.orbitlog.cosmos.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.orbitlog.cosmos.R
import com.orbitlog.cosmos.domain.AstroPhotoEngine
import java.util.Locale

/**
 * Optional Camera2 Y-plane center-ROI luminance sampler for Calibrated Relative SQM / Bortle estimation.
 * Safely releases Camera2 hardware resources on dismiss and gracefully reports unavailable cameras.
 */
@Composable
fun Camera2SqmSamplerDialog(
    calibrationOffsetMag: Double,
    onDismiss: () -> Unit,
    onApplyEstimate: (bortleClass: Int, relativeMpsas: Double) -> Unit
) {
    val context = LocalContext.current
    var meanLuma by remember { mutableDoubleStateOf(-1.0) }
    var statusError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val thread = HandlerThread("orbitlog-sqm-camera").apply { start() }
        val handler = Handler(thread.looper)
        var cameraDevice: CameraDevice? = null
        var captureSession: CameraCaptureSession? = null
        var imageReader: ImageReader? = null

        runCatching {
            val camMgr = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            val rearId = camMgr?.cameraIdList?.firstOrNull { id ->
                camMgr.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: camMgr?.cameraIdList?.firstOrNull()

            if (camMgr == null || rearId == null) {
                statusError = "No compatible Camera2 sensor found on this device."
            } else {
                val reader = ImageReader.newInstance(320, 240, ImageFormat.YUV_420_888, 2)
                imageReader = reader
                reader.setOnImageAvailableListener({ r ->
                    val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                    try {
                        val yPlane = img.planes[0]
                        val buf = yPlane.buffer
                        val rowStride = yPlane.rowStride
                        val w = img.width
                        val h = img.height
                        var sum = 0L
                        var count = 0L
                        // Sample central 50% zenith ROI every 2nd pixel
                        val yStart = h / 4
                        val yEnd = (h * 3) / 4
                        val xStart = w / 4
                        val xEnd = (w * 3) / 4
                        var y = yStart
                        while (y < yEnd) {
                            var x = xStart
                            while (x < xEnd) {
                                val idx = y * rowStride + x
                                if (idx in 0 until buf.limit()) {
                                    sum += (buf.get(idx).toInt() and 0xFF)
                                    count++
                                }
                                x += 2
                            }
                            y += 2
                        }
                        if (count > 0) {
                            meanLuma = sum.toDouble() / count.toDouble()
                        }
                    } finally {
                        img.close()
                    }
                }, handler)

                val hasCamPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasCamPerm) {
                    statusError = "Camera permission not granted."
                } else {
                    try {
                        camMgr.openCamera(rearId, object : CameraDevice.StateCallback() {
                            override fun onOpened(device: CameraDevice) {
                                cameraDevice = device
                                runCatching {
                                    val surface = reader.surface
                                    @Suppress("DEPRECATION")
                                    device.createCaptureSession(
                                        listOf(surface),
                                        object : CameraCaptureSession.StateCallback() {
                                            override fun onConfigured(session: CameraCaptureSession) {
                                                captureSession = session
                                                runCatching {
                                                    val req = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                                        addTarget(surface)
                                                    }
                                                    session.setRepeatingRequest(req.build(), null, handler)
                                                }
                                            }

                                            override fun onConfigureFailed(session: CameraCaptureSession) {
                                                statusError = "Camera2 preview configuration failed."
                                            }
                                        },
                                        handler
                                    )
                                }.onFailure { statusError = it.message ?: "Camera2 error" }
                            }

                            override fun onDisconnected(device: CameraDevice) {
                                device.close()
                            }

                            override fun onError(device: CameraDevice, error: Int) {
                                statusError = "Camera2 error code $error"
                                device.close()
                            }
                        }, handler)
                    } catch (se: SecurityException) {
                        statusError = se.message ?: "Camera permission denied."
                    }
                }
            }
        }.onFailure { err ->
            statusError = err.message ?: "Camera2 unavailable"
        }

        onDispose {
            runCatching { captureSession?.close() }
            runCatching { cameraDevice?.close() }
            runCatching { imageReader?.close() }
            thread.quitSafely()
        }
    }

    val estimate = if (meanLuma >= 0.0) {
        AstroPhotoEngine.estimateFromCameraLuminance(
            meanLuminance0To255 = meanLuma,
            iso = 800,
            exposureSec = 0.25,
            calibrationOffsetMag = calibrationOffsetMag
        )
    } else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sqm_camera_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.sqm_camera_dialog_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (statusError != null) {
                    Text(
                        text = statusError!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                } else if (estimate != null) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "Y-Plane Mean: %.1f / 255\nRelative Est.: %.2f mag/arcsec² (Bortle %d)",
                            meanLuma,
                            estimate.relativeMpsas,
                            estimate.bortleClass
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        text = "Sampling Camera2 luminance…",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = estimate != null,
                onClick = {
                    val e = estimate ?: return@Button
                    onApplyEstimate(e.bortleClass, e.relativeMpsas)
                }
            ) {
                Text(stringResource(R.string.sqm_apply_sample))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
