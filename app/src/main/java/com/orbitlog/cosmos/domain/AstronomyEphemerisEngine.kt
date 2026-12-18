package com.orbitlog.cosmos.domain

import com.orbitlog.cosmos.data.model.MoonInterference
import com.orbitlog.cosmos.data.model.MoonPhaseName
import com.orbitlog.cosmos.data.model.PlanetId
import com.orbitlog.cosmos.data.model.PlanetVisibility
import com.orbitlog.cosmos.data.model.SkyDarknessPhase
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class EquatorialCoords(
    val raDeg: Double,
    val decDeg: Double
)

data class HorizontalCoords(
    val altitudeDeg: Double,
    val azimuthDeg: Double
)

data class SunEphemeris(
    val equatorial: EquatorialCoords,
    val horizontal: HorizontalCoords,
    val apparentLongitudeDeg: Double,
    val currentPhase: SkyDarknessPhase
)

data class TwilightWindow(
    val startEpochMs: Long?,
    val endEpochMs: Long?
)

data class TwilightSummary(
    val currentSun: SunEphemeris,
    val sunsetMs: Long?,
    val sunriseMs: Long?,
    val civilTwilight: TwilightWindow,
    val nauticalTwilight: TwilightWindow,
    val astroTwilight: TwilightWindow,
    val minSunAltitudeDeg: Double,
    val maxSunAltitudeDeg: Double,
    val trueDarkSkyDurationMinutes: Int,
    val nauticalDarkDurationMinutes: Int,
    val isWhiteNight: Boolean,
    val isMidnightSun: Boolean,
    val isPolarNight: Boolean
)

data class MoonEphemeris(
    val equatorial: EquatorialCoords,
    val horizontal: HorizontalCoords,
    val illuminationPct: Double,
    val lunarAgeDays: Double,
    val phaseName: MoonPhaseName,
    val isWaxing: Boolean,
    val interference: MoonInterference
)

data class PlanetEphemeris(
    val planet: PlanetId,
    val equatorial: EquatorialCoords,
    val horizontal: HorizontalCoords,
    val distanceAu: Double,
    val elongationDeg: Double,
    val approxMagnitude: Double,
    val visibility: PlanetVisibility
)

/**
 * Pure-Kotlin Meeus & JPL Standish astronomical ephemeris engine.
 * - Julian Date (JD), GMST, Local Sidereal Time (LST)
 * - Singularity-free Equatorial (RA, Dec) -> Horizontal (Alt, Az) with Bennett refraction
 * - Solar position + Civil (-6°), Nautical (-12°), Astronomical (-18°) Twilight Windows
 *   with exact handling of 57°N Baltic White Nights, Midnight Sun, and Polar Night
 * - Lunar position, illumination %, lunar age, waxing/waning phase, and sky interference
 * - Major Planets (Mercury..Neptune) J2000 Keplerian elements + heliocentric->geocentric transform
 */
object AstronomyEphemerisEngine {

    private const val DEG2RAD = PI / 180.0
    private const val RAD2DEG = 180.0 / PI
    private const val SYNODIC_MONTH_DAYS = 29.53058867
    private const val MS_PER_DAY = 86_400_000.0
    private const val J2000_JD = 2451545.0
    private const val UNIX_EPOCH_JD = 2440587.5

    fun normalizeDegrees(deg: Double): Double {
        val m = deg % 360.0
        return if (m < 0.0) m + 360.0 else m
    }

    fun epochMillisToJulianDate(epochMillis: Long): Double =
        UNIX_EPOCH_JD + epochMillis / MS_PER_DAY

    fun julianCenturiesJ2000(jd: Double): Double =
        (jd - J2000_JD) / 36525.0

    /**
     * Greenwich Mean Sidereal Time in degrees [0, 360) — Meeus Eq. 12.4.
     */
    fun gmstDegrees(jd: Double): Double {
        val t = julianCenturiesJ2000(jd)
        val gmst = 280.46061837 +
            360.98564736629 * (jd - J2000_JD) +
            0.000387933 * t * t -
            (t * t * t) / 38710000.0
        return normalizeDegrees(gmst)
    }

