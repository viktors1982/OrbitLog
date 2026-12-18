package com.orbitlog.cosmos.domain

import com.orbitlog.cosmos.data.model.TleFreshness
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class ParsedTle(
    val name: String,
    val noradId: Int,
    val intlDesignator: String,
    val line1: String,
    val line2: String,
    val epochYear: Int,
    val epochDayOfYear: Double,
    val epochMillis: Long,
    val meanMotionDotRevPerDay2: Double,
    val inclinationDeg: Double,
    val raanDeg: Double,
    val eccentricity: Double,
    val argPerigeeDeg: Double,
    val meanAnomalyDeg: Double,
    val meanMotionRevPerDay: Double,
    val revNumber: Int
) {
    val orbitalPeriodMinutes: Double
        get() = if (meanMotionRevPerDay > 0.0) 1440.0 / meanMotionRevPerDay else 0.0

    fun ageDaysAt(nowMillis: Long): Double =
        abs(nowMillis - epochMillis) / 86_400_000.0

    fun freshnessAt(nowMillis: Long): TleFreshness {
        val age = ageDaysAt(nowMillis)
        return when {
            age < 7.0 -> TleFreshness.FRESH
            age <= 14.0 -> TleFreshness.AGING
            else -> TleFreshness.STALE
        }
    }
}

sealed class TleParseResult {
    data class Valid(val tle: ParsedTle) : TleParseResult()
    data class Invalid(val reason: String) : TleParseResult()
}

data class SatellitePosition(
    val epochMillis: Long,
    val elevationDeg: Double,
    val azimuthDeg: Double,
    val slantRangeKm: Double,
    val subSatLatDeg: Double,
    val subSatLonDeg: Double,
    val altitudeKm: Double,
    val isSunlit: Boolean
)

data class SatellitePass(
    val noradId: Int,
    val satelliteName: String,
    val aosEpochMs: Long,
    val aosAzimuthDeg: Double,
    val maxEpochMs: Long,
    val maxElevationDeg: Double,
    val maxAzimuthDeg: Double,
    val maxSlantRangeKm: Double,
    val losEpochMs: Long,
    val losAzimuthDeg: Double,
    val isSunlitAtMax: Boolean,
    val sunAltitudeAtMaxDeg: Double,
    val isVisiblySunlit: Boolean,
    val trackPoints: List<HorizontalCoords>
) {
    val durationSeconds: Long
        get() = ((losEpochMs - aosEpochMs) / 1000L).coerceAtLeast(0L)
}

/**
 * Pure-Kotlin NORAD TLE validator (strict Line 1 & Line 2 modulo-10 checksum verification)
 * and J2 secular orbital propagator (nodal precession, apsidal advance, Kepler solver,
 * TEME->ECEF->SEZ topocentric Alt/Az/Slant-Range, cylindrical Earth-shadow sunlight test,
 * and 72-hour pass predictor).
 */
object SatellitePassEngine {

    private const val DEG2RAD = PI / 180.0
    private const val RAD2DEG = 180.0 / PI
    private const val TWO_PI = 2.0 * PI
    private const val MU_EARTH_KM3_S2 = 398600.4418
    private const val R_EARTH_EQ_KM = 6378.137
    private const val J2 = 1.08262668e-3
    private const val WGS84_E2 = 0.00669437999014

    /**
     * Computes the official NORAD TLE modulo-10 checksum over the first 68 characters:
     * digits contribute their face value, '-' contributes 1, all other chars contribute 0.
     */
    fun computeChecksum(line: String): Int {
        if (line.length < 68) return -1
        var sum = 0
        for (i in 0 until 68) {
            val c = line[i]
            when {
                c in '0'..'9' -> sum += (c - '0')
                c == '-' -> sum += 1
            }
        }
        return sum % 10
    }

    fun verifyLineChecksum(line: String): Boolean {
        if (line.length < 69) return false
        val expectedChar = line[68]
        if (expectedChar !in '0'..'9') return false
        return computeChecksum(line) == (expectedChar - '0')
    }

