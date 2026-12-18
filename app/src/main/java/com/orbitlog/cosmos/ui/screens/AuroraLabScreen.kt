package com.orbitlog.cosmos.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orbitlog.cosmos.OrbitLogContainer
import com.orbitlog.cosmos.R
import com.orbitlog.cosmos.data.model.AuroraVisibilityTier
import com.orbitlog.cosmos.data.model.SensorPreset
import com.orbitlog.cosmos.data.prefs.OrbitSettings
import com.orbitlog.cosmos.domain.AstroPhotoEngine
import com.orbitlog.cosmos.domain.AstronomyEphemerisEngine
import com.orbitlog.cosmos.domain.AuroraEngine
import com.orbitlog.cosmos.ui.bortleDescription
import com.orbitlog.cosmos.ui.components.AuroraOvalCanvas
import com.orbitlog.cosmos.ui.components.Camera2SqmSamplerDialog
import com.orbitlog.cosmos.ui.labelRes
import com.orbitlog.cosmos.ui.localizedName
import com.orbitlog.cosmos.ui.theme.LocalNightVisionRed
import com.orbitlog.cosmos.ui.theme.OrbitColors
import com.orbitlog.cosmos.util.AppLocaleManager
import com.orbitlog.cosmos.util.OrbitFormatUtils
import com.orbitlog.cosmos.widget.OrbitLogGlanceWidget
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AuroraLabScreen(
    container: OrbitLogContainer,
    settings: OrbitSettings,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val isLv = AppLocaleManager.isLatvianActive(context)
    val nightRed = LocalNightVisionRed.current
    val scope = rememberCoroutineScope()

    var subTab by remember { mutableIntStateOf(0) } // 0 = Aurora Oval, 1 = AstroPhoto & SQM

    val latestSpaceWeather by container.repository.observeLatestSpaceWeather()
        .collectAsStateWithLifecycle(initialValue = null)

    var kpSlider by remember { mutableFloatStateOf(2.5f) }
    LaunchedEffect(latestSpaceWeather?.kpIndex) {
        val dbKp = latestSpaceWeather?.kpIndex
        if (dbKp != null) kpSlider = dbKp.toFloat()
    }

    var isFetchingKp by remember { mutableStateOf(false) }

    // AstroPhoto state
    var sensorPreset by remember(settings.sensorPreset) { mutableStateOf(settings.sensorPreset) }
    var focalLengthMm by remember(settings.focalLengthMm) { mutableIntStateOf(settings.focalLengthMm) }
    var apertureFStop by remember(settings.apertureFStop) { mutableDoubleStateOf(settings.apertureFStop) }
    var targetDecDeg by remember { mutableIntStateOf(0) }
    var selectedFramingTargetId by remember { mutableStateOf("M31") }

    // Calibrated Relative SQM / Bortle state
    var bortleClass by remember(settings.manualBortleClass) { mutableIntStateOf(settings.manualBortleClass) }
    var sqmOffset by remember(settings.sqmCalibrationOffset) { mutableFloatStateOf(settings.sqmCalibrationOffset.toFloat()) }
    var cameraSampleMpsas by remember { mutableStateOf<Double?>(null) }
    var showCameraSampler by remember { mutableStateOf(false) }

    val camPermDeniedMsg = stringResource(R.string.sqm_camera_permission_needed)
    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) showCameraSampler = true else onShowMessage(camPermDeniedMsg)
    }

    var sunTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            sunTickMs = System.currentTimeMillis()
        }
    }

    val netDisabledMsg = stringResource(R.string.passes_network_disabled)
    val currentSun = remember(sunTickMs / 60_000L, settings.observerLatDeg, settings.observerLonDeg) {
        AstronomyEphemerisEngine.computeSun(
            sunTickMs,
            settings.observerLatDeg,
            settings.observerLonDeg
        )
    }
    val auroraForecast = remember(kpSlider, settings.observerLatDeg, settings.observerLonDeg, currentSun) {
        AuroraEngine.evaluate(
            kpIndex = kpSlider.toDouble(),
            geoLatDeg = settings.observerLatDeg,
            geoLonDeg = settings.observerLonDeg,
            sunAltitudeDeg = currentSun.horizontal.altitudeDeg
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Sub-tab switcher
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = subTab == 0,
                    onClick = { subTab = 0 },
                    label = { Text(stringResource(R.string.lab_tab_aurora), fontWeight = FontWeight.SemiBold) },
                    leadingIcon = { Icon(Icons.Filled.AutoAwesome, null, Modifier.size(16.dp)) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = subTab == 1,
                    onClick = { subTab = 1 },
                    label = { Text(stringResource(R.string.lab_tab_photo), fontWeight = FontWeight.SemiBold) },
                    leadingIcon = { Icon(Icons.Filled.PhotoCamera, null, Modifier.size(16.dp)) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (subTab == 0) {
            // AURORA OVAL SECTION
            item {
                val tierColor = when {
                    nightRed -> OrbitColors.NightRedPrimary
                    auroraForecast.visibilityTier == AuroraVisibilityTier.OVERHEAD_CORONA -> OrbitColors.NebulaViolet
                    auroraForecast.visibilityTier == AuroraVisibilityTier.ACTIVE_ARCS -> OrbitColors.AuroraEmerald
                    auroraForecast.visibilityTier == AuroraVisibilityTier.HORIZON_GLOW -> OrbitColors.SolarAmber
                    else -> OrbitColors.SlateMuted
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.aurora_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = String.format(Locale.US, "Kp %.1f · %s", auroraForecast.kpIndex, auroraForecast.gScale.code),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = tierColor
                            )
                        }

                        AuroraOvalCanvas(
                            forecast = auroraForecast,
                            siteLabel = settings.observerLabel
                        )

                        Text(
                            text = stringResource(auroraForecast.visibilityTier.labelRes()),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tierColor
                        )

                        val signedOvalBoundary = if (auroraForecast.geomagneticLatDeg >= 0.0) {
                            auroraForecast.ovalEquatorwardBoundaryMlatDeg
                        } else {
                            -auroraForecast.ovalEquatorwardBoundaryMlatDeg
                        }
                        Text(
                            text = stringResource(
                                R.string.aurora_mlat_label,
                                OrbitFormatUtils.formatLatSignedHemisphere(auroraForecast.geomagneticLatDeg, isLv),
                                OrbitFormatUtils.formatLatSignedHemisphere(signedOvalBoundary, isLv)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = stringResource(
                                R.string.aurora_thresholds_label,
                                settings.observerLabel,
                                String.format(Locale.US, "%.1f", auroraForecast.minKpForHorizon),
                                String.format(Locale.US, "%.1f", auroraForecast.minKpForArcs),
                                String.format(Locale.US, "%.1f", auroraForecast.minKpForOverhead)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Text(
                            text = stringResource(
                                if (auroraForecast.isDarkEnoughNow) R.string.aurora_darkness_ok
                                else R.string.aurora_darkness_bright
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(Modifier.height(4.dp))

                        Text(
                            text = stringResource(R.string.aurora_kp_sim, String.format(Locale.US, "%.1f", kpSlider)),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Slider(
                            value = kpSlider,
                            onValueChange = { kpSlider = (it * 10f).roundToInt() / 10f },
                            onValueChangeFinished = {
                                scope.launch {
                                    container.repository.saveSimulatedKp(kpSlider.toDouble())
                                    runCatching { OrbitLogGlanceWidget.refreshAll(context) }
                                }
                            },
                            valueRange = 0f..9f
                        )

                        OutlinedButton(
                            enabled = !isFetchingKp,
                            onClick = {
                                if (!settings.networkOptInEnabled) {
                                    onShowMessage(netDisabledMsg)
                                    return@OutlinedButton
                                }
                                isFetchingKp = true
                                scope.launch {
                                    val res = container.repository.refreshKpFromNoaa()
                                    isFetchingKp = false
                                    res.onSuccess { kp ->
                                        kpSlider = kp.toFloat()
                                        runCatching { OrbitLogGlanceWidget.refreshAll(context) }
                                        onShowMessage(
                                            context.getString(R.string.aurora_noaa_updated, String.format(Locale.US, "%.2f", kp))
                                        )
                                    }.onFailure { err ->
                                        onShowMessage(context.getString(R.string.passes_network_failed, err.message ?: "error"))
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.CloudDownload, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.aurora_fetch_noaa), fontSize = 12.sp)
                        }
                    }
                }
            }
        } else {
            // ASTROPHOTO PLANNER + FOV FRAMING + CALIBRATED RELATIVE SQM / BORTLE LAB
            val plan = AstroPhotoEngine.computeExposureForPreset(
                preset = sensorPreset,
                focalLengthMm = focalLengthMm.toDouble(),
                apertureFStop = apertureFStop,
                targetDeclinationDeg = targetDecDeg.toDouble()
            )
            val framingCandidates = container.repository.deepSkyObjects.filter {
                it.id in setOf("M31", "M42", "M45", "M13", "M51", "M57", "M81", "NGC7000")
            }
            val selectedTarget = framingCandidates.firstOrNull { it.id == selectedFramingTargetId }
                ?: framingCandidates.firstOrNull()
            val framing = selectedTarget?.let { AstroPhotoEngine.evaluateFraming(plan, it.sizeArcmin) }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.photo_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SensorPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = sensorPreset == preset,
                                    onClick = {
                                        sensorPreset = preset
                                        scope.launch {
                                            container.settingsRepository.setAstroPhotoDefaults(preset, focalLengthMm, apertureFStop)
                                        }
                                    },
                                    label = { Text(if (isLv) preset.labelLv else preset.labelEn, fontSize = 11.sp) }
                                )
                            }
                        }

                        Text(stringResource(R.string.photo_focal_mm, focalLengthMm), style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = focalLengthMm.toFloat(),
                            onValueChange = { focalLengthMm = it.roundToInt() },
                            onValueChangeFinished = {
                                scope.launch {
                                    container.settingsRepository.setAstroPhotoDefaults(sensorPreset, focalLengthMm, apertureFStop)
                                }
                            },
                            valueRange = 14f..600f
                        )

                        Text(
                            stringResource(R.string.photo_aperture, String.format(Locale.US, "%.1f", apertureFStop)),
                            style = MaterialTheme.typography.labelMedium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(1.4, 1.8, 2.0, 2.8, 4.0, 5.6, 8.0).forEach { fVal ->
                                FilterChip(
                                    selected = kotlin.math.abs(apertureFStop - fVal) < 0.05,
                                    onClick = {
                                        apertureFStop = fVal
                                        scope.launch {
                                            container.settingsRepository.setAstroPhotoDefaults(sensorPreset, focalLengthMm, fVal)
                                        }
                                    },
                                    label = { Text("f/$fVal", fontSize = 11.sp) }
                                )
                            }
                        }

                        Text(stringResource(R.string.photo_declination, targetDecDeg), style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = targetDecDeg.toFloat(),
                            onValueChange = { targetDecDeg = it.roundToInt() },
                            valueRange = 0f..80f
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            ShutterStatBox(
                                label = stringResource(R.string.photo_npf_pinpoint),
                                value = String.format(Locale.US, "%.1f s", plan.npfPinpointSec)
                            )
                            ShutterStatBox(
                                label = stringResource(R.string.photo_npf_relaxed),
                                value = String.format(Locale.US, "%.1f s", plan.npfRelaxedSec)
                            )
                            ShutterStatBox(
                                label = stringResource(R.string.photo_rule500),
                                value = String.format(Locale.US, "%.1f s", plan.rule500Sec)
                            )
                        }

                        Text(
                            text = String.format(
                                Locale.US,
                                "FOV %.2f° × %.2f° · Pixel Pitch %.2f µm · %s",
                                plan.fovWidthDeg,
                                plan.fovHeightDeg,
                                plan.pixelPitchUm,
                                stringResource(R.string.photo_pixel_scale, String.format(Locale.US, "%.2f", plan.pixelScaleArcsecPerPx))
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // FOV Framing Simulator Card
            if (selectedTarget != null && framing != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.photo_fov_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                framingCandidates.forEach { dso ->
                                    FilterChip(
                                        selected = dso.id == selectedTarget.id,
                                        onClick = { selectedFramingTargetId = dso.id },
                                        label = { Text("${dso.id} (${dso.sizeArcmin.roundToInt()}')", fontSize = 11.sp) }
                                    )
                                }
                            }

                            // Visual Sensor Framing Box Canvas
                            val frameStroke = MaterialTheme.colorScheme.primary
                            val dsoFill = if (nightRed) OrbitColors.NightRedPrimary else OrbitColors.NebulaViolet
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                            ) {
                                val aspect = (sensorPreset.widthMm / sensorPreset.heightMm).toFloat()
                                val boxH = size.height * 0.84f
                                val boxW = (boxH * aspect).coerceAtMost(size.width * 0.90f)
                                val left = (size.width - boxW) / 2f
                                val top = (size.height - boxH) / 2f

                                drawRect(color = Color.Black, topLeft = Offset(left, top), size = Size(boxW, boxH))
                                drawRect(
                                    color = frameStroke,
                                    topLeft = Offset(left, top),
                                    size = Size(boxW, boxH),
                                    style = Stroke(2.2f)
                                )
                                val objDiameter = ((framing.fillHeightPercent / 100.0) * boxH)
                                    .toFloat()
                                    .coerceIn(5f, boxH * 1.15f)
                                drawOval(
                                    color = dsoFill.copy(alpha = 0.30f),
                                    topLeft = Offset(size.width / 2f - objDiameter * 0.65f, size.height / 2f - objDiameter * 0.42f),
                                    size = Size(objDiameter * 1.3f, objDiameter * 0.84f)
                                )
                                drawOval(
                                    color = dsoFill,
                                    topLeft = Offset(size.width / 2f - objDiameter * 0.65f, size.height / 2f - objDiameter * 0.42f),
                                    size = Size(objDiameter * 1.3f, objDiameter * 0.84f),
                                    style = Stroke(2f)
                                )
                            }

                            Text(
                                text = "${selectedTarget.id} ${if (isLv) selectedTarget.commonNameLv else selectedTarget.commonNameEn} (${selectedTarget.sizeArcmin}') → ${framing.verdict.localizedName(isLv)} (${stringResource(R.string.photo_fov_height_pct, String.format(Locale.US, "%.1f%%", framing.fillHeightPercent))})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Calibrated Relative SQM / Bortle Lab Card
            item {
                val activeCameraMpsas = cameraSampleMpsas
                val sqmEst = if (activeCameraMpsas != null) {
                    AstroPhotoEngine.estimateFromMpsas(activeCameraMpsas, sqmOffset.toDouble())
                } else {
                    // Manual Bortle reference keeps exact selected Bortle class without double-applying camera zero-point offset
                    AstroPhotoEngine.estimateFromBortleClass(bortleClass, calibrationOffsetMag = 0.0)
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.WbTwilight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.sqm_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (activeCameraMpsas != null) {
                                Text(
                                    text = stringResource(R.string.sqm_camera_applied_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (nightRed) OrbitColors.NightRedPrimary else OrbitColors.AuroraEmerald
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.sqm_disclaimer),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = String.format(
                                Locale.US,
                                "%.2f mag/arcsec² (Rel.) · NELM %.1f–%.1f",
                                sqmEst.relativeMpsas,
                                sqmEst.nelmMin,
                                sqmEst.nelmMax
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = bortleDescription(sqmEst.bortleClass, isLv),
                            style = MaterialTheme.typography.bodySmall
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            (1..9).forEach { b ->
                                FilterChip(
                                    selected = bortleClass == b,
                                    onClick = {
                                        cameraSampleMpsas = null
                                        bortleClass = b
                                        scope.launch {
                                            container.settingsRepository.setSqmCalibration(sqmOffset.toDouble(), b)
                                        }
                                    },
                                    label = { Text("B$b", fontSize = 11.sp) }
                                )
                            }
                        }

                        Text(
                            text = stringResource(
                                R.string.sqm_calibration_offset,
                                String.format(Locale.US, "%+.2f", sqmOffset)
                            ),
                            style = MaterialTheme.typography.labelMedium
                        )
                        Slider(
                            value = sqmOffset,
                            onValueChange = { nextRaw ->
                                val nextVal = (nextRaw * 20f).roundToInt() / 20f
                                val delta = (nextVal - sqmOffset).toDouble()
                                sqmOffset = nextVal
                                cameraSampleMpsas?.let { prevSample ->
                                    val updated = (prevSample + delta).coerceIn(16.0, 22.0)
                                    cameraSampleMpsas = updated
                                    bortleClass = AstroPhotoEngine.estimateFromMpsas(updated, nextVal.toDouble()).bortleClass
                                }
                            },
                            onValueChangeFinished = {
                                scope.launch {
                                    container.settingsRepository.setSqmCalibration(sqmOffset.toDouble(), bortleClass)
                                }
                            },
                            valueRange = -3f..3f
                        )

                        OutlinedButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    showCameraSampler = true
                                } else {
                                    cameraPermLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.CameraAlt, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.sqm_camera_sample), fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    if (showCameraSampler) {
        Camera2SqmSamplerDialog(
            calibrationOffsetMag = sqmOffset.toDouble(),
            onDismiss = { showCameraSampler = false },
            onApplyEstimate = { sampledBortle, sampledMpsas ->
                bortleClass = sampledBortle
                cameraSampleMpsas = sampledMpsas
                showCameraSampler = false
                scope.launch {
                    container.settingsRepository.setSqmCalibration(sqmOffset.toDouble(), sampledBortle)
                }
            }
        )
    }
}

@Composable
private fun ShutterStatBox(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
