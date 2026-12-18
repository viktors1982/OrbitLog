package com.orbitlog.cosmos.domain

import com.orbitlog.cosmos.data.model.ObserverLocation
import com.orbitlog.cosmos.data.model.PlanetId
import com.orbitlog.cosmos.data.model.SkyDarknessPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.abs

class AstronomyEphemerisEngineTest {

    @Test
    fun j2000EpochYieldsExactJulianDateAndGmst() {
        val j2000Ms = ZonedDateTime.of(2000, 1, 1, 12, 0, 0, 0, ZoneOffset.UTC)
            .toInstant().toEpochMilli()
        val jd = AstronomyEphemerisEngine.epochMillisToJulianDate(j2000Ms)
        assertEquals(2451545.0, jd, 1e-9)

        val gmst = AstronomyEphemerisEngine.gmstDegrees(jd)
        assertEquals(280.4606, gmst, 0.001)

        val lstRiga = AstronomyEphemerisEngine.lstDegrees(jd, ObserverLocation.DEFAULT_LON)
        assertEquals((280.4606 + ObserverLocation.DEFAULT_LON) % 360.0, lstRiga, 0.002)
    }

    @Test
    fun polarisAlwaysNearLatitudeAndDueNorthFromRiga() {
        val epochMs = Instant.parse("2026-12-18T21:00:00Z").toEpochMilli()
        val jd = AstronomyEphemerisEngine.epochMillisToJulianDate(epochMs)
        // Polaris J2000: RA 37.9542°, Dec +89.2642°
        val hor = AstronomyEphemerisEngine.equatorialToHorizontal(
            raDeg = 37.9542,
            decDeg = 89.2642,
            latitudeDeg = ObserverLocation.DEFAULT_LAT,
            longitudeDeg = ObserverLocation.DEFAULT_LON,
            jd = jd,
            applyRefraction = false
        )
        assertEquals(ObserverLocation.DEFAULT_LAT, hor.altitudeDeg, 1.0)
        val distFromNorth = minOf(hor.azimuthDeg, 360.0 - hor.azimuthDeg)
        assertTrue("Polaris azimuth should be near North, was ${hor.azimuthDeg}", distFromNorth < 2.5)
    }

    @Test
    fun meridianEquatorialStarSitsDueSouthAtExpectedAltitude() {
        val jd = 2451545.0
        val lat = ObserverLocation.DEFAULT_LAT
        val lon = ObserverLocation.DEFAULT_LON
        val lst = AstronomyEphemerisEngine.lstDegrees(jd, lon)

        val hor = AstronomyEphemerisEngine.equatorialToHorizontal(
            raDeg = lst, // Hour angle = 0 -> on local meridian
            decDeg = 0.0,
            latitudeDeg = lat,
            longitudeDeg = lon,
            jd = jd,
            applyRefraction = false
        )
        assertEquals(90.0 - lat, hor.altitudeDeg, 0.01)
        assertEquals(180.0, hor.azimuthDeg, 0.05)
    }

    @Test
    fun refractionRaisesHorizonAndVanishesAtZenith() {
        val rHorizon = AstronomyEphemerisEngine.atmosphericRefractionDeg(0.0)
        val rZenith = AstronomyEphemerisEngine.atmosphericRefractionDeg(89.5)
        val rDeepBelow = AstronomyEphemerisEngine.atmosphericRefractionDeg(-10.0)

        assertTrue("Horizon refraction should be ~0.48-0.60 deg, was $rHorizon", rHorizon in 0.40..0.70)
        assertTrue("Zenith refraction should be tiny, was $rZenith", rZenith < 0.02)
        assertEquals(0.0, rDeepBelow, 1e-9)
    }