    /**
     * Parses and strictly validates a single 2-line (or 3-line with name) NORAD TLE block.
     */
    fun parseSingleTle(name: String, rawLine1: String, rawLine2: String): TleParseResult {
        val l1 = rawLine1.trim()
        val l2 = rawLine2.trim()
        if (l1.length < 69 || l2.length < 69) {
            return TleParseResult.Invalid("TLE lines must be 69 characters long")
        }
        if (!l1.startsWith("1 ") || !l2.startsWith("2 ")) {
            return TleParseResult.Invalid("TLE must start with '1 ' and '2 '")
        }
        if (!verifyLineChecksum(l1)) {
            return TleParseResult.Invalid("Line 1 checksum mismatch")
        }
        if (!verifyLineChecksum(l2)) {
            return TleParseResult.Invalid("Line 2 checksum mismatch")
        }

        val norad1 = l1.substring(2, 7).trim().toIntOrNull()
            ?: return TleParseResult.Invalid("Invalid NORAD catalog ID on Line 1")
        val norad2 = l2.substring(2, 7).trim().toIntOrNull()
            ?: return TleParseResult.Invalid("Invalid NORAD catalog ID on Line 2")
        if (norad1 != norad2) {
            return TleParseResult.Invalid("NORAD ID mismatch between Line 1 ($norad1) and Line 2 ($norad2)")
        }

        val intl = l1.substring(9, 17).trim()
        val year2 = l1.substring(18, 20).trim().toIntOrNull()
            ?: return TleParseResult.Invalid("Invalid epoch year")
        val fullYear = if (year2 >= 57) 1900 + year2 else 2000 + year2
        val epochDay = l1.substring(20, 32).trim().toDoubleOrNull()
            ?: return TleParseResult.Invalid("Invalid epoch day")
        if (!epochDay.isFinite() || epochDay < 1.0 || epochDay > 367.0) {
            return TleParseResult.Invalid("Epoch day out of range: $epochDay")
        }

        val ndot = l1.substring(33, 43).trim().toDoubleOrNull() ?: 0.0
        val incl = l2.substring(8, 16).trim().toDoubleOrNull()
            ?: return TleParseResult.Invalid("Invalid inclination")
        val raan = l2.substring(17, 25).trim().toDoubleOrNull()
            ?: return TleParseResult.Invalid("Invalid RAAN")
        val eccStr = l2.substring(26, 33).replace(' ', '0')
        if (!eccStr.all { it in '0'..'9' }) {
            return TleParseResult.Invalid("Invalid eccentricity")
        }
        val ecc = ("0.$eccStr").toDoubleOrNull()
            ?: return TleParseResult.Invalid("Invalid eccentricity")
        val argP = l2.substring(34, 42).trim().toDoubleOrNull()
            ?: return TleParseResult.Invalid("Invalid argument of perigee")
        val ma = l2.substring(43, 51).trim().toDoubleOrNull()
            ?: return TleParseResult.Invalid("Invalid mean anomaly")
        val mm = l2.substring(52, 63).trim().toDoubleOrNull()
            ?: return TleParseResult.Invalid("Invalid mean motion")
        val rev = l2.substring(63, 68).trim().toIntOrNull() ?: 0

        if (!incl.isFinite() || incl < 0.0 || incl > 180.0 ||
            !ecc.isFinite() || ecc < 0.0 || ecc >= 0.99 ||
            !mm.isFinite() || mm <= 0.05 || mm > 20.0
        ) {
            return TleParseResult.Invalid("Orbital parameters out of physical bounds")
        }
        val nRadSecCheck = mm * TWO_PI / 86400.0
        val aKmCheck = (MU_EARTH_KM3_S2 / (nRadSecCheck * nRadSecCheck)).pow(1.0 / 3.0)
        val perigeeKm = aKmCheck * (1.0 - ecc)
        if (!perigeeKm.isFinite() || perigeeKm < 6420.0) {
            return TleParseResult.Invalid("Orbital perigee intersects Earth surface")
        }

        val jan1UtcMs = ZonedDateTime.of(fullYear, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC)
            .toInstant().toEpochMilli()
        val epochMillis = jan1UtcMs + ((epochDay - 1.0) * 86_400_000.0).toLong()

        val cleanName = name.trim().ifEmpty { "NORAD $norad1" }
        return TleParseResult.Valid(
            ParsedTle(
                name = cleanName,
                noradId = norad1,
                intlDesignator = intl,
                line1 = l1.substring(0, 69),
                line2 = l2.substring(0, 69),
                epochYear = fullYear,
                epochDayOfYear = epochDay,
                epochMillis = epochMillis,
                meanMotionDotRevPerDay2 = ndot,
                inclinationDeg = incl,
                raanDeg = raan,
                eccentricity = ecc,
                argPerigeeDeg = argP,
                meanAnomalyDeg = ma,
                meanMotionRevPerDay = mm,
                revNumber = rev
            )
        )
    }

