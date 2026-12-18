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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import com.orbitlog.cosmos.data.local.ObservationEntity
import com.orbitlog.cosmos.data.model.DeepSkyObject
import com.orbitlog.cosmos.data.model.DsoType
import com.orbitlog.cosmos.data.prefs.OrbitSettings
import com.orbitlog.cosmos.domain.AstronomyEphemerisEngine
import com.orbitlog.cosmos.ui.localizedName
import com.orbitlog.cosmos.ui.theme.LocalNightVisionRed
import com.orbitlog.cosmos.ui.theme.OrbitColors
import com.orbitlog.cosmos.util.AppLocaleManager
import com.orbitlog.cosmos.util.OrbitFormatUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun LogbookScreen(
    container: OrbitLogContainer,
    settings: OrbitSettings,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val isLv = AppLocaleManager.isLatvianActive(context)
    val nightRed = LocalNightVisionRed.current
    val scope = rememberCoroutineScope()

    val observations by container.repository.observeObservations()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val observedMessierIds by container.repository.observeObservedMessierIds()
        .collectAsStateWithLifecycle(initialValue = emptySet())

    var subTab by remember { mutableIntStateOf(0) } // 0 = Messier Marathon, 1 = Observation Logbook
    var query by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<DsoType?>(null) }
    var onlyAboveHorizon by remember { mutableStateOf(false) }

    var logDialogTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) } // (id, name, type)

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val nowJd = remember(nowMs / 60_000L) { AstronomyEphemerisEngine.epochMillisToJulianDate(nowMs) }
    val allDsos = container.repository.deepSkyObjects

    val enrichedDsos = remember(allDsos, settings.observerLatDeg, settings.observerLonDeg, nowJd) {
        allDsos.map { dso ->
            val hor = AstronomyEphemerisEngine.equatorialToHorizontal(
                dso.raDeg, dso.decDeg, settings.observerLatDeg, settings.observerLonDeg, nowJd, applyRefraction = true
            )
            dso to hor
        }
    }

    val filteredDsos = remember(enrichedDsos, query, selectedType, onlyAboveHorizon) {
        val q = query.trim().lowercase(Locale.ROOT)
        enrichedDsos.filter { (dso, hor) ->
            if (onlyAboveHorizon && hor.altitudeDeg <= 5.0) return@filter false
            if (selectedType != null && dso.type != selectedType) return@filter false
            if (q.isEmpty()) true else {
                dso.id.lowercase(Locale.ROOT).contains(q) ||
                    dso.commonNameEn.lowercase(Locale.ROOT).contains(q) ||
                    dso.commonNameLv.lowercase(Locale.ROOT).contains(q) ||
                    dso.constellation.lowercase(Locale.ROOT).contains(q)
            }
        }
    }

    val savedMsg = stringResource(R.string.log_saved)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    label = { Text(stringResource(R.string.logbook_tab_messier, observedMessierIds.size), fontWeight = FontWeight.SemiBold) },
                    leadingIcon = { Icon(Icons.Filled.Star, null, Modifier.size(16.dp)) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = subTab == 1,
                    onClick = { subTab = 1 },
                    label = { Text(stringResource(R.string.logbook_tab_entries, observations.size), fontWeight = FontWeight.SemiBold) },
                    leadingIcon = { Icon(Icons.Filled.Book, null, Modifier.size(16.dp)) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (subTab == 0) {
            // Messier Marathon Progress Header & Filters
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
                                text = "Messier Marathon: ${observedMessierIds.size} / 110",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = String.format(Locale.US, "%.0f%%", (observedMessierIds.size / 110.0) * 100.0),
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (observedMessierIds.size / 110f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text(stringResource(R.string.messier_search_hint), fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = onlyAboveHorizon,
                                onClick = { onlyAboveHorizon = !onlyAboveHorizon },
                                label = { Text(stringResource(R.string.messier_filter_up), fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = selectedType == null,
                                onClick = { selectedType = null },
                                label = { Text(stringResource(R.string.messier_filter_all), fontSize = 11.sp) }
                            )
                            DsoType.entries.forEach { t ->
                                FilterChip(
                                    selected = selectedType == t,
                                    onClick = { selectedType = if (selectedType == t) null else t },
                                    label = { Text(t.localizedName(isLv), fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            }

            items(filteredDsos, key = { it.first.id }) { (dso, hor) ->
                val isObserved = dso.id in observedMessierIds || observations.any { it.targetId == dso.id }
                val altColor = when {
                    nightRed -> OrbitColors.NightRedPrimary
                    hor.altitudeDeg >= 20.0 -> OrbitColors.AuroraEmerald
                    hor.altitudeDeg > 0.0 -> OrbitColors.SolarAmber
                    else -> OrbitColors.SlateMuted
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${dso.id} · ${if (isLv) dso.commonNameLv else dso.commonNameEn}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (isObserved) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = stringResource(R.string.messier_observed),
                                        tint = if (nightRed) OrbitColors.NightRedPrimary else OrbitColors.AuroraEmerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%s · %s · mag %.1f · %.1f'",
                                    dso.type.localizedName(isLv),
                                    dso.constellation,
                                    dso.mag,
                                    dso.sizeArcmin
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(
                                    R.string.sky_alt_az,
                                    OrbitFormatUtils.formatAltitude(hor.altitudeDeg),
                                    OrbitFormatUtils.formatAzimuthCardinal(hor.azimuthDeg, isLv)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = altColor
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                logDialogTarget = Triple(
                                    dso.id,
                                    if (isLv) dso.commonNameLv else dso.commonNameEn,
                                    dso.type.name
                                )
                            }
                        ) {
                            Text(stringResource(R.string.action_log), fontSize = 11.sp)
                        }
                    }
                }
            }
        } else {
            // OBSERVATION LOGBOOK TAB
            item {
                OutlinedButton(
                    onClick = { logDialogTarget = Triple("CUSTOM", "", "OBJECT") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Add, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.log_add_custom))
                }
            }

            if (observations.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Text(
                            text = stringResource(R.string.log_empty),
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(observations, key = { it.id }) { obs ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${obs.targetId} · ${obs.targetName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        scope.launch { container.repository.deleteObservation(obs.id) }
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete), modifier = Modifier.size(16.dp))
                                }
                            }
                            Text(
                                text = "${OrbitFormatUtils.formatLocalDateTime(obs.timestampMs)} · ${obs.locationLabel} · B${obs.bortleClass} · ${stringResource(R.string.log_seeing_short)} ${obs.seeingRating}/5 · ${stringResource(R.string.log_transp_short)} ${obs.transparencyRating}/5",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (obs.opticEquipment.isNotBlank()) {
                                Text(
                                    text = obs.opticEquipment,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (obs.notes.isNotBlank()) {
                                Text(
                                    text = obs.notes,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val pending = logDialogTarget
    if (pending != null) {
        var targetName by remember(pending) { mutableStateOf(pending.second) }
        var bortle by remember { mutableIntStateOf(settings.manualBortleClass) }
        var seeing by remember { mutableIntStateOf(4) }
        var transparency by remember { mutableIntStateOf(4) }
        var optics by remember { mutableStateOf("10×50 Binoculars") }
        var notes by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { logDialogTarget = null },
            title = { Text("${stringResource(R.string.log_dialog_title)} (${pending.first})") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = targetName,
                        onValueChange = { targetName = it },
                        label = { Text(stringResource(R.string.log_target_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(stringResource(R.string.log_bortle_label, bortle), style = MaterialTheme.typography.labelSmall)
                    Slider(value = bortle.toFloat(), onValueChange = { bortle = it.roundToInt() }, valueRange = 1f..9f, steps = 7)

                    Text(stringResource(R.string.log_seeing_label, seeing), style = MaterialTheme.typography.labelSmall)
                    Slider(value = seeing.toFloat(), onValueChange = { seeing = it.roundToInt() }, valueRange = 1f..5f, steps = 3)

                    Text(stringResource(R.string.log_transparency_label, transparency), style = MaterialTheme.typography.labelSmall)
                    Slider(value = transparency.toFloat(), onValueChange = { transparency = it.roundToInt() }, valueRange = 1f..5f, steps = 3)

                    OutlinedTextField(
                        value = optics,
                        onValueChange = { optics = it },
                        label = { Text(stringResource(R.string.log_optics_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(stringResource(R.string.log_notes_label)) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleanName = targetName.trim().ifEmpty { pending.first }
                    scope.launch {
                        container.repository.addObservation(
                            ObservationEntity(
                                targetId = pending.first,
                                targetName = cleanName,
                                targetType = pending.third,
                                timestampMs = System.currentTimeMillis(),
                                observerLatDeg = settings.observerLatDeg,
                                observerLonDeg = settings.observerLonDeg,
                                locationLabel = settings.observerLabel,
                                bortleClass = bortle,
                                seeingRating = seeing,
                                transparencyRating = transparency,
                                opticEquipment = optics.trim(),
                                notes = notes.trim(),
                                isDemo = false
                            )
                        )
                        logDialogTarget = null
                        onShowMessage(savedMsg)
                    }
                }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { logDialogTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