    /**
     * Local Sidereal Time in degrees [0, 360) for observer east longitude.
     */
    fun lstDegrees(jd: Double, longitudeDeg: Double): Double =
        normalizeDegrees(gmstDegrees(jd) + longitudeDeg)

    /**
     * Mean obliquity of the ecliptic in degrees (Meeus Ch. 22).
     */
    fun obliquityDeg(jd: Double): Double {
        val t = julianCenturiesJ2000(jd)
        return 23.4392911 - 0.013004167 * t - 1.6389e-7 * t * t + 5.036e-7 * t * t * t
    }

    /**
     * Bennett atmospheric refraction correction in degrees (for objects near/above horizon).
     */
    fun atmosphericRefractionDeg(trueAltitudeDeg: Double): Double {
        if (trueAltitudeDeg < -1.5) return 0.0
        val h = trueAltitudeDeg.coerceAtLeast(-0.5)
        val rArcmin = 1.02 / tan((h + 10.3 / (h + 5.11)) * DEG2RAD)
        val deg = (rArcmin / 60.0).coerceAtLeast(0.0)
        return if (trueAltitudeDeg < -0.5) {
            // Smooth taper between -0.5° and -1.5°
            deg * (trueAltitudeDeg + 1.5)
        } else {
            deg
        }
    }

    /**
     * Singularity-free Equatorial (RA, Dec) -> Horizontal (Alt, Az) transform.
     * Azimuth: 0° = North, 90° = East, 180° = South, 270° = West.
     */
    fun equatorialToHorizontal(
        raDeg: Double,
        decDeg: Double,
        latitudeDeg: Double,
        longitudeDeg: Double,
        jd: Double,
        applyRefraction: Boolean = true
    ): HorizontalCoords {
        val lst = lstDegrees(jd, longitudeDeg)
        val haRad = normalizeDegrees(lst - raDeg) * DEG2RAD
        val latRad = latitudeDeg.coerceIn(-89.9999, 89.9999) * DEG2RAD
        val decRad = decDeg.coerceIn(-90.0, 90.0) * DEG2RAD

        val sinAlt = (sin(latRad) * sin(decRad) + cos(latRad) * cos(decRad) * cos(haRad)).coerceIn(-1.0, 1.0)
        val trueAltDeg = asin(sinAlt) * RAD2DEG

        val azY = -cos(decRad) * sin(haRad)
        val azX = sin(decRad) * cos(latRad) - cos(decRad) * sin(latRad) * cos(haRad)
        val azDeg = normalizeDegrees(atan2(azY, azX) * RAD2DEG)

        val apparentAlt = if (applyRefraction) trueAltDeg + atmosphericRefractionDeg(trueAltDeg) else trueAltDeg
        return HorizontalCoords(
            altitudeDeg = apparentAlt.coerceIn(-90.0, 90.0),
            azimuthDeg = azDeg
        )
    }

    /**
     * Ecliptic (lambda, beta) -> Equatorial (RA, Dec) in degrees.
     */
    fun eclipticToEquatorial(lonDeg: Double, latDeg: Double, obliquityDeg: Double): EquatorialCoords {
        val l = lonDeg * DEG2RAD
        val b = latDeg * DEG2RAD
        val e = obliquityDeg * DEG2RAD

        val sinDec = (sin(b) * cos(e) + cos(b) * sin(e) * sin(l)).coerceIn(-1.0, 1.0)
        val dec = asin(sinDec) * RAD2DEG
        val y = sin(l) * cos(e) - tan(b) * sin(e)
        val x = cos(l)
        val ra = normalizeDegrees(atan2(y, x) * RAD2DEG)
        return EquatorialCoords(raDeg = ra, decDeg = dec)
    }

