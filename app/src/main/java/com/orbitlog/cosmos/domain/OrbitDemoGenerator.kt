package com.orbitlog.cosmos.domain

import com.orbitlog.cosmos.data.local.ObservationEntity
import com.orbitlog.cosmos.data.local.SpaceWeatherSnapshotEntity
import com.orbitlog.cosmos.data.model.ObserverLocation

/**
 * Generates realistic 1-Tap Astronomy Demo Mode data anchored at Riga (56.9496°N, 24.1052°E):
 * - 10 realistic clear-night observations (8 Messier Marathon targets + Jupiter & Saturn)
 * - Kp 6.3 G2 Moderate Baltic Aurora Storm snapshot so Aurora Oval & Sky Card shine immediately
 */
object OrbitDemoGenerator {

    const val DEMO_KP_INDEX = 6.3

    fun generateDemoObservations(nowMillis: Long = System.currentTimeMillis()): List<ObservationEntity> {
        val hour = 3_600_000L
        val day = 86_400_000L
        val lat = ObserverLocation.DEFAULT_LAT
        val lon = ObserverLocation.DEFAULT_LON

        return listOf(
            ObservationEntity(
                targetId = "M31",
                targetName = "Andromeda Galaxy",
                targetType = "GALAXY",
                timestampMs = nowMillis - 3 * hour,
                observerLatDeg = lat,
                observerLonDeg = lon,
                locationLabel = "Ķemeri Bog, LV (Riga)",
                bortleClass = 4,
                seeingRating = 4,
                transparencyRating = 5,
                opticEquipment = "10×50 Binoculars + 200mm f/5 Dob",
                notes = "Bright core + M32 & M110 clearly visible; dust lane hinted with averted vision.",
                isDemo = true
            ),
            ObservationEntity(
                targetId = "M42",
                targetName = "Great Orion Nebula",
                targetType = "NEBULA",
                timestampMs = nowMillis - 4 * hour,
                observerLatDeg = lat,
                observerLonDeg = lon,
                locationLabel = "Ķemeri Bog, LV (Riga)",
                bortleClass = 4,
                seeingRating = 5,
                transparencyRating = 5,
                opticEquipment = "200mm f/5 Dobsonian · 13mm Nagler",
                notes = "Trapezium A–D crisp, sweeping green-gray wings spanning full eyepiece.",
                isDemo = true
            ),
            ObservationEntity(
                targetId = "M45",
                targetName = "Pleiades (Seven Sisters)",
                targetType = "OPEN_CLUSTER",
                timestampMs = nowMillis - 5 * hour,
                observerLatDeg = lat,
                observerLonDeg = lon,
                locationLabel = "Riga, LV",
                bortleClass = 6,
                seeingRating = 4,
                transparencyRating = 4,
                opticEquipment = "72mm ED Refractor · 24mm",
                notes = "Jewel-like blue-white cluster; faint Merope nebulosity in 15s stacked frames.",
                isDemo = true
            ),
            ObservationEntity(
                targetId = "M1",
                targetName = "Crab Nebula",
                targetType = "SUPERNOVA_REMNANT",
                timestampMs = nowMillis - 1 * day - 2 * hour,
                observerLatDeg = lat,
                observerLonDeg = lon,
                locationLabel = "Ķemeri Bog, LV (Riga)",
                bortleClass = 4,
                seeingRating = 4,
                transparencyRating = 4,
                opticEquipment = "200mm f/5 Dobsonian · UHC filter",
                notes = "Distinct elongated mottled glow near Zeta Tauri.",
                isDemo = true
            ),
            ObservationEntity(
                targetId = "M13",
                targetName = "Great Hercules Cluster",
                targetType = "GLOBULAR_CLUSTER",
                timestampMs = nowMillis - 2 * day - 3 * hour,
                observerLatDeg = lat,
                observerLonDeg = lon,
                locationLabel = "Cēsis Dark Sky, LV",
                bortleClass = 3,
                seeingRating = 5,
                transparencyRating = 5,
                opticEquipment = "200mm f/5 Dobsonian · 9mm",
                notes = "Hundreds of pinpoint stars resolved right into core; propeller lane spotted.",
                isDemo = true
            ),
            ObservationEntity(
                targetId = "M57",
                targetName = "Ring Nebula",
                targetType = "PLANETARY_NEBULA",
                timestampMs = nowMillis - 3 * day - 1 * hour,
                observerLatDeg = lat,
                observerLonDeg = lon,
                locationLabel = "Cēsis Dark Sky, LV",
                bortleClass = 3,
                seeingRating = 4,
                transparencyRating = 5,
                opticEquipment = "200mm f/5 Dobsonian · O-III filter",
                notes = "Textbook smoke ring hanging cleanly between Sulafat and Sheliak.",
                isDemo = true
            ),
            ObservationEntity(
                targetId = "M27",
                targetName = "Dumbbell Nebula",
                targetType = "PLANETARY_NEBULA",
                timestampMs = nowMillis - 4 * day - 2 * hour,
                observerLatDeg = lat,
                observerLonDeg = lon,
                locationLabel = "Ķemeri Bog, LV (Riga)",
                bortleClass = 4,
                seeingRating = 4,
                transparencyRating = 4,
                opticEquipment = "130mm Reflector · 18mm",
                notes = "Clear hourglass / apple-core silhouette even without narrowband filter.",
                isDemo = true
            ),
            ObservationEntity(
                targetId = "M81",
                targetName = "Bode's Galaxy",
                targetType = "GALAXY",
                timestampMs = nowMillis - 5 * day - 4 * hour,
                observerLatDeg = lat,
                observerLonDeg = lon,
                locationLabel = "Cēsis Dark Sky, LV",
                bortleClass = 3,
                seeingRating = 4,
                transparencyRating = 5,
                opticEquipment = "72mm ED Refractor · 50mm guide",
                notes = "Paired beautifully with M82 Cigar Galaxy in the same wide-field eyepiece.",
                isDemo = true
            ),
            ObservationEntity(
                targetId = "JUPITER",
                targetName = "Jupiter & Galilean Moons",
                targetType = "PLANET",
                timestampMs = nowMillis - 2 * hour,
                observerLatDeg = lat,
                observerLonDeg = lon,
                locationLabel = "Riga, LV",
                bortleClass = 7,
                seeingRating = 5,
                transparencyRating = 4,
                opticEquipment = "150mm Maksutov · 10mm",
                notes = "NEB/SEB cloud belts sharp; Io shadow transit cleanly resolved.",
                isDemo = true
            ),
            ObservationEntity(
                targetId = "AURORA",
                targetName = "Baltic Aurora Borealis (Kp 6.3)",
                targetType = "AURORA",
                timestampMs = nowMillis - 1 * hour,
                observerLatDeg = lat,
                observerLonDeg = lon,
                locationLabel = "Vecāķi Beach, Riga, LV",
                bortleClass = 5,
                seeingRating = 4,
                transparencyRating = 5,
                opticEquipment = "Full Frame 24mm f/1.8 · 6s ISO 1600",
                notes = "Bright emerald arcs with magenta pillars dancing 35° above northern Baltic horizon!",
                isDemo = true
            )
        )
    }

    fun generateDemoSpaceWeather(nowMillis: Long = System.currentTimeMillis()): SpaceWeatherSnapshotEntity {
        return SpaceWeatherSnapshotEntity(
            timestampMs = nowMillis,
            kpIndex = DEMO_KP_INDEX,
            gScale = AuroraEngine.classifyGScale(DEMO_KP_INDEX).code,
            source = "DEMO",
            isDemo = true
        )
    }
}
