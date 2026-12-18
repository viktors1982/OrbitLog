package com.orbitlog.cosmos.data.repository

import android.content.Context
import com.orbitlog.cosmos.data.local.CachedTleEntity
import com.orbitlog.cosmos.data.local.ObservationEntity
import com.orbitlog.cosmos.data.local.OrbitLogDatabase
import com.orbitlog.cosmos.data.local.SpaceWeatherSnapshotEntity
import com.orbitlog.cosmos.data.model.BrightStar
import com.orbitlog.cosmos.data.model.ConstellationSegment
import com.orbitlog.cosmos.data.model.DeepSkyObject
import com.orbitlog.cosmos.data.model.ObserverLocation
import com.orbitlog.cosmos.data.network.OptInNetworkClient
import com.orbitlog.cosmos.data.prefs.OrbitSettingsRepository
import com.orbitlog.cosmos.domain.AuroraEngine
import com.orbitlog.cosmos.domain.CatalogParser
import com.orbitlog.cosmos.domain.OrbitDemoGenerator
import com.orbitlog.cosmos.domain.ParsedTle
import com.orbitlog.cosmos.domain.SatellitePassEngine
import com.orbitlog.cosmos.domain.TleParseResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class OrbitRepository(
    private val context: Context,
    val db: OrbitLogDatabase,
    private val settingsRepository: OrbitSettingsRepository
) {
    val brightStars: List<BrightStar> by lazy {
        runCatching {
            context.assets.open("bright_stars.tsv").use { CatalogParser.parseBrightStars(it) }
        }.getOrDefault(emptyList())
    }

    val deepSkyObjects: List<DeepSkyObject> by lazy {
        runCatching {
            context.assets.open("messier_dso.tsv").use { CatalogParser.parseDeepSkyObjects(it) }
        }.getOrDefault(emptyList())
    }

    val constellationLines: List<ConstellationSegment> by lazy {
        runCatching {
            context.assets.open("constellation_lines.tsv").use { CatalogParser.parseConstellationLines(it) }
        }.getOrDefault(emptyList())
    }

    val bundledTles: List<ParsedTle> by lazy {
        runCatching {
            val raw = context.assets.open("default_tles.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
            SatellitePassEngine.parseTleCatalog(raw)
        }.getOrDefault(emptyList())
    }

    fun observeObservations(): Flow<List<ObservationEntity>> = db.observationDao().observeAll()

    fun observeObservedMessierIds(): Flow<Set<String>> =
        db.observationDao().observeObservedMessierIds().map { list ->
            list.filter { id ->
                id.startsWith("M") && id.drop(1).toIntOrNull() in 1..110
            }.toSet()
        }

    fun observeTles(): Flow<List<ParsedTle>> =
        db.cachedTleDao().observeAll().map { entities ->
            if (entities.isEmpty()) {
                bundledTles
            } else {
                entities.mapNotNull { entity ->
                    when (val res = SatellitePassEngine.parseSingleTle(entity.name, entity.line1, entity.line2)) {
                        is TleParseResult.Valid -> res.tle
                        is TleParseResult.Invalid -> null
                    }
                }.ifEmpty { bundledTles }
            }
        }

    fun observeLatestSpaceWeather(): Flow<SpaceWeatherSnapshotEntity?> = db.spaceWeatherDao().observeLatest()

    suspend fun ensureBundledTlesSeeded() = withContext(Dispatchers.IO) {
        if (db.cachedTleDao().count() == 0 && bundledTles.isNotEmpty()) {
            val now = System.currentTimeMillis()
            db.cachedTleDao().upsertAll(
                bundledTles.map { tle ->
                    CachedTleEntity(
                        noradId = tle.noradId,
                        name = tle.name,
                        line1 = tle.line1,
                        line2 = tle.line2,
                        epochMillis = tle.epochMillis,
                        fetchedAtMs = now,
                        source = "BUNDLED"
                    )
                }
            )
        }
    }

    suspend fun getAllTlesSnapshot(): List<ParsedTle> = withContext(Dispatchers.IO) {
        ensureBundledTlesSeeded()
        val entities = db.cachedTleDao().getAll()
        entities.mapNotNull { e ->
            (SatellitePassEngine.parseSingleTle(e.name, e.line1, e.line2) as? TleParseResult.Valid)?.tle
        }.ifEmpty { bundledTles }
    }

    suspend fun addObservation(entity: ObservationEntity): Long = withContext(Dispatchers.IO) {
        db.observationDao().insert(entity)
    }

    suspend fun deleteObservation(id: Long) = withContext(Dispatchers.IO) {
        db.observationDao().deleteById(id)
    }

    suspend fun importManualTle(rawText: String): TleParseResult = withContext(Dispatchers.IO) {
        val lines = rawText.lineSequence().map { it.trimEnd() }.filter { it.isNotBlank() }.toList()
        val parsed = when {
            lines.size >= 3 && lines[1].startsWith("1 ") && lines[2].startsWith("2 ") ->
                SatellitePassEngine.parseSingleTle(lines[0], lines[1], lines[2])
            lines.size >= 2 && lines[0].startsWith("1 ") && lines[1].startsWith("2 ") ->
                SatellitePassEngine.parseSingleTle("CUSTOM SAT", lines[0], lines[1])
            else -> TleParseResult.Invalid("Expected 2 or 3 non-empty NORAD TLE lines")
        }
        if (parsed is TleParseResult.Valid) {
            val tle = parsed.tle
            db.cachedTleDao().upsert(
                CachedTleEntity(
                    noradId = tle.noradId,
                    name = tle.name,
                    line1 = tle.line1,
                    line2 = tle.line2,
                    epochMillis = tle.epochMillis,
                    fetchedAtMs = System.currentTimeMillis(),
                    source = "MANUAL"
                )
            )
        }
        parsed
    }

    suspend fun refreshTlesFromCelesTrak(): Result<Int> {
        val settings = settingsRepository.getSnapshot()
        val fetched = OptInNetworkClient.fetchCelesTrakTles(settings.networkOptInEnabled)
        return fetched.map { list ->
            val now = System.currentTimeMillis()
            withContext(Dispatchers.IO) {
                db.cachedTleDao().upsertAll(
                    list.map { tle ->
                        CachedTleEntity(
                            noradId = tle.noradId,
                            name = tle.name,
                            line1 = tle.line1,
                            line2 = tle.line2,
                            epochMillis = tle.epochMillis,
                            fetchedAtMs = now,
                            source = "CELESTRAK"
                        )
                    }
                )
            }
            list.size
        }
    }

    suspend fun refreshKpFromNoaa(): Result<Double> {
        val settings = settingsRepository.getSnapshot()
        val fetched = OptInNetworkClient.fetchNoaaSwpcKp(settings.networkOptInEnabled)
        return fetched.map { reading ->
            withContext(Dispatchers.IO) {
                db.spaceWeatherDao().insert(
                    SpaceWeatherSnapshotEntity(
                        timestampMs = System.currentTimeMillis(),
                        kpIndex = reading.kpIndex,
                        gScale = AuroraEngine.classifyGScale(reading.kpIndex).code,
                        source = "NOAA_SWPC",
                        isDemo = false
                    )
                )
            }
            reading.kpIndex
        }
    }

    suspend fun saveSimulatedKp(kpIndex: Double) = withContext(Dispatchers.IO) {
        val clamped = kpIndex.coerceIn(0.0, 9.0)
        db.spaceWeatherDao().insert(
            SpaceWeatherSnapshotEntity(
                timestampMs = System.currentTimeMillis(),
                kpIndex = clamped,
                gScale = AuroraEngine.classifyGScale(clamped).code,
                source = "SIMULATED",
                isDemo = false
            )
        )
    }

    suspend fun loadDemoMode() = withContext(Dispatchers.IO) {
        db.observationDao().deleteDemoEntries()
        db.spaceWeatherDao().deleteDemoSnapshots()
        val now = System.currentTimeMillis()
        db.observationDao().insertAll(OrbitDemoGenerator.generateDemoObservations(now))
        db.spaceWeatherDao().insert(OrbitDemoGenerator.generateDemoSpaceWeather(now))
        settingsRepository.setObserverLocation(
            latDeg = ObserverLocation.DEFAULT_LAT,
            lonDeg = ObserverLocation.DEFAULT_LON,
            label = ObserverLocation.DEFAULT_LABEL
        )
        settingsRepository.setDemoModeActive(true)
    }

    suspend fun clearDemoMode() = withContext(Dispatchers.IO) {
        db.observationDao().deleteDemoEntries()
        db.spaceWeatherDao().deleteDemoSnapshots()
        settingsRepository.setDemoModeActive(false)
    }
}