    /**
     * Computes Sun equatorial & horizontal coordinates and current darkness phase (Meeus Ch. 25).
     * Darkness phase is classified using geometric (unrefracted) altitude because standard
     * sunset (-0.833°) and twilight (-6°, -12°, -18°) thresholds already account for refraction
     * and solar semidiameter — ensuring exact agreement with [computeTwilightSummary].
     */
    fun computeSun(epochMillis: Long, latitudeDeg: Double, longitudeDeg: Double): SunEphemeris {
        val jd = epochMillisToJulianDate(epochMillis)
        val (eq, appLon) = computeSunEquatorialAndLon(jd)
        val geometricHor = equatorialToHorizontal(eq.raDeg, eq.decDeg, latitudeDeg, longitudeDeg, jd, applyRefraction = false)
        val apparentAlt = (geometricHor.altitudeDeg + atmosphericRefractionDeg(geometricHor.altitudeDeg)).coerceIn(-90.0, 90.0)
        val hor = HorizontalCoords(altitudeDeg = apparentAlt, azimuthDeg = geometricHor.azimuthDeg)
        val phase = classifySkyDarkness(geometricHor.altitudeDeg)
        return SunEphemeris(
            equatorial = eq,
            horizontal = hor,
            apparentLongitudeDeg = appLon,
            currentPhase = phase
        )
    }

    fun classifySkyDarkness(sunAltDeg: Double): SkyDarknessPhase = when {
        sunAltDeg >= -0.833 -> SkyDarknessPhase.DAYLIGHT
        sunAltDeg >= -6.0 -> SkyDarknessPhase.CIVIL_TWILIGHT
        sunAltDeg >= -12.0 -> SkyDarknessPhase.NAUTICAL_TWILIGHT
        sunAltDeg >= -18.0 -> SkyDarknessPhase.ASTRONOMICAL_TWILIGHT
        else -> SkyDarknessPhase.ASTRONOMICAL_DARK
    }

    /**
     * Sun unit vector in ECI/equatorial Cartesian frame (used for satellite Earth-shadow test).
     */
    fun sunEciUnitVector(jd: Double): DoubleArray {
        val (eq, _) = computeSunEquatorialAndLon(jd)
        val ra = eq.raDeg * DEG2RAD
        val dec = eq.decDeg * DEG2RAD
        return doubleArrayOf(
            cos(dec) * cos(ra),
            cos(dec) * sin(ra),
            sin(dec)
        )
    }

    private fun computeSunEquatorialAndLon(jd: Double): Pair<EquatorialCoords, Double> {
        val t = julianCenturiesJ2000(jd)
        val l0 = normalizeDegrees(280.46646 + 36000.76983 * t + 0.0003032 * t * t)
        val m = normalizeDegrees(357.52911 + 35999.05029 * t - 0.0001537 * t * t)
        val mRad = m * DEG2RAD
        val c = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(mRad) +
            (0.019993 - 0.000101 * t) * sin(2.0 * mRad) +
            0.000289 * sin(3.0 * mRad)
        val trueLon = l0 + c
        val omega = (125.04 - 1934.136 * t) * DEG2RAD
        val appLon = normalizeDegrees(trueLon - 0.00569 - 0.00478 * sin(omega))
        val eps = obliquityDeg(jd) + 0.00256 * cos(omega)
        val eq = eclipticToEquatorial(appLon, 0.0, eps)
        return eq to appLon
    }

