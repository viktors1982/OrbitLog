package com.orbitlog.cosmos.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orbitlog.cosmos.OrbitLogContainer
import com.orbitlog.cosmos.R
import com.orbitlog.cosmos.data.model.TleFreshness
import com.orbitlog.cosmos.data.prefs.OrbitSettings
import com.orbitlog.cosmos.domain.SatellitePass
import com.orbitlog.cosmos.domain.SatellitePassEngine
import com.orbitlog.cosmos.domain.TleParseResult
import com.orbitlog.cosmos.ui.components.PassPolarMiniCanvas
import com.orbitlog.cosmos.ui.theme.LocalNightVisionRed
import com.orbitlog.cosmos.ui.theme.OrbitColors
import com.orbitlog.cosmos.util.AppLocaleManager
import com.orbitlog.cosmos.util.OrbitFormatUtils
import com.orbitlog.cosmos.widget.OrbitLogGlanceWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun SatellitesScreen(
    container: OrbitLogContainer,
    settings: OrbitSettings,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val isLv = AppLocaleManager.isLatvianActive(context)
    val nightRed = LocalNightVisionRed.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        container.repository.ensureBundledTlesSeeded()
    }

    val tles by container.repository.observeTles()
        .collectAsStateWithLifecycle(initialValue = container.repository.bundledTles)

    var selectedNoradId by remember { mutableIntStateOf(25544) } // Default ISS (ZARYA)
    val selectedTle = remember(tles, selectedNoradId) {
        tles.firstOrNull { it.noradId == selectedNoradId } ?: tles.firstOrNull()
    }

    var passes by remember { mutableStateOf<List<SatellitePass>>(emptyList()) }
    var isRefreshing by remember { mutableStateOf(false) }
    var showPasteDialog by remember { mutableStateOf(false) }

    val nowMs = remember(selectedTle, passes) { System.currentTimeMillis() }

    LaunchedEffect(selectedTle, settings.observerLatDeg, settings.observerLonDeg) {
        val tle = selectedTle ?: return@LaunchedEffect
        passes = withContext(Dispatchers.Default) {
            SatellitePassEngine.predictPasses(
                tle = tle,
                startEpochMillis = System.currentTimeMillis(),
                observerLatDeg = settings.observerLatDeg,
                observerLonDeg = settings.observerLonDeg,
                windowHours = 72,
                minPeakElevationDeg = 10.0,
                maxPasses = 18
            )
        }
    }

    val netDisabledMsg = stringResource(R.string.passes_network_disabled)
    val tleInvalidMsg = stringResource(R.string.passes_tle_invalid)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Satellite selector chips + TLE Staleness Banner
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.SatelliteAlt, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.passes_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tles.forEach { tle ->
                            FilterChip(
                                selected = selectedTle?.noradId == tle.noradId,
                                onClick = { selectedNoradId = tle.noradId },
                                label = { Text(tle.name, fontSize = 11.sp) }
                            )
                        }
                    }

                    if (selectedTle != null) {
                        val ageDays = selectedTle.ageDaysAt(nowMs)
                        val freshness = selectedTle.freshnessAt(nowMs)
                        val freshnessLabel = when (freshness) {
                            TleFreshness.FRESH -> stringResource(R.string.passes_tle_fresh)
                            TleFreshness.AGING -> stringResource(R.string.passes_tle_aging)
                            TleFreshness.STALE -> stringResource(R.string.passes_tle_stale)
                        }
                        val freshnessColor = when {
                            nightRed -> OrbitColors.NightRedPrimary
                            freshness == TleFreshness.FRESH -> OrbitColors.AuroraEmerald
                            freshness == TleFreshness.AGING -> OrbitColors.SolarAmber
                            else -> OrbitColors.AlertCrimson
                        }

                        Text(
                            text = "$freshnessLabel (${String.format(Locale.US, "%.1fd", ageDays)})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = freshnessColor
                        )

                        Text(
                            text = String.format(
                                Locale.US,
                                "NORAD %d · %s %.1f min · %s %.2f° · Epoch %s",
                                selectedTle.noradId,
                                stringResource(R.string.passes_period),
                                selectedTle.orbitalPeriodMinutes,
                                stringResource(R.string.passes_inclination),
                                selectedTle.inclinationDeg,
                                OrbitFormatUtils.formatLocalDateTime(selectedTle.epochMillis)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = !isRefreshing,
                            onClick = {
                                if (!settings.networkOptInEnabled) {
                                    onShowMessage(netDisabledMsg)
                                    return@OutlinedButton
                                }
                                isRefreshing = true
                                scope.launch {
                                    val res = container.repository.refreshTlesFromCelesTrak()
                                    isRefreshing = false
                                    res.onSuccess { count ->
                                        runCatching { OrbitLogGlanceWidget.refreshAll(context) }
                                        onShowMessage(context.getString(R.string.passes_celestrak_updated, count))
                                    }.onFailure { err ->
                                        onShowMessage(context.getString(R.string.passes_network_failed, err.message ?: "error"))
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.CloudDownload, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(stringResource(R.string.passes_refresh_celestrak), fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { showPasteDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.ContentPaste, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(stringResource(R.string.passes_paste_tle), fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        if (passes.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Text(
                        text = stringResource(R.string.passes_none_found),
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(passes, key = { "${it.noradId}_${it.aosEpochMs}" }) { pass ->
                val highlightCol = when {
                    nightRed -> OrbitColors.NightRedPrimary
                    pass.isVisiblySunlit -> OrbitColors.SolarAmber
                    else -> MaterialTheme.colorScheme.outline
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(if (pass.isVisiblySunlit) 1.5.dp else 1.dp, highlightCol)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PassPolarMiniCanvas(
                            trackPoints = pass.trackPoints,
                            isSunlit = pass.isVisiblySunlit
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = OrbitFormatUtils.formatLocalDateTime(pass.aosEpochMs),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (pass.isVisiblySunlit) {
                                        Icon(
                                            Icons.Filled.WbSunny,
                                            null,
                                            Modifier.size(14.dp),
                                            tint = if (nightRed) OrbitColors.NightRedPrimary else OrbitColors.SolarAmber
                                        )
                                        Spacer(Modifier.width(3.dp))
                                    }
                                    Text(
                                        text = stringResource(
                                            if (pass.isVisiblySunlit) R.string.passes_visible_sunlit
                                            else R.string.passes_daylight_or_shadow
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (pass.isVisiblySunlit) {
                                            if (nightRed) OrbitColors.NightRedPrimary else OrbitColors.SolarAmber
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%s %.1f° (%s) · %s · %s %.0f km",
                                    stringResource(R.string.passes_max_el),
                                    pass.maxElevationDeg,
                                    OrbitFormatUtils.formatAzimuthCardinal(pass.maxAzimuthDeg, isLv),
                                    OrbitFormatUtils.formatDurationSeconds(pass.durationSeconds),
                                    stringResource(R.string.passes_range),
                                    pass.maxSlantRangeKm
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "${stringResource(R.string.passes_aos)} ${OrbitFormatUtils.formatLocalTimeHm(pass.aosEpochMs)} (${OrbitFormatUtils.formatAzimuthCardinal(pass.aosAzimuthDeg, isLv)}) → ${stringResource(R.string.passes_los)} ${OrbitFormatUtils.formatLocalTimeHm(pass.losEpochMs)} (${OrbitFormatUtils.formatAzimuthCardinal(pass.losAzimuthDeg, isLv)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPasteDialog) {
        var rawInput by remember { mutableStateOf("") }
        var errorText by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text(stringResource(R.string.passes_tle_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.passes_tle_dialog_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = rawInput,
                        onValueChange = {
                            rawInput = it
                            errorText = null
                        },
                        minLines = 4,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )
                    if (errorText != null) {
                        Text(
                            text = errorText!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        when (val res = container.repository.importManualTle(rawInput)) {
                            is TleParseResult.Valid -> {
                                selectedNoradId = res.tle.noradId
                                showPasteDialog = false
                                runCatching { OrbitLogGlanceWidget.refreshAll(context) }
                                onShowMessage(context.getString(R.string.passes_tle_imported, res.tle.name))
                            }
                            is TleParseResult.Invalid -> {
                                errorText = "$tleInvalidMsg: ${res.reason}"
                            }
                        }
                    }
                }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
