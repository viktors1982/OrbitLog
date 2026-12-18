package com.orbitlog.cosmos.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.orbitlog.cosmos.BuildConfig
import com.orbitlog.cosmos.OrbitLogContainer
import com.orbitlog.cosmos.R
import com.orbitlog.cosmos.data.model.AppThemeMode
import com.orbitlog.cosmos.data.prefs.OrbitSettings
import com.orbitlog.cosmos.domain.AstronomyEphemerisEngine
import com.orbitlog.cosmos.domain.AuroraEngine
import com.orbitlog.cosmos.domain.ObservationExporter
import com.orbitlog.cosmos.domain.SatellitePassEngine
import com.orbitlog.cosmos.ui.labelRes
import com.orbitlog.cosmos.util.AppLanguage
import com.orbitlog.cosmos.util.AppLocaleManager
import com.orbitlog.cosmos.util.OrbitCardRenderer
import com.orbitlog.cosmos.util.OrbitFormatUtils
import com.orbitlog.cosmos.widget.OrbitLogGlanceWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private data class SitePreset(val label: String, val lat: Double, val lon: Double)

private val SITE_PRESETS = listOf(
    SitePreset("Riga, LV", 56.9496, 24.1052),
    SitePreset("Ķemeri, LV", 56.9170, 23.4890),
    SitePreset("Cēsis, LV", 57.3119, 25.2749),
    SitePreset("Liepāja, LV", 56.5047, 21.0108),
    SitePreset("Tromsø, NO", 69.6492, 18.9553),
    SitePreset("La Palma, ES", 28.7636, -17.8947)
)