    @Test
    fun rigaJuneSolsticeDetectsBalticWhiteNightsGracefully() {
        // Riga 56.95°N on June 21: Sun reaches only ~ -9.6° at solar midnight -> never hits -18°!
        val juneSolstice = Instant.parse("2026-06-21T21:00:00Z").toEpochMilli()
        val summary = AstronomyEphemerisEngine.computeTwilightSummary(
            epochMillis = juneSolstice,
            latitudeDeg = ObserverLocation.DEFAULT_LAT,
            longitudeDeg = ObserverLocation.DEFAULT_LON
        )
        assertTrue("Riga June 21 must trigger White Nights", summary.isWhiteNight)
        assertFalse("Riga is below Arctic Circle (not Midnight Sun)", summary.isMidnightSun)
        assertFalse(summary.isPolarNight)
        assertEquals(0, summary.trueDarkSkyDurationMinutes)
        assertNull("No astronomical twilight (-18°) crossing during Baltic White Nights", summary.astroTwilight.startEpochMs)
        assertTrue(
            "Min Sun altitude in Riga on June 21 should be around -9.6°, got ${summary.minSunAltitudeDeg}",
            summary.minSunAltitudeDeg in -11.5..-8.0
        )
        assertNotNull("Sun still sets below horizon in Riga on June 21", summary.sunsetMs)
        assertNotNull("Sun still rises in Riga on June 21", summary.sunriseMs)
    }

    @Test
    fun rigaDecemberSolsticeHasLongTrueDarkSkyWindow() {
        val decSolstice = Instant.parse("2026-12-21T21:00:00Z").toEpochMilli()
        val summary = AstronomyEphemerisEngine.computeTwilightSummary(
            epochMillis = decSolstice,
            latitudeDeg = ObserverLocation.DEFAULT_LAT,
            longitudeDeg = ObserverLocation.DEFAULT_LON
        )
        assertFalse(summary.isWhiteNight)
        assertFalse(summary.isMidnightSun)
        assertFalse(summary.isPolarNight)
        assertTrue(
            "Riga winter solstice should have >10h (600 min) true dark sky, got ${summary.trueDarkSkyDurationMinutes}",
            summary.trueDarkSkyDurationMinutes >= 600
        )
        assertNotNull(summary.astroTwilight.startEpochMs)
        assertNotNull(summary.astroTwilight.endEpochMs)
        assertEquals(SkyDarknessPhase.ASTRONOMICAL_DARK, summary.currentSun.currentPhase)
    }

    @Test
    fun arcticTromsoDetectsMidnightSunAndPolarNight() {
        val june = Instant.parse("2026-06-21T22:00:00Z").toEpochMilli()
        val summer = AstronomyEphemerisEngine.computeTwilightSummary(june, 69.6492, 18.9553)
        assertTrue("Tromsø June 21 must be Midnight Sun", summer.isMidnightSun)
        assertEquals(0, summer.trueDarkSkyDurationMinutes)

        val dec = Instant.parse("2026-12-21T11:00:00Z").toEpochMilli()
        val winter = AstronomyEphemerisEngine.computeTwilightSummary(dec, 69.6492, 18.9553)
        assertTrue("Tromsø Dec 21 must be Polar Night", winter.isPolarNight)
    }

    @Test
    fun moonPhaseMatchesKnownNewAndFullMoonDates() {
        // Known New Moon: 2024-01-11 11:57 UTC
        val newMoonMs = Instant.parse("2024-01-11T11:57:00Z").toEpochMilli()
        val newMoon = AstronomyEphemerisEngine.computeMoon(newMoonMs, ObserverLocation.DEFAULT_LAT, ObserverLocation.DEFAULT_LON)
        assertTrue("New Moon illumination should be <3%, got ${newMoon.illuminationPct}", newMoon.illuminationPct < 3.0)

        // Known Full Moon: 2024-01-25 17:54 UTC
        val fullMoonMs = Instant.parse("2024-01-25T17:54:00Z").toEpochMilli()
        val fullMoon = AstronomyEphemerisEngine.computeMoon(fullMoonMs, ObserverLocation.DEFAULT_LAT, ObserverLocation.DEFAULT_LON)
        assertTrue("Full Moon illumination should be >97%, got ${fullMoon.illuminationPct}", fullMoon.illuminationPct > 97.0)
        assertTrue("Full Moon age should be ~14.7d, got ${fullMoon.lunarAgeDays}", abs(fullMoon.lunarAgeDays - 14.76) < 1.2)
    }

