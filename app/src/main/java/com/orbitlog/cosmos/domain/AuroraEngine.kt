package com.orbitlog.cosmos.domain

import com.orbitlog.cosmos.data.model.AuroraVisibilityTier
import com.orbitlog.cosmos.data.model.NoaaGScale
import org.json.JSONArray
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

data class AuroraForecast(
    val kpIndex: Double,
    val gScale: NoaaGScale,
    val observerGeoLatDeg: Double,
    val observerGeoLonDeg: Double,
    val geomagneticLatDeg: Double,
    val ovalEquatorwardBoundaryMlatDeg: Double,
    val degreesFromOval: Double,
    val visibilityTier: AuroraVisibilityTier,
    val isDarkEnoughNow: Boolean,
    val sunAltitudeDeg: Double,
    val minKpForHorizon: Double,
    val minKpForArcs: Double,
    val minKpForOverhead: Double
)

data class NoaaKpReading(
    val timeTagUtc: String,
    val kpIndex: Double
)

/**
 * Pure-Kotlin high-latitude & 57°N Baltic Geomagnetic Aurora Oval Engine.
 * - Uses modern IGRF-13 tilted dipole geomagnetic North Pole (80.65°N, -72.68°E)
 * - Models equatorward auroral oval boundary as a function of planetary Kp (0.0..9.0)
 * - Calibrated so Riga (56.95°N, 24.11°E -> ~54.75°N geomagnetic latitude) realistically maps:
 *     Kp < 5.0 -> Quiet
 *     Kp >= 5.0 -> Horizon Glow
 *     Kp >= 6.0 -> Active Arcs
 *     Kp >= 7.0 -> Overhead Corona
 * - Includes NOAA SWPC planetary K-index JSON parser.
 */
object AuroraEngine {

    private const val DEG2RAD = PI / 180.0
    private const val RAD2DEG = 180.0 / PI

    // IGRF-13 centered geomagnetic dipole North Pole
    private const val POLE_LAT_DEG = 80.65
    private const val POLE_LON_DEG = -72.68

    private const val OVAL_BASE_MLAT = 68.2
    private const val OVAL_SLOPE_PER_KP = 1.95
    private const val ARCS_MARGIN_DEG = 2.0
    private const val HORIZON_MARGIN_DEG = 4.5

    /**
     * Converts geographic (lat, lon) in degrees to geomagnetic dipole latitude in [-90, +90].
     */
    fun geomagneticLatitudeDeg(geoLatDeg: Double, geoLonDeg: Double): Double {
        val lat = geoLatDeg.coerceIn(-90.0, 90.0) * DEG2RAD
        val pLat = POLE_LAT_DEG * DEG2RAD
        val dLon = (geoLonDeg - POLE_LON_DEG) * DEG2RAD
        val sinMlat = (sin(lat) * sin(pLat) + cos(lat) * cos(pLat) * cos(dLon)).coerceIn(-1.0, 1.0)
        return asin(sinMlat) * RAD2DEG
    }

    /**
     * Equatorward geomagnetic latitude boundary of the active auroral oval for given Kp [0..9].
     */
    fun ovalBoundaryMlatDeg(kpIndex: Double): Double {
        val kp = kpIndex.coerceIn(0.0, 9.0)
        return (OVAL_BASE_MLAT - OVAL_SLOPE_PER_KP * kp).coerceIn(46.0, 68.5)
    }

    fun classifyGScale(kpIndex: Double): NoaaGScale = when {
        kpIndex < 5.0 -> NoaaGScale.G0
        kpIndex < 6.0 -> NoaaGScale.G1
        kpIndex < 7.0 -> NoaaGScale.G2
        kpIndex < 8.0 -> NoaaGScale.G3
        kpIndex < 9.0 -> NoaaGScale.G4
        else -> NoaaGScale.G5
    }