    /**
     * Computes tonight's complete twilight windows (-0.833°, -6°, -12°, -18°), true dark-sky
     * duration, and gracefully detects high-latitude Baltic White Nights / Midnight Sun / Polar Night.
     *
     * Centers the 24-hour scan around the upcoming (or currently active) local solar midnight.
     */
    fun computeTwilightSummary(
        epochMillis: Long,
        latitudeDeg: Double,
        longitudeDeg: Double
    ): TwilightSummary {
        val currentSun = computeSun(epochMillis, latitudeDeg, longitudeDeg)

        // Approximate local solar midnight nearest to the night of `epochMillis`
        val lonOffsetMs = (longitudeDeg / 15.0 * 3_600_000.0).toLong()
        val localSolarTimeMs = epochMillis + lonOffsetMs
        val localDayStartMs = floor(localSolarTimeMs.toDouble() / MS_PER_DAY).toLong() * MS_PER_DAY.toLong()
        val localHour = (localSolarTimeMs - localDayStartMs) / 3_600_000.0
        // If local solar time >= 12:00 (afternoon/evening), center on upcoming midnight; else on midnight just passed
        val midnightLocalSolarMs = if (localHour >= 12.0) localDayStartMs + 86_400_000L else localDayStartMs
        val centerUtcMs = midnightLocalSolarMs - lonOffsetMs

        val scanStartMs = centerUtcMs - 12 * 3_600_000L
        val stepMs = 5 * 60_000L // 5-minute steps -> 288 samples over 24 hours
        val steps = 288

        var minAlt = 90.0
        var maxAlt = -90.0
        var darkAstroMinutes = 0
        var darkNauticalMinutes = 0

        var sunsetMs: Long? = null
        var sunriseMs: Long? = null
        var civilStart: Long? = null
        var civilEnd: Long? = null
        var nauticalStart: Long? = null
        var nauticalEnd: Long? = null
        var astroStart: Long? = null
        var astroEnd: Long? = null

        var prevT = scanStartMs
        var prevAlt = sunAltitudeAt(prevT, latitudeDeg, longitudeDeg)
        minAlt = minOf(minAlt, prevAlt)
        maxAlt = maxOf(maxAlt, prevAlt)

        for (i in 1..steps) {
            val t = scanStartMs + i * stepMs
            val alt = sunAltitudeAt(t, latitudeDeg, longitudeDeg)
            val midAlt = 0.5 * (prevAlt + alt)
            if (alt < minAlt) minAlt = alt
            if (alt > maxAlt) maxAlt = alt

            if (midAlt < -18.0) darkAstroMinutes += 5
            if (midAlt < -12.0) darkNauticalMinutes += 5

            // Refine threshold crossings by bisection (~10 sec accuracy)
            if (prevAlt >= -0.833 && alt < -0.833 && sunsetMs == null) {
                sunsetMs = bisectSunThreshold(prevT, t, -0.833, latitudeDeg, longitudeDeg)
            }
            if (prevAlt < -0.833 && alt >= -0.833 && sunriseMs == null) {
                sunriseMs = bisectSunThreshold(prevT, t, -0.833, latitudeDeg, longitudeDeg)
            }
            if (prevAlt >= -6.0 && alt < -6.0 && civilStart == null) {
                civilStart = bisectSunThreshold(prevT, t, -6.0, latitudeDeg, longitudeDeg)
            }
            if (prevAlt < -6.0 && alt >= -6.0 && civilEnd == null) {
                civilEnd = bisectSunThreshold(prevT, t, -6.0, latitudeDeg, longitudeDeg)
            }
            if (prevAlt >= -12.0 && alt < -12.0 && nauticalStart == null) {
                nauticalStart = bisectSunThreshold(prevT, t, -12.0, latitudeDeg, longitudeDeg)
            }
            if (prevAlt < -12.0 && alt >= -12.0 && nauticalEnd == null) {
                nauticalEnd = bisectSunThreshold(prevT, t, -12.0, latitudeDeg, longitudeDeg)
            }
            if (prevAlt >= -18.0 && alt < -18.0 && astroStart == null) {
                astroStart = bisectSunThreshold(prevT, t, -18.0, latitudeDeg, longitudeDeg)
            }
            if (prevAlt < -18.0 && alt >= -18.0 && astroEnd == null) {
                astroEnd = bisectSunThreshold(prevT, t, -18.0, latitudeDeg, longitudeDeg)
            }

            prevT = t
            prevAlt = alt
        }

        val isMidnightSun = minAlt >= -0.833
        val isPolarNight = maxAlt < -0.833
        val isWhiteNight = !isMidnightSun && minAlt > -18.0

        return TwilightSummary(
            currentSun = currentSun,
            sunsetMs = sunsetMs,
            sunriseMs = sunriseMs,
            civilTwilight = TwilightWindow(civilStart, civilEnd),
            nauticalTwilight = TwilightWindow(nauticalStart, nauticalEnd),
            astroTwilight = TwilightWindow(astroStart, astroEnd),
            minSunAltitudeDeg = minAlt,
            maxSunAltitudeDeg = maxAlt,
            trueDarkSkyDurationMinutes = darkAstroMinutes,
            nauticalDarkDurationMinutes = darkNauticalMinutes,
            isWhiteNight = isWhiteNight,
            isMidnightSun = isMidnightSun,
            isPolarNight = isPolarNight
        )
    }

