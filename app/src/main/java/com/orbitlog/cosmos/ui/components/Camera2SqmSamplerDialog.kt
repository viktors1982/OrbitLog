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
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Size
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
import androidx.compose.runtime.mutableIntStateOf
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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Optional Camera2 Y-plane center-ROI luminance sampler for Calibrated Relative SQM / Bortle estimation.
 * - Queries device SCALER_STREAM_CONFIGURATION_MAP for a supported YUV_420_888 size
 * - Extracts live per-frame ISO (SENSOR_SENSITIVITY) and exposure (SENSOR_EXPOSURE_TIME) from TotalCaptureResult
 * - Guards against fast-dismiss CameraDevice leaks via AtomicBoolean lifecycle state
 */
@Composable
fun Camera2SqmSamplerDialog(
    calibrationOffsetMag: Double,
    onDismiss: () -> Unit,
    onApplyEstimate: (bortleClass: Int, relativeMpsas: Double) -> Unit
) {
    val context = LocalContext.current
    var meanLuma by remember { mutableDoubleStateOf(-1.0) }
    var measuredIso by remember { mutableIntStateOf(800) }
    var measuredExposureSec by remember { mutableDoubleStateOf(0.25) }
    var statusError by remember { mutableStateOf<String?>(null) }

    val noCamMsg = stringResource(R.string.sqm_camera_unavailable)
    val noPermMsg = stringResource(R.string.sqm_camera_permission_needed)
    val configFailedMsg = stringResource(R.string.sqm_camera_config_failed)

    DisposableEffect(Unit) {
        val mainHandler = Handler(Looper.getMainLooper())
        val thread = HandlerThread("orbitlog-sqm-camera").apply { start() }
        val handler = Handler(thread.looper)
        val disposed = AtomicBoolean(false)
        val latestIso = AtomicInteger(800)
        val latestExpNs = AtomicLong(250_000_000L)

        var cameraDevice: CameraDevice? = null
        var captureSession: CameraCaptureSession? = null
        var imageReader: ImageReader? = null

        fun postError(msg: String) {
            if (!disposed.get()) {
                mainHandler.post { if (!disposed.get()) statusError = msg }
            }
        }

        runCatching {
            val camMgr = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            val rearId = camMgr?.cameraIdList?.firstOrNull { id ->
                camMgr.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: camMgr?.cameraIdList?.firstOrNull()

            if (camMgr == null || rearId == null) {
                postError(noCamMsg)
            } else {
                val chars = camMgr.getCameraCharacteristics(rearId)
                val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                val supportedSizes = map?.getOutputSizes(ImageFormat.YUV_420_888).orEmpty()
                val chosenSize: Size = supportedSizes
                    .filter { it.width >= 320 && it.height >= 240 }
                    .minByOrNull { it.width.toLong() * it.height.toLong() }
                    ?: supportedSizes.minByOrNull { it.width.toLong() * it.height.toLong() }
                    ?: Size(320, 240)

                val reader = ImageReader.newInstance(
                    chosenSize.width,
                    chosenSize.height,
                    ImageFormat.YUV_420_888,
                    2
                )
                imageReader = reader
                reader.setOnImageAvailableListener({ r ->
                    if (disposed.get()) return@setOnImageAvailableListener
                    val img = runCatching { r.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
                    try {
                        val yPlane = img.planes[0]
                        val buf = yPlane.buffer
                        val rowStride = yPlane.rowStride
                        val pixelStride = yPlane.pixelStride.coerceAtLeast(1)
                        val w = img.width
                        val h = img.height
                        var sum = 0L
                        var count = 0L
                        // Sample central 50% zenith ROI with adaptive stride
                        val step = maxOf(2, minOf(w, h) / 120)
                        val yStart = h / 4
                        val yEnd = (h * 3) / 4
                        val xStart = w / 4
                        val xEnd = (w * 3) / 4
                        var y = yStart
                        while (y < yEnd) {
                            var x = xStart
                            while (x < xEnd) {
                                val idx = y * rowStride + x * pixelStride
                                if (idx in 0 until buf.limit()) {
                                    sum += (buf.get(idx).toInt() and 0xFF)
                                    count++
                                }
                                x += step
                            }
                            y += step
                        }
                        if (count > 0 && !disposed.get()) {
                            val avg = sum.toDouble() / count.toDouble()
                            val isoVal = latestIso.get()
                            val expSec = (latestExpNs.get() / 1_000_000_000.0).coerceIn(0.001, 30.0)
                            mainHandler.post {
                                if (!disposed.get()) {
                                    meanLuma = avg
                                    measuredIso = isoVal
                                    measuredExposureSec = expSec
                                }
                            }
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
                    postError(noPermMsg)
                } else {
                    val captureCallback = object : CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureCompleted(
                            session: CameraCaptureSession,
                            request: CaptureRequest,
                            result: TotalCaptureResult
                        ) {
                            result.get(CaptureResult.SENSOR_SENSITIVITY)?.let { iso ->
                                if (iso in 25..102400) latestIso.set(iso)
                            }
                            result.get(CaptureResult.SENSOR_EXPOSURE_TIME)?.let { expNs ->
                                if (expNs > 0L) latestExpNs.set(expNs)
                            }
                        }
                    }

                    try {
                        camMgr.openCamera(rearId, object : CameraDevice.StateCallback() {
                            override fun onOpened(device: CameraDevice) {
                                if (disposed.get()) {
                                    runCatching { device.close() }
                                    return
                                }
                                cameraDevice = device
                                runCatching {
                                    val surface = reader.surface
                                    @Suppress("DEPRECATION")
                                    device.createCaptureSession(
                                        listOf(surface),
                                        object : CameraCaptureSession.StateCallback() {
                                            override fun onConfigured(session: CameraCaptureSession) {
                                                if (disposed.get()) {
                                                    runCatching { session.close() }
                                                    return
                                                }
                                                captureSession = session
                                                runCatching {
                                                    val req = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                                        addTarget(surface)
                                                    }
                                                    session.setRepeatingRequest(req.build(), captureCallback, handler)
                                                }.onFailure { postError(it.message ?: configFailedMsg) }
                                            }

                                            override fun onConfigureFailed(session: CameraCaptureSession) {
                                                postError(configFailedMsg)
                                            }
                                        },
                                        handler
                                    )
                                }.onFailure { postError(it.message ?: configFailedMsg) }
                            }

                            override fun onDisconnected(device: CameraDevice) {
                                runCatching { device.close() }
                            }

                            override fun onError(device: CameraDevice, error: Int) {
                                postError("Camera2 error ($error)")
                                runCatching { device.close() }
                            }
                        }, handler)
                    } catch (se: SecurityException) {
                        postError(se.message ?: noPermMsg)
                    }
                }
            }
        }.onFailure { err ->
            postError(err.message ?: noCamMsg)
        }

        onDispose {
            disposed.set(true)
            runCatching { captureSession?.close() }
            runCatching { cameraDevice?.close() }
            runCatching { imageReader?.close() }
            thread.quitSafely()
        }
    }

    val estimate = if (meanLuma >= 0.0) {
        AstroPhotoEngine.estimateFromCameraLuminance(
            meanLuminance0To255 = meanLuma,
            iso = measuredIso,
            exposureSec = measuredExposureSec,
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
                        text = stringResource(
                            R.string.sqm_camera_reading,
                            String.format(Locale.US, "%.1f", meanLuma),
                            measuredIso,
                            String.format(Locale.US, "%.3f", measuredExposureSec),
                            String.format(Locale.US, "%.2f", estimate.relativeMpsas),
                            estimate.bortleClass
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        text = stringResource(R.string.sqm_camera_sampling),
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