@Composable
fun SettingsScreen(
    container: OrbitLogContainer,
    settings: OrbitSettings,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentLanguage by remember { mutableStateOf(AppLocaleManager.getCurrentLanguage(context)) }
    var latText by remember(settings.observerLatDeg) {
        mutableStateOf(String.format(Locale.US, "%.4f", settings.observerLatDeg))
    }
    var lonText by remember(settings.observerLonDeg) {
        mutableStateOf(String.format(Locale.US, "%.4f", settings.observerLonDeg))
    }
    var siteText by remember(settings.observerLabel) { mutableStateOf(settings.observerLabel) }

    val gpsFailedMsg = stringResource(R.string.settings_location_gps_failed)
    val locationInvalidMsg = stringResource(R.string.settings_location_invalid)
    val demoLoadedMsg = stringResource(R.string.settings_demo_loaded)
    val demoClearedMsg = stringResource(R.string.settings_demo_cleared)
    val loghubMissingMsg = stringResource(R.string.settings_loghub_missing)

    @SuppressLint("MissingPermission")
    fun readLastKnownGps() {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val loc = runCatching {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
                .mapNotNull { provider -> runCatching { lm?.getLastKnownLocation(provider) }.getOrNull() }
                .maxByOrNull { it.time }
        }.getOrNull()
        if (loc != null) {
            scope.launch {
                val label = "GPS (${String.format(Locale.US, "%.2f°, %.2f°", loc.latitude, loc.longitude)})"
                container.settingsRepository.setObserverLocation(loc.latitude, loc.longitude, label)
                OrbitLogGlanceWidget.refreshAll(context)
                onShowMessage(context.getString(R.string.settings_location_updated, label))
            }
        } else {
            onShowMessage(gpsFailedMsg)
        }
    }

    val gpsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) readLastKnownGps() else onShowMessage(gpsFailedMsg)
    }

    fun shareFile(file: File, mimeType: String) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, file.name))
        }.onFailure { err ->
            onShowMessage(err.message ?: "Share unavailable")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Theme & Astronomer Night-Vision Red Mode
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_theme_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = {
                                    scope.launch {
                                        container.settingsRepository.setThemeMode(mode)
                                        OrbitLogGlanceWidget.refreshAll(context)
                                    }
                                },
                                label = { Text(stringResource(mode.labelRes()), fontSize = 11.sp) }
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.settings_language_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = currentLanguage == lang,
                                onClick = {
                                    currentLanguage = lang
                                    AppLocaleManager.setLanguage(context, lang)
                                },
                                label = { Text(stringResource(lang.labelRes()), fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }
        }

        // Observer Coordinates & GPS
        item {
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
                            text = stringResource(R.string.settings_location_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(
                            onClick = {
                                val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                if (fine || coarse) {
                                    readLastKnownGps()
                                } else {
                                    gpsPermLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            }
                        ) {
                            Icon(Icons.Filled.LocationOn, null, Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.settings_location_gps), fontSize = 11.sp)
                        }
                    }

                    Text(
                        text = "${settings.observerLabel} · ${OrbitFormatUtils.formatCoords(settings.observerLatDeg, settings.observerLonDeg)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SITE_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = settings.observerLabel == preset.label,
                                onClick = {
                                    scope.launch {
                                        container.settingsRepository.setObserverLocation(preset.lat, preset.lon, preset.label)
                                        OrbitLogGlanceWidget.refreshAll(context)
                                        onShowMessage(context.getString(R.string.settings_location_updated, preset.label))
                                    }
                                },
                                label = { Text(preset.label, fontSize = 11.sp) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = latText,
                            onValueChange = { latText = it },
                            label = { Text(stringResource(R.string.settings_lat_label), fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = lonText,
                            onValueChange = { lonText = it },
                            label = { Text(stringResource(R.string.settings_lon_label), fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = siteText,
                            onValueChange = { siteText = it },
                            label = { Text(stringResource(R.string.settings_site_label), fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            val lat = latText.trim().replace(',', '.').toDoubleOrNull()
                            val lon = lonText.trim().replace(',', '.').toDoubleOrNull()
                            if (lat != null && lon != null && lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0) {
                                scope.launch {
                                    val cleanSite = siteText.trim().ifEmpty { settings.observerLabel }
                                    container.settingsRepository.setObserverLocation(lat, lon, cleanSite)
                                    OrbitLogGlanceWidget.refreshAll(context)
                                    onShowMessage(context.getString(R.string.settings_location_updated, cleanSite))
                                }
                            } else {
                                onShowMessage(locationInvalidMsg)
                            }
                        }) {
                            Text(stringResource(R.string.action_save), fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Offline-First & Opt-In Network Toggle
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_network_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.settings_network_toggle),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = settings.networkOptInEnabled,
                            onCheckedChange = { enabled ->
                                scope.launch { container.settingsRepository.setNetworkOptIn(enabled) }
                            }
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_network_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 1-Tap Astronomy Demo Mode
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Science, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.settings_demo_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                container.repository.loadDemoMode()
                                OrbitLogGlanceWidget.refreshAll(context)
                                onShowMessage(demoLoadedMsg)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.settings_demo_load), fontSize = 12.sp)
                    }
                    if (settings.demoModeActive) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    container.repository.clearDemoMode()
                                    OrbitLogGlanceWidget.refreshAll(context)
                                    onShowMessage(demoClearedMsg)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.settings_demo_clear), fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // 1080x1350 OLED Observatory Card PNG + Logbook Exports + LogHub Updater
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_export_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                val file = withContext(Dispatchers.Default) {
                                    val now = System.currentTimeMillis()
                                    val loc = settings.observerLocation
                                    val twilight = AstronomyEphemerisEngine.computeTwilightSummary(now, loc.latitudeDeg, loc.longitudeDeg)
                                    val moon = AstronomyEphemerisEngine.computeMoon(now, loc.latitudeDeg, loc.longitudeDeg)
                                    val kp = container.repository.db.spaceWeatherDao().getLatest()?.kpIndex ?: 2.3
                                    val aurora = AuroraEngine.evaluate(kp, loc.latitudeDeg, loc.longitudeDeg, twilight.currentSun.horizontal.altitudeDeg)
                                    val tles = container.repository.getAllTlesSnapshot()
                                    val iss = tles.firstOrNull { it.noradId == 25544 } ?: tles.firstOrNull()
                                    val nextPass = iss?.let {
                                        SatellitePassEngine.predictPasses(it, now, loc.latitudeDeg, loc.longitudeDeg, 72, 10.0, 5)
                                            .let { list -> list.firstOrNull { p -> p.isVisiblySunlit } ?: list.firstOrNull() }
                                    }
                                    val obs = container.repository.db.observationDao().getAllDesc()
                                    val messierCount = obs.map { it.targetId }
                                        .filter { id -> id.startsWith("M") && id.drop(1).toIntOrNull() in 1..110 }
                                        .distinct().size
                                    OrbitCardRenderer.renderToFile(
                                        context = context,
                                        location = loc,
                                        epochMillis = now,
                                        stars = container.repository.brightStars,
                                        constellations = container.repository.constellationLines,
                                        twilight = twilight,
                                        moon = moon,
                                        aurora = aurora,
                                        nextPass = nextPass,
                                        messierCount = messierCount,
                                        nightVisionRed = settings.themeMode == AppThemeMode.NIGHT_VISION_RED
                                    )
                                }
                                shareFile(file, "image/png")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Image, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_export_card), fontSize = 12.sp)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val f = withContext(Dispatchers.IO) {
                                        val obs = container.repository.db.observationDao().getAllDesc()
                                        val mCount = obs.map { it.targetId }.filter { it.startsWith("M") && it.drop(1).toIntOrNull() in 1..110 }.distinct().size
                                        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                        File(dir, "orbitlog_observations.json").apply {
                                            writeText(ObservationExporter.toJson(obs, mCount))
                                        }
                                    }
                                    shareFile(f, "application/json")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Share, null, Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("JSON", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val f = withContext(Dispatchers.IO) {
                                        val obs = container.repository.db.observationDao().getAllDesc()
                                        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                        File(dir, "orbitlog_observations.csv").apply {
                                            writeText(ObservationExporter.toCsv(obs))
                                        }
                                    }
                                    shareFile(f, "text/csv")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("CSV", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val f = withContext(Dispatchers.IO) {
                                        val obs = container.repository.db.observationDao().getAllDesc()
                                        val mCount = obs.map { it.targetId }.filter { it.startsWith("M") && it.drop(1).toIntOrNull() in 1..110 }.distinct().size
                                        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                        File(dir, "orbitlog_observations.md").apply {
                                            writeText(ObservationExporter.toMarkdown(obs, mCount))
                                        }
                                    }
                                    shareFile(f, "text/markdown")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("MD", fontSize = 11.sp)
                        }
                    }

                    // LogHub Suite Updater Trigger
                    OutlinedButton(
                        onClick = {
                            val hubIntent = Intent("com.loghub.suite.ACTION_CHECK_UPDATES").apply {
                                putExtra("extra_package_id", context.packageName)
                                putExtra("extra_auto_check", true)
                            }
                            val launched = runCatching {
                                if (hubIntent.resolveActivity(context.packageManager) != null) {
                                    context.startActivity(hubIntent)
                                    true
                                } else false
                            }.getOrDefault(false)
                            if (!launched) {
                                onShowMessage(loghubMissingMsg)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.SystemUpdate, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_updates_loghub), fontSize = 12.sp)
                    }

                    Text(
                        text = "OrbitLog v${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID}) · Log Suite #10",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}