    /**
     * Parses multi-satellite TLE text (2-line or 3-line format, such as CelesTrak GP feeds or bundled assets).
     */
    fun parseTleCatalog(rawText: String): List<ParsedTle> {
        val lines = rawText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toList()
        val result = mutableListOf<ParsedTle>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.startsWith("1 ") && i + 1 < lines.size && lines[i + 1].startsWith("2 ")) {
                val parsed = parseSingleTle("SAT", line, lines[i + 1])
                if (parsed is TleParseResult.Valid) result.add(parsed.tle)
                i += 2
            } else if (i + 2 < lines.size && lines[i + 1].startsWith("1 ") && lines[i + 2].startsWith("2 ")) {
                val parsed = parseSingleTle(line, lines[i + 1], lines[i + 2])
                if (parsed is TleParseResult.Valid) result.add(parsed.tle)
                i += 3
            } else {
                i += 1
            }
        }
        return result
    }

    /**
     * Propagates satellite to `epochMillis` using J2 secular perturbations + Kepler solver,
     * converts TEME -> ECEF -> Topocentric SEZ, and tests cylindrical Earth-shadow illumination.
     */
    fun propagate(
        tle: ParsedTle,
        epochMillis: Long,
        observerLatDeg: Double,
        observerLonDeg: Double
    ): SatellitePosition {
        val dtSec = (epochMillis - tle.epochMillis) / 1000.0
        val dtDays = dtSec / 86400.0

        // Mean motion in rad/s with first-derivative drag drift
        val n0RevDay = tle.meanMotionRevPerDay
        val nRevDay = (n0RevDay + 2.0 * tle.meanMotionDotRevPerDay2 * dtDays).coerceIn(0.05, 20.0)
        val nRadSec = nRevDay * TWO_PI / 86400.0

        val aKm = (MU_EARTH_KM3_S2 / (nRadSec * nRadSec)).pow(1.0 / 3.0)
        val e = tle.eccentricity.coerceIn(0.0, 0.95)
        val pKm = (aKm * (1.0 - e * e)).coerceAtLeast(R_EARTH_EQ_KM)
        val iRad = tle.inclinationDeg * DEG2RAD
        val cosI = cos(iRad)
        val sinI = sin(iRad)

        // J2 secular nodal precession and perigee advance (rad/s)
        val j2Factor = 1.5 * nRadSec * J2 * (R_EARTH_EQ_KM / pKm).pow(2)
        val raanDot = -j2Factor * cosI
        val argPDot = 0.5 * j2Factor * (5.0 * cosI * cosI - 1.0)
        val mDotJ2 = 0.5 * j2Factor * sqrt(1.0 - e * e) * (3.0 * cosI * cosI - 1.0)

        val raanRad = (tle.raanDeg * DEG2RAD + raanDot * dtSec) % TWO_PI
        val argPRad = (tle.argPerigeeDeg * DEG2RAD + argPDot * dtSec) % TWO_PI

        // Mean anomaly with secular drag + J2 drift
        val meanAnomRev = (tle.meanAnomalyDeg / 360.0) +
            n0RevDay * dtDays +
            tle.meanMotionDotRevPerDay2 * dtDays * dtDays +
            (mDotJ2 * dtSec) / TWO_PI
        var mRad = (meanAnomRev % 1.0) * TWO_PI
        if (mRad < 0.0) mRad += TWO_PI

        // Solve Kepler's equation E - e*sin(E) = M (robust up to high-eccentricity Molniya/HEO)
        var eccAnom = if (e > 0.8) PI else mRad + e * sin(mRad)
        for (iter in 0 until 25) {
            val denom = (1.0 - e * cos(eccAnom)).coerceAtLeast(1e-6)
            val delta = (eccAnom - e * sin(eccAnom) - mRad) / denom
            eccAnom -= delta
            if (abs(delta) < 1e-10) break
        }

        val cosE = cos(eccAnom)
        val sinE = sin(eccAnom)
        val rKm = aKm * (1.0 - e * cosE)
        val trueAnom = atan2(sqrt(1.0 - e * e) * sinE, cosE - e)
        val uRad = argPRad + trueAnom

        val cosO = cos(raanRad)
        val sinO = sin(raanRad)
        val cosU = cos(uRad)
        val sinU = sin(uRad)

        // Satellite position in TEME / ECI (km)
        val xEci = rKm * (cosO * cosU - sinO * sinU * cosI)
        val yEci = rKm * (sinO * cosU + cosO * sinU * cosI)
        val zEci = rKm * (sinU * sinI)

        // Rotate ECI -> ECEF via GMST
        val jd = AstronomyEphemerisEngine.epochMillisToJulianDate(epochMillis)
        val gmstRad = AstronomyEphemerisEngine.gmstDegrees(jd) * DEG2RAD
        val cosG = cos(gmstRad)
        val sinG = sin(gmstRad)

        val xEcef = xEci * cosG + yEci * sinG
        val yEcef = -xEci * sinG + yEci * cosG
        val zEcef = zEci

        // Sub-satellite point & WGS-84 ellipsoid-corrected altitude
        val subLonDeg = atan2(yEcef, xEcef) * RAD2DEG
        val subLatRad = atan2(zEcef, sqrt(xEcef * xEcef + yEcef * yEcef))
        val subLatDeg = subLatRad * RAD2DEG
        val cosSubLat = cos(subLatRad)
        val localEarthRadiusKm = R_EARTH_EQ_KM * sqrt((1.0 - WGS84_E2) / (1.0 - WGS84_E2 * cosSubLat * cosSubLat))
        val altKm = (rKm - localEarthRadiusKm).coerceAtLeast(0.0)

        // Observer WGS-84 ECEF position
        val latRad = observerLatDeg.coerceIn(-89.9999, 89.9999) * DEG2RAD
        val lonRad = observerLonDeg * DEG2RAD
        val sinLat = sin(latRad)
        val cosLat = cos(latRad)
        val sinLon = sin(lonRad)
        val cosLon = cos(lonRad)

        val nObs = R_EARTH_EQ_KM / sqrt(1.0 - WGS84_E2 * sinLat * sinLat)
        val xObs = nObs * cosLat * cosLon
        val yObs = nObs * cosLat * sinLon
        val zObs = nObs * (1.0 - WGS84_E2) * sinLat

        val rx = xEcef - xObs
        val ry = yEcef - yObs
        val rz = zEcef - zObs

        // Topocentric South-East-Zenith (SEZ)
        val south = sinLat * cosLon * rx + sinLat * sinLon * ry - cosLat * rz
        val east = -sinLon * rx + cosLon * ry
        val zenith = cosLat * cosLon * rx + cosLat * sinLon * ry + sinLat * rz

        val rangeKm = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(0.001)
        val elevationDeg = asin((zenith / rangeKm).coerceIn(-1.0, 1.0)) * RAD2DEG
        val azimuthDeg = AstronomyEphemerisEngine.normalizeDegrees(atan2(east, -south) * RAD2DEG)

        // Cylindrical Earth-shadow sunlight test in ECI
        val sunVec = AstronomyEphemerisEngine.sunEciUnitVector(jd)
        val proj = xEci * sunVec[0] + yEci * sunVec[1] + zEci * sunVec[2]
        val isSunlit = if (proj > 0.0) {
            true
        } else {
            val perpX = xEci - proj * sunVec[0]
            val perpY = yEci - proj * sunVec[1]
            val perpZ = zEci - proj * sunVec[2]
            val perpDist = sqrt(perpX * perpX + perpY * perpY + perpZ * perpZ)
            perpDist > R_EARTH_EQ_KM
        }

        return SatellitePosition(
            epochMillis = epochMillis,
            elevationDeg = elevationDeg,
            azimuthDeg = azimuthDeg,
            slantRangeKm = rangeKm,
            subSatLatDeg = subLatDeg,
            subSatLonDeg = subLonDeg,
            altitudeKm = altKm,
            isSunlit = isSunlit
        )
    }

    /**
     * Predicts satellite passes above `minPeakElevationDeg` over the next `windowHours` (default 72h).
     */
    fun predictPasses(
        tle: ParsedTle,
        startEpochMillis: Long,
        observerLatDeg: Double,
        observerLonDeg: Double,
        windowHours: Int = 72,
        minPeakElevationDeg: Double = 10.0,
        maxPasses: Int = 20
    ): List<SatellitePass> {
        val passes = mutableListOf<SatellitePass>()
        val endMs = startEpochMillis + windowHours.coerceIn(1, 168) * 3_600_000L
        val stepMs = 30_000L // 30s coarse step catches every LEO pass (typically 3-11 min duration)

        var t = startEpochMillis
        var prevPos = propagate(tle, t, observerLatDeg, observerLonDeg)
        var inPass = prevPos.elevationDeg > 0.0
        var aosMs = if (inPass) t else 0L
        var aosAz = if (inPass) prevPos.azimuthDeg else 0.0
        var bestPos = prevPos

        while (t < endMs && passes.size < maxPasses) {
            val nextT = (t + stepMs).coerceAtMost(endMs)
            val pos = propagate(tle, nextT, observerLatDeg, observerLonDeg)

            if (!inPass && pos.elevationDeg > 0.0) {
                // Crossing horizon upward -> refine AOS
                aosMs = refineHorizonCrossing(tle, t, nextT, observerLatDeg, observerLonDeg)
                val aosPos = propagate(tle, aosMs, observerLatDeg, observerLonDeg)
                aosAz = aosPos.azimuthDeg
                bestPos = pos
                inPass = true
            } else if (inPass) {
                if (pos.elevationDeg > bestPos.elevationDeg) {
                    bestPos = pos
                }
                if (pos.elevationDeg <= 0.0 || nextT >= endMs) {
                    // Crossing horizon downward -> refine LOS and peak
                    val losMs = if (pos.elevationDeg <= 0.0) {
                        refineHorizonCrossing(tle, t, nextT, observerLatDeg, observerLonDeg)
                    } else {
                        nextT
                    }
                    val losPos = propagate(tle, losMs, observerLatDeg, observerLonDeg)
                    val peakPos = refinePeakElevation(
                        tle,
                        (bestPos.epochMillis - stepMs).coerceAtLeast(aosMs),
                        (bestPos.epochMillis + stepMs).coerceAtMost(losMs),
                        observerLatDeg,
                        observerLonDeg
                    )

                    if (peakPos.elevationDeg >= minPeakElevationDeg && losMs > aosMs) {
                        val sunAtMax = AstronomyEphemerisEngine.computeSun(
                            peakPos.epochMillis,
                            observerLatDeg,
                            observerLonDeg
                        )
                        val isVisiblySunlit = peakPos.isSunlit && sunAtMax.horizontal.altitudeDeg < -6.0
                        val track = samplePassTrack(tle, aosMs, losMs, observerLatDeg, observerLonDeg)
                        passes.add(
                            SatellitePass(
                                noradId = tle.noradId,
                                satelliteName = tle.name,
                                aosEpochMs = aosMs,
                                aosAzimuthDeg = aosAz,
                                maxEpochMs = peakPos.epochMillis,
                                maxElevationDeg = peakPos.elevationDeg,
                                maxAzimuthDeg = peakPos.azimuthDeg,
                                maxSlantRangeKm = peakPos.slantRangeKm,
                                losEpochMs = losMs,
                                losAzimuthDeg = losPos.azimuthDeg,
                                isSunlitAtMax = peakPos.isSunlit,
                                sunAltitudeAtMaxDeg = sunAtMax.horizontal.altitudeDeg,
                                isVisiblySunlit = isVisiblySunlit,
                                trackPoints = track
                            )
                        )
                    }
                    inPass = false
                }
            }
            t = nextT
            prevPos = pos
        }
        return passes
    }

    private fun refineHorizonCrossing(
        tle: ParsedTle,
        t0: Long,
        t1: Long,
        lat: Double,
        lon: Double
    ): Long {
        var lo = t0
        var hi = t1
        val elLo = propagate(tle, lo, lat, lon).elevationDeg
        repeat(5) {
            val mid = (lo + hi) / 2L
            val elMid = propagate(tle, mid, lat, lon).elevationDeg
            if ((elLo >= 0.0 && elMid >= 0.0) || (elLo < 0.0 && elMid < 0.0)) {
                lo = mid
            } else {
                hi = mid
            }
        }
        return (lo + hi) / 2L
    }

    private fun refinePeakElevation(
        tle: ParsedTle,
        tStart: Long,
        tEnd: Long,
        lat: Double,
        lon: Double
    ): SatellitePosition {
        var best = propagate(tle, (tStart + tEnd) / 2L, lat, lon)
        val span = (tEnd - tStart).coerceAtLeast(2_000L)
        val samples = 12
        for (i in 0..samples) {
            val t = tStart + (span * i) / samples
            val p = propagate(tle, t, lat, lon)
            if (p.elevationDeg > best.elevationDeg) best = p
        }
        return best
    }

    private fun samplePassTrack(
        tle: ParsedTle,
        aosMs: Long,
        losMs: Long,
        lat: Double,
        lon: Double,
        points: Int = 15
    ): List<HorizontalCoords> {
        val span = (losMs - aosMs).coerceAtLeast(1_000L)
        return (0..points).map { i ->
            val t = aosMs + (span * i) / points
            val p = propagate(tle, t, lat, lon)
            HorizontalCoords(
                altitudeDeg = p.elevationDeg.coerceAtLeast(0.0),
                azimuthDeg = p.azimuthDeg
            )
        }
    }

    fun formatIsoEpoch(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis).toString()
}