    private fun sunAltitudeAt(epochMillis: Long, latDeg: Double, lonDeg: Double): Double {
        val jd = epochMillisToJulianDate(epochMillis)
        val (eq, _) = computeSunEquatorialAndLon(jd)
        return equatorialToHorizontal(eq.raDeg, eq.decDeg, latDeg, lonDeg, jd, applyRefraction = false).altitudeDeg
    }

    private fun bisectSunThreshold(
        t0: Long,
        t1: Long,
        thresholdDeg: Double,
        latDeg: Double,
        lonDeg: Double
    ): Long {
        var lo = t0
        var hi = t1
        val fLo = sunAltitudeAt(lo, latDeg, lonDeg) - thresholdDeg
        repeat(6) {
            val mid = (lo + hi) / 2L
            val fMid = sunAltitudeAt(mid, latDeg, lonDeg) - thresholdDeg
            if ((fLo >= 0.0 && fMid >= 0.0) || (fLo < 0.0 && fMid < 0.0)) {
                lo = mid
            } else {
                hi = mid
            }
        }
        return (lo + hi) / 2L
    }

    /**
     * Lunar ephemeris: equatorial/horizontal coordinates, illumination %, lunar age, phase name,
     * and practical sky-interference classification (Meeus Ch. 47 & 48).
     */
    fun computeMoon(epochMillis: Long, latitudeDeg: Double, longitudeDeg: Double): MoonEphemeris {
        val jd = epochMillisToJulianDate(epochMillis)
        val t = julianCenturiesJ2000(jd)

        val lp = normalizeDegrees(218.3164477 + 481267.88123421 * t)
        val d = normalizeDegrees(297.8501921 + 445267.1114034 * t) * DEG2RAD
        val m = normalizeDegrees(357.5291092 + 35999.0502909 * t) * DEG2RAD
        val mp = normalizeDegrees(134.9633964 + 477198.8675055 * t) * DEG2RAD
        val f = normalizeDegrees(93.2720950 + 483202.0175233 * t) * DEG2RAD

        val lonDeg = normalizeDegrees(
            lp +
                6.289 * sin(mp) +
                1.274 * sin(2.0 * d - mp) +
                0.658 * sin(2.0 * d) +
                0.214 * sin(2.0 * mp) -
                0.186 * sin(m) -
                0.114 * sin(2.0 * f) +
                0.059 * sin(2.0 * d - 2.0 * mp) +
                0.057 * sin(2.0 * d - m - mp) +
                0.053 * sin(2.0 * d + mp) +
                0.046 * sin(2.0 * d - m) +
                0.041 * sin(mp - m) -
                0.035 * sin(d) -
                0.030 * sin(mp + m)
        )

        val latDeg = (
            5.128 * sin(f) +
                0.281 * sin(mp + f) +
                0.278 * sin(mp - f) +
                0.173 * sin(2.0 * d - f) +
                0.055 * sin(2.0 * d + f - mp) +
                0.046 * sin(2.0 * d - f - mp) +
                0.033 * sin(2.0 * d + f)
            ).coerceIn(-6.0, 6.0)

        val eps = obliquityDeg(jd)
        val eq = eclipticToEquatorial(lonDeg, latDeg, eps)
        val hor = equatorialToHorizontal(eq.raDeg, eq.decDeg, latitudeDeg, longitudeDeg, jd, applyRefraction = true)

        val (sunEq, sunLon) = computeSunEquatorialAndLon(jd)
        val elongCos = (
            sin(sunEq.decDeg * DEG2RAD) * sin(eq.decDeg * DEG2RAD) +
                cos(sunEq.decDeg * DEG2RAD) * cos(eq.decDeg * DEG2RAD) *
                cos((sunEq.raDeg - eq.raDeg) * DEG2RAD)
            ).coerceIn(-1.0, 1.0)
        val elongationRad = acos(elongCos)
        val illuminationPct = ((1.0 - cos(elongationRad)) * 50.0).coerceIn(0.0, 100.0)

        val phaseAngleDeg = normalizeDegrees(lonDeg - sunLon)
        val isWaxing = phaseAngleDeg < 180.0
        val lunarAgeDays = (phaseAngleDeg / 360.0) * SYNODIC_MONTH_DAYS

        val phaseName = when {
            phaseAngleDeg < 11.25 || phaseAngleDeg >= 348.75 -> MoonPhaseName.NEW_MOON
            phaseAngleDeg < 78.75 -> MoonPhaseName.WAXING_CRESCENT
            phaseAngleDeg < 101.25 -> MoonPhaseName.FIRST_QUARTER
            phaseAngleDeg < 168.75 -> MoonPhaseName.WAXING_GIBBOUS
            phaseAngleDeg < 191.25 -> MoonPhaseName.FULL_MOON
            phaseAngleDeg < 258.75 -> MoonPhaseName.WANING_GIBBOUS
            phaseAngleDeg < 281.25 -> MoonPhaseName.LAST_QUARTER
            else -> MoonPhaseName.WANING_CRESCENT
        }

        val interference = when {
            hor.altitudeDeg < -2.0 || illuminationPct < 12.0 -> MoonInterference.NONE
            illuminationPct < 35.0 || hor.altitudeDeg < 10.0 -> MoonInterference.LOW
            illuminationPct < 70.0 -> MoonInterference.MODERATE
            else -> MoonInterference.HIGH
        }

        return MoonEphemeris(
            equatorial = eq,
            horizontal = hor,
            illuminationPct = illuminationPct,
            lunarAgeDays = lunarAgeDays,
            phaseName = phaseName,
            isWaxing = isWaxing,
            interference = interference
        )
    }

