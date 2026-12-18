package com.orbitlog.cosmos.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orbitlog.cosmos.OrbitLogContainer
import com.orbitlog.cosmos.R
import com.orbitlog.cosmos.data.model.PlanetVisibility
import com.orbitlog.cosmos.data.prefs.OrbitSettings
import com.orbitlog.cosmos.domain.AstronomyEphemerisEngine
import com.orbitlog.cosmos.domain.HorizontalCoords
import com.orbitlog.cosmos.domain.SatellitePassEngine
import com.orbitlog.cosmos.ui.components.SkyDomeCanvas
import com.orbitlog.cosmos.ui.localizedName
import com.orbitlog.cosmos.ui.theme.LocalNightVisionRed
import com.orbitlog.cosmos.ui.theme.OrbitColors
import com.orbitlog.cosmos.util.AppLocaleManager
import com.orbitlog.cosmos.util.OrbitFormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun SkyDomeScreen(
    container: OrbitLogContainer,
    settings: OrbitSettings,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val isLv = AppLocaleManager.isLatvianActive(context)
    val nightRed = LocalNightVisionRed.current

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var timeOffsetHours by remember { mutableFloatStateOf(0f) }
    var azimuthOffsetDeg by remember { mutableFloatStateOf(0f) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var showConstellations by remember { mutableStateOf(true) }
    var showMessier by remember { mutableStateOf(true) }
    var showPlanets by remember { mutableStateOf(true) }
    var showGrid by remember { mutableStateOf(true) }
    var compassEnabled by remember { mutableStateOf(false) }

    // Update live clock every 15s when not paused
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    val compassUnavailableMsg = stringResource(R.string.sky_compass_unavailable)
    DisposableEffect(compassEnabled) {
        if (!compassEnabled) return@DisposableEffect onDispose {}
        val sensorMgr = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotSensor = sensorMgr?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensorMgr == null || rotSensor == null) {
            compassEnabled = false
            onShowMessage(compassUnavailableMsg)
            return@DisposableEffect onDispose {}
        }
        val rotMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orient = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                // Remap axes when held upright toward the sky to avoid pitch gimbal-lock azimuth jumps
                val activeMatrix = if (abs(rotMatrix[8]) < 0.5f) {
                    SensorManager.remapCoordinateSystem(
                        rotMatrix,
                        SensorManager.AXIS_X,
                        SensorManager.AXIS_Z,
                        remappedMatrix
                    )
                    remappedMatrix
                } else {
                    rotMatrix
                }
                SensorManager.getOrientation(activeMatrix, orient)
                val az = ((Math.toDegrees(orient[0].toDouble()) + 360.0) % 360.0).toFloat()
                // Smooth low-pass interpolation to prevent jitter
                val diff = ((az - azimuthOffsetDeg + 540f) % 360f) - 180f
                azimuthOffsetDeg = (((azimuthOffsetDeg + diff * 0.18f) % 360f) + 360f) % 360f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorMgr.registerListener(listener, rotSensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sensorMgr.unregisterListener(listener) }
    }

    val effectiveTimeMs = nowMs + (timeOffsetHours * 3_600_000f).toLong()
    val location = settings.observerLocation

    val twilight = remember(effectiveTimeMs / 60_000L, location) {
        AstronomyEphemerisEngine.computeTwilightSummary(effectiveTimeMs, location.latitudeDeg, location.longitudeDeg)
    }
    val moon = remember(effectiveTimeMs / 60_000L, location) {
        AstronomyEphemerisEngine.computeMoon(effectiveTimeMs, location.latitudeDeg, location.longitudeDeg)
    }
    val planets = remember(effectiveTimeMs / 60_000L, location) {
        AstronomyEphemerisEngine.computePlanets(effectiveTimeMs, location.latitudeDeg, location.longitudeDeg)
    }

    val tles by container.repository.observeTles().collectAsStateWithLifecycle(initialValue = container.repository.bundledTles)
    val nextIssTrack by produceState(initialValue = emptyList<HorizontalCoords>(), tles, location, nowMs / 600_000L) {
        val iss = tles.firstOrNull { it.noradId == 25544 } ?: tles.firstOrNull()
        value = if (iss != null) {
            withContext(Dispatchers.Default) {
                SatellitePassEngine.predictPasses(iss, nowMs, location.latitudeDeg, location.longitudeDeg, windowHours = 24, maxPasses = 3)
                    .firstOrNull()?.trackPoints.orEmpty()
            }
        } else emptyList()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Sky Dome Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "${location.label} · ${twilight.currentSun.currentPhase.localizedName(isLv)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${OrbitFormatUtils.formatCoords(location.latitudeDeg, location.longitudeDeg)} · ${OrbitFormatUtils.formatLocalDateTime(effectiveTimeMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        FilterChip(
                            selected = compassEnabled,
                            onClick = { compassEnabled = !compassEnabled },
                            label = {
                                Text(
                                    text = stringResource(if (compassEnabled) R.string.sky_compass_on else R.string.sky_compass_off),
                                    fontSize = 11.sp
                                )
                            },
                            leadingIcon = { Icon(Icons.Filled.Explore, null, Modifier.size(15.dp)) }
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    SkyDomeCanvas(
                        epochMillis = effectiveTimeMs,
                        location = location,
                        stars = container.repository.brightStars,
                        constellations = container.repository.constellationLines,
                        dsos = container.repository.deepSkyObjects,
                        sun = twilight.currentSun,
                        moon = moon,
                        planets = planets,
                        satelliteTrack = nextIssTrack,
                        azimuthOffsetDeg = azimuthOffsetDeg,
                        zoomScale = zoomScale,
                        showConstellations = showConstellations,
                        showMessier = showMessier,
                        showPlanets = showPlanets,
                        showGrid = showGrid,
                        isLatvian = isLv,
                        onGestureChange = { dAz, zoom ->
                            if (!compassEnabled) {
                                // Positive pan.x / clockwise twist increases azimuthOffsetDeg so sky rotates with finger
                                azimuthOffsetDeg = (((azimuthOffsetDeg + dAz) % 360f) + 360f) % 360f
                            }
                            zoomScale = (zoomScale * zoom).coerceIn(1.0f, 2.8f)
                        }
                    )

                    Spacer(Modifier.height(6.dp))

                    // Layer Toggle Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = showConstellations,
                            onClick = { showConstellations = !showConstellations },
                            label = { Text(stringResource(R.string.sky_layer_constellations), fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = showMessier,
                            onClick = { showMessier = !showMessier },
                            label = { Text(stringResource(R.string.sky_layer_dso), fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = showPlanets,
                            onClick = { showPlanets = !showPlanets },
                            label = { Text(stringResource(R.string.sky_layer_planets), fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = showGrid,
                            onClick = { showGrid = !showGrid },
                            label = { Text(stringResource(R.string.sky_layer_grid), fontSize = 11.sp) }
                        )
                        if (zoomScale > 1.05f || (azimuthOffsetDeg > 1f && azimuthOffsetDeg < 359f)) {
                            AssistChip(
                                onClick = {
                                    zoomScale = 1f
                                    azimuthOffsetDeg = 0f
                                },
                                label = { Text("1x N↑", fontSize = 11.sp) }
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    // ±24h Time-Scrub Slider
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Schedule, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.sky_time_offset, OrbitFormatUtils.formatHoursOffset(timeOffsetHours, isLv)),
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        if (kotlin.math.abs(timeOffsetHours) >= 0.05f) {
                            TextButton(onClick = { timeOffsetHours = 0f }) {
                                Text(stringResource(R.string.action_now), fontSize = 12.sp)
                            }
                        }
                    }
                    Slider(
                        value = timeOffsetHours,
                        onValueChange = { timeOffsetHours = it },
                        valueRange = -24f..24f
                    )
                }
            }
        }

        // Tonight's Ephemeris & Twilight Windows (with 57°N White Nights Banner!)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.sky_ephemeris_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    val darkBannerTitle = when {
                        twilight.isMidnightSun -> stringResource(R.string.sky_midnight_sun)
                        twilight.isWhiteNight -> stringResource(R.string.sky_white_nights)
                        twilight.isPolarNight -> stringResource(R.string.sky_polar_night)
                        else -> "${stringResource(R.string.sky_true_dark)}: ${OrbitFormatUtils.formatDurationMinutes(twilight.trueDarkSkyDurationMinutes)}"
                    }
                    val bannerCol = when {
                        nightRed -> OrbitColors.NightRedPrimary
                        twilight.isMidnightSun || twilight.isWhiteNight -> OrbitColors.SolarAmber
                        else -> OrbitColors.AuroraEmerald
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (twilight.isWhiteNight || twilight.isMidnightSun) {
                            Icon(Icons.Filled.Warning, null, Modifier.size(18.dp), tint = bannerCol)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = darkBannerTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = bannerCol
                        )
                    }

                    Text(
                        text = stringResource(
                            R.string.sky_min_sun_alt,
                            String.format(Locale.US, "%.1f°", twilight.minSunAltitudeDeg)
                        ) + " · Sun " + OrbitFormatUtils.formatAltitude(twilight.currentSun.horizontal.altitudeDeg),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TwilightColumn(
                            title = stringResource(R.string.sky_civil_twilight),
                            start = OrbitFormatUtils.formatLocalTimeHm(twilight.civilTwilight.startEpochMs),
                            end = OrbitFormatUtils.formatLocalTimeHm(twilight.civilTwilight.endEpochMs)
                        )
                        TwilightColumn(
                            title = stringResource(R.string.sky_nautical_twilight),
                            start = OrbitFormatUtils.formatLocalTimeHm(twilight.nauticalTwilight.startEpochMs),
                            end = OrbitFormatUtils.formatLocalTimeHm(twilight.nauticalTwilight.endEpochMs)
                        )
                        TwilightColumn(
                            title = stringResource(R.string.sky_astro_twilight),
                            start = OrbitFormatUtils.formatLocalTimeHm(twilight.astroTwilight.startEpochMs),
                            end = OrbitFormatUtils.formatLocalTimeHm(twilight.astroTwilight.endEpochMs)
                        )
                    }
                }
            }
        }

        // Moon Ephemeris Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.NightsStay, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${stringResource(R.string.sky_moon_title)} · ${moon.phaseName.localizedName(isLv)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = String.format(
                                Locale.US,
                                "%d%% · Age %.1fd · %s",
                                moon.illuminationPct.roundToInt(),
                                moon.lunarAgeDays,
                                stringResource(
                                    R.string.sky_alt_az,
                                    OrbitFormatUtils.formatAltitude(moon.horizontal.altitudeDeg),
                                    OrbitFormatUtils.formatAzimuthCardinal(moon.horizontal.azimuthDeg, isLv)
                                )
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = stringResource(R.string.sky_moon_interference, moon.interference.localizedName(isLv)),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Major Planets Live Table
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Public, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.sky_planets_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    planets.forEach { p ->
                        val visColor = when {
                            nightRed -> OrbitColors.NightRedBright
                            p.visibility == PlanetVisibility.PROMINENT -> OrbitColors.AuroraEmerald
                            p.visibility == PlanetVisibility.VISIBLE -> OrbitColors.StarlightIndigo
                            p.visibility == PlanetVisibility.LOW_HORIZON -> OrbitColors.SolarAmber
                            else -> OrbitColors.SlateMuted
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${p.planet.symbol} ${if (isLv) p.planet.nameLv else p.planet.nameEn}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "Alt %+.1f° · Az %.0f° · Elong %.0f° · %.2f AU",
                                        p.horizontal.altitudeDeg,
                                        p.horizontal.azimuthDeg,
                                        p.elongationDeg,
                                        p.distanceAu
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Text(
                                text = p.visibility.localizedName(isLv),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = visColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TwilightColumn(title: String, start: String, end: String) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "$start – $end",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
    }
}