    @Test
    fun majorPlanetsComputeFiniteGeocentricDistancesAndCoordinates() {
        val epochMs = Instant.parse("2026-12-18T21:00:00Z").toEpochMilli()
        val planets = AstronomyEphemerisEngine.computePlanets(epochMs, ObserverLocation.DEFAULT_LAT, ObserverLocation.DEFAULT_LON)
        assertEquals(7, planets.size)

        val byId = planets.associateBy { it.planet }
        for (p in planets) {
            assertTrue(p.equatorial.raDeg in 0.0..360.0)
            assertTrue(p.equatorial.decDeg in -90.0..90.0)
            assertTrue(p.horizontal.altitudeDeg in -90.0..90.0)
            assertTrue(p.horizontal.azimuthDeg in 0.0..360.0)
            assertTrue(p.elongationDeg in 0.0..180.0)
            assertTrue(p.approxMagnitude.isFinite())
        }
        assertTrue(byId.getValue(PlanetId.MERCURY).distanceAu in 0.5..1.5)
        assertTrue(byId.getValue(PlanetId.JUPITER).distanceAu in 3.8..6.6)
        assertTrue(byId.getValue(PlanetId.SATURN).distanceAu in 7.8..11.2)
        assertTrue(byId.getValue(PlanetId.NEPTUNE).distanceAu in 28.0..32.0)
    }

    @Test
    fun sunDarknessPhaseAgreesExactlyWithTwilightSunsetBoundary() {
        val decDay = Instant.parse("2026-12-18T12:00:00Z").toEpochMilli()
        val summary = AstronomyEphemerisEngine.computeTwilightSummary(
            epochMillis = decDay,
            latitudeDeg = ObserverLocation.DEFAULT_LAT,
            longitudeDeg = ObserverLocation.DEFAULT_LON
        )
        val sunset = summary.sunsetMs!!
        val beforeSunset = AstronomyEphemerisEngine.computeSun(sunset - 90_000L, ObserverLocation.DEFAULT_LAT, ObserverLocation.DEFAULT_LON)
        val afterSunset = AstronomyEphemerisEngine.computeSun(sunset + 90_000L, ObserverLocation.DEFAULT_LAT, ObserverLocation.DEFAULT_LON)
        assertEquals(SkyDarknessPhase.DAYLIGHT, beforeSunset.currentPhase)
        assertEquals(SkyDarknessPhase.CIVIL_TWILIGHT, afterSunset.currentPhase)
    }

    @Test
    fun venusAndMercuryPhaseAngleMagnitudesStayPhysicallyRealisticYearRound() {
        val start = Instant.parse("2026-01-01T00:00:00Z").toEpochMilli()
        for (day in 0..365 step 15) {
            val t = start + day * 86_400_000L
            val planets = AstronomyEphemerisEngine.computePlanets(t, ObserverLocation.DEFAULT_LAT, ObserverLocation.DEFAULT_LON)
                .associateBy { it.planet }
            val venusMag = planets.getValue(PlanetId.VENUS).approxMagnitude
            val mercuryMag = planets.getValue(PlanetId.MERCURY).approxMagnitude
            assertTrue("Venus magnitude out of physical range [-4.95, -3.0]: $venusMag", venusMag in -4.95..-3.0)
            assertTrue("Mercury magnitude out of physical range [-2.5, +6.5]: $mercuryMag", mercuryMag in -2.5..6.5)
        }
    }

    @Test
    fun southernHemisphereSydneyComputesWinterDarkSkyAndSummerTwilightCleanly() {
        val sydneyLat = -33.8688
        val sydneyLon = 151.2093
        val juneNight = Instant.parse("2026-06-21T12:00:00Z").toEpochMilli()
        val winter = AstronomyEphemerisEngine.computeTwilightSummary(juneNight, sydneyLat, sydneyLon)
        assertFalse(winter.isWhiteNight)
        assertFalse(winter.isMidnightSun)
        assertFalse(winter.isPolarNight)
        assertTrue("Sydney June winter should have >600 min true dark sky, got ${winter.trueDarkSkyDurationMinutes}", winter.trueDarkSkyDurationMinutes >= 600)
        assertNotNull(winter.sunsetMs)
        assertNotNull(winter.sunriseMs)
        assertTrue(winter.sunsetMs!! < winter.sunriseMs!!)

        val decNight = Instant.parse("2026-12-21T12:00:00Z").toEpochMilli()
        val summer = AstronomyEphemerisEngine.computeTwilightSummary(decNight, sydneyLat, sydneyLon)
        assertFalse(summer.isWhiteNight)
        assertFalse(summer.isMidnightSun)
        assertTrue("Sydney December summer should still reach astronomical dark sky, got ${summer.trueDarkSkyDurationMinutes}", summer.trueDarkSkyDurationMinutes >= 300)
    }
}