    // JPL Standish J2000 Keplerian elements (1800-2050)
    private data class OrbitalElements(
        val a0: Double, val aDot: Double,
        val e0: Double, val eDot: Double,
        val i0: Double, val iDot: Double,
        val l0: Double, val lDot: Double,
        val wBar0: Double, val wBarDot: Double,
        val omega0: Double, val omegaDot: Double,
        val hMag: Double
    )

    private val EARTH_ELEMENTS = OrbitalElements(
        1.00000261, 0.00000562,
        0.01671123, -0.00004392,
        -0.00001531, -0.01294668,
        100.46457166, 35999.37244981,
        102.93768193, 0.32327364,
        0.0, 0.0,
        0.0
    )

    private val PLANET_ELEMENTS: Map<PlanetId, OrbitalElements> = mapOf(
        PlanetId.MERCURY to OrbitalElements(
            0.38709927, 0.00000037, 0.20563593, 0.00001906, 7.00497902, -0.00594749,
            252.25032350, 149472.67411175, 77.45779628, 0.16047689, 48.33076593, -0.12534081, -0.42
        ),
        PlanetId.VENUS to OrbitalElements(
            0.72333566, 0.00000390, 0.00677672, -0.00004107, 3.39467605, -0.00078890,
            181.97909950, 58517.81538729, 131.60246718, 0.00268329, 76.67984255, -0.27769418, -4.40
        ),
        PlanetId.MARS to OrbitalElements(
            1.52371034, 0.00001847, 0.09339410, 0.00007882, 1.84969142, -0.00813131,
            -4.55343205, 19140.30268499, -23.94362959, 0.44441088, 49.55953891, -0.29257343, -1.52
        ),
        PlanetId.JUPITER to OrbitalElements(
            5.20288700, -0.00011607, 0.04838624, -0.00013253, 1.30439695, -0.00183714,
            34.39644051, 3034.74612775, 14.72847983, 0.21252668, 100.47390909, 0.20469106, -9.40
        ),
        PlanetId.SATURN to OrbitalElements(
            9.53667594, -0.00125060, 0.05386179, -0.00050991, 2.48599187, 0.00193609,
            49.95424423, 1222.49362201, 92.59887831, -0.41897216, 113.66242448, -0.28867794, -8.88
        ),
        PlanetId.URANUS to OrbitalElements(
            19.18916464, -0.00196176, 0.04725744, -0.00004397, 0.77263783, -0.00242939,
            313.23810451, 428.48202785, 170.95427630, 0.40805281, 74.01692503, 0.04240589, -7.19
        ),
        PlanetId.NEPTUNE to OrbitalElements(
            30.06992276, 0.00026291, 0.00859048, 0.00005105, 1.77004347, 0.00035372,
            -55.12002969, 218.45945325, 44.96476227, -0.32241464, 131.78422574, -0.00508664, -6.87
        )
    )