    fun evaluate(
        kpIndex: Double,
        geoLatDeg: Double,
        geoLonDeg: Double,
        sunAltitudeDeg: Double
    ): AuroraForecast {
        val kp = kpIndex.coerceIn(0.0, 9.0)
        val mlat = geomagneticLatitudeDeg(geoLatDeg, geoLonDeg)
        val absMlat = abs(mlat)
        val boundary = ovalBoundaryMlatDeg(kp)
        val delta = boundary - absMlat // <= 0 means inside/poleward of oval

        val tier = when {
            delta <= 0.0 -> AuroraVisibilityTier.OVERHEAD_CORONA
            delta <= ARCS_MARGIN_DEG -> AuroraVisibilityTier.ACTIVE_ARCS
            delta <= HORIZON_MARGIN_DEG -> AuroraVisibilityTier.HORIZON_GLOW
            else -> AuroraVisibilityTier.QUIET
        }

        // Minimum Kp thresholds for this observer's geomagnetic latitude
        val minKpOverhead = ((OVAL_BASE_MLAT - absMlat) / OVAL_SLOPE_PER_KP).coerceIn(0.0, 9.0)
        val minKpArcs = ((OVAL_BASE_MLAT - ARCS_MARGIN_DEG - absMlat) / OVAL_SLOPE_PER_KP).coerceIn(0.0, 9.0)
        val minKpHorizon = ((OVAL_BASE_MLAT - HORIZON_MARGIN_DEG - absMlat) / OVAL_SLOPE_PER_KP).coerceIn(0.0, 9.0)

        return AuroraForecast(
            kpIndex = kp,
            gScale = classifyGScale(kp),
            observerGeoLatDeg = geoLatDeg,
            observerGeoLonDeg = geoLonDeg,
            geomagneticLatDeg = mlat,
            ovalEquatorwardBoundaryMlatDeg = boundary,
            degreesFromOval = delta,
            visibilityTier = tier,
            isDarkEnoughNow = sunAltitudeDeg < -6.0,
            sunAltitudeDeg = sunAltitudeDeg,
            minKpForHorizon = minKpHorizon,
            minKpForArcs = minKpArcs,
            minKpForOverhead = minKpOverhead
        )
    }

    /**
     * Parses public NOAA SWPC planetary K-index JSON in either:
     * - Array-of-arrays format:
     *   `[ ["time_tag","Kp","a_running","station_count"], ["2026-12-18 18:00:00.000","4.33","32","8"] ]`
     * - Modern array-of-objects format:
     *   `[ {"time_tag":"2026-12-18T18:00:00","Kp":4.33,"a_running":32,"station_count":8} ]`
     * Returns the latest valid reading, or null if malformed/empty.
     */
    fun parseNoaaSwpcKpJson(rawJson: String): NoaaKpReading? {
        return runCatching {
            val root = JSONArray(rawJson)
            if (root.length() == 0) return null
            var latest: NoaaKpReading? = null
            for (i in 0 until root.length()) {
                val obj = root.optJSONObject(i)
                if (obj != null) {
                    val timeTag = obj.optString("time_tag").trim()
                    val kpRaw = when {
                        obj.has("Kp") && !obj.isNull("Kp") -> obj.opt("Kp")
                        obj.has("kp") && !obj.isNull("kp") -> obj.opt("kp")
                        obj.has("kp_index") && !obj.isNull("kp_index") -> obj.opt("kp_index")
                        else -> null
                    }
                    val kpVal = when (kpRaw) {
                        is Number -> kpRaw.toDouble()
                        is String -> kpRaw.trim().toDoubleOrNull()
                        else -> null
                    } ?: continue
                    if (kpVal.isFinite() && kpVal in 0.0..9.0 && timeTag.isNotEmpty()) {
                        latest = NoaaKpReading(timeTagUtc = timeTag, kpIndex = kpVal)
                    }
                    continue
                }
                val row = root.optJSONArray(i) ?: continue
                if (row.length() < 2) continue
                val timeTag = row.optString(0).trim()
                if (timeTag.equals("time_tag", ignoreCase = true)) continue
                val kpRaw = row.opt(1)
                val kpVal = when (kpRaw) {
                    is Number -> kpRaw.toDouble()
                    is String -> kpRaw.trim().toDoubleOrNull()
                    else -> null
                } ?: continue
                if (kpVal.isFinite() && kpVal in 0.0..9.0 && timeTag.isNotEmpty()) {
                    latest = NoaaKpReading(timeTagUtc = timeTag, kpIndex = kpVal)
                }
            }
            latest
        }.getOrNull()
    }
}