    private fun heliocentricEclipticXyz(el: OrbitalElements, t: Double): DoubleArray {
        val a = el.a0 + el.aDot * t
        val e = (el.e0 + el.eDot * t).coerceIn(0.0, 0.99)
        val iRad = (el.i0 + el.iDot * t) * DEG2RAD
        val lDeg = el.l0 + el.lDot * t
        val wBarDeg = el.wBar0 + el.wBarDot * t
        val omegaRad = (el.omega0 + el.omegaDot * t) * DEG2RAD
        val argPeriRad = (wBarDeg - (el.omega0 + el.omegaDot * t)) * DEG2RAD

        var mDeg = normalizeDegrees(lDeg - wBarDeg)
        if (mDeg > 180.0) mDeg -= 360.0
        val mRad = mDeg * DEG2RAD

        // Solve Kepler's equation E - e*sin(E) = M via Newton-Raphson
        var eccAnom = mRad + e * sin(mRad)
        for (iter in 0 until 15) {
            val denom = (1.0 - e * cos(eccAnom)).coerceAtLeast(1e-6)
            val delta = (eccAnom - e * sin(eccAnom) - mRad) / denom
            eccAnom -= delta
            if (abs(delta) < 1e-10) break
        }

        val xPrime = a * (cos(eccAnom) - e)
        val yPrime = a * sqrt(1.0 - e * e) * sin(eccAnom)

        val cosO = cos(omegaRad)
        val sinO = sin(omegaRad)
        val cosW = cos(argPeriRad)
        val sinW = sin(argPeriRad)
        val cosI = cos(iRad)
        val sinI = sin(iRad)

        val x = (cosW * cosO - sinW * sinO * cosI) * xPrime + (-sinW * cosO - cosW * sinO * cosI) * yPrime
        val y = (cosW * sinO + sinW * cosO * cosI) * xPrime + (-sinW * sinO + cosW * cosO * cosI) * yPrime
        val z = (sinW * sinI) * xPrime + (cosW * sinI) * yPrime
        return doubleArrayOf(x, y, z)
    }

    /**
     * Computes live geocentric & topocentric positions for all 7 major planets.
     */
    fun computePlanets(
        epochMillis: Long,
        latitudeDeg: Double,
        longitudeDeg: Double
    ): List<PlanetEphemeris> {
        val jd = epochMillisToJulianDate(epochMillis)
        val t = julianCenturiesJ2000(jd)
        val eps = obliquityDeg(jd)
        val earth = heliocentricEclipticXyz(EARTH_ELEMENTS, t)
        val rEarthAu = sqrt(earth[0] * earth[0] + earth[1] * earth[1] + earth[2] * earth[2]).coerceAtLeast(0.01)
        val (sunEq, _) = computeSunEquatorialAndLon(jd)
        val sunRaRad = sunEq.raDeg * DEG2RAD
        val sunDecRad = sunEq.decDeg * DEG2RAD

        return PlanetId.entries.map { planet ->
            val el = PLANET_ELEMENTS.getValue(planet)
            val p = heliocentricEclipticXyz(el, t)
            val rSun = sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]).coerceAtLeast(0.01)

            val gx = p[0] - earth[0]
            val gy = p[1] - earth[1]
            val gz = p[2] - earth[2]
            val distAu = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(0.01)

            val eclLon = normalizeDegrees(atan2(gy, gx) * RAD2DEG)
            val eclLat = asin((gz / distAu).coerceIn(-1.0, 1.0)) * RAD2DEG
            val eq = eclipticToEquatorial(eclLon, eclLat, eps)
            val hor = equatorialToHorizontal(eq.raDeg, eq.decDeg, latitudeDeg, longitudeDeg, jd, applyRefraction = true)

            val elongCos = (
                sin(sunDecRad) * sin(eq.decDeg * DEG2RAD) +
                    cos(sunDecRad) * cos(eq.decDeg * DEG2RAD) *
                    cos(sunRaRad - eq.raDeg * DEG2RAD)
                ).coerceIn(-1.0, 1.0)
            val elongationDeg = acos(elongCos) * RAD2DEG

            // Phase angle (Sun-Planet-Earth) and Meeus Ch. 41 visual magnitude model
            val cosPhase = ((rSun * rSun + distAu * distAu - rEarthAu * rEarthAu) / (2.0 * rSun * distAu)).coerceIn(-1.0, 1.0)
            val phaseDeg = acos(cosPhase) * RAD2DEG
            val phaseTerm = when (planet) {
                PlanetId.MERCURY -> 0.0380 * phaseDeg - 0.000273 * phaseDeg * phaseDeg + 2.0e-6 * phaseDeg * phaseDeg * phaseDeg
                PlanetId.VENUS -> 0.0009 * phaseDeg + 0.000239 * phaseDeg * phaseDeg - 6.5e-7 * phaseDeg * phaseDeg * phaseDeg
                PlanetId.MARS -> 0.016 * phaseDeg
                PlanetId.JUPITER -> 0.005 * phaseDeg
                PlanetId.SATURN -> 0.044 * phaseDeg
                PlanetId.URANUS, PlanetId.NEPTUNE -> 0.0
            }
            val approxMag = el.hMag + 5.0 * kotlin.math.log10(rSun * distAu) + phaseTerm

            val visibility = when {
                hor.altitudeDeg <= 0.0 -> PlanetVisibility.BELOW_HORIZON
                elongationDeg < 12.0 -> PlanetVisibility.SOLAR_GLARE
                hor.altitudeDeg < 10.0 -> PlanetVisibility.LOW_HORIZON
                approxMag <= 1.5 -> PlanetVisibility.PROMINENT
                else -> PlanetVisibility.VISIBLE
            }

            PlanetEphemeris(
                planet = planet,
                equatorial = eq,
                horizontal = hor,
                distanceAu = distAu,
                elongationDeg = elongationDeg,
                approxMagnitude = approxMag,
                visibility = visibility
            )
        }
    }

    /**
     * Generates 36 sample points along the Ecliptic arc for Sky Dome rendering.
     */
    fun computeEclipticArc(
        epochMillis: Long,
        latitudeDeg: Double,
        longitudeDeg: Double,
        samples: Int = 48
    ): List<HorizontalCoords> {
        val jd = epochMillisToJulianDate(epochMillis)
        val eps = obliquityDeg(jd)
        return (0 until samples).map { idx ->
            val lon = idx * (360.0 / samples)
            val eq = eclipticToEquatorial(lon, 0.0, eps)
            equatorialToHorizontal(eq.raDeg, eq.decDeg, latitudeDeg, longitudeDeg, jd, applyRefraction = false)
        }
    }
}
