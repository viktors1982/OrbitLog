package com.orbitlog.cosmos.domain

import com.orbitlog.cosmos.data.model.AuroraVisibilityTier
import com.orbitlog.cosmos.data.model.NoaaGScale
import com.orbitlog.cosmos.data.model.ObserverLocation
import com.orbitlog.cosmos.util.OrbitFormatUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuroraEngineTest {

    @Test
    fun rigaGeomagneticLatitudeAndBalticKpThresholdsArePhysicallyTuned() {
        val lat = ObserverLocation.DEFAULT_LAT
        val lon = ObserverLocation.DEFAULT_LON

        val mlat = AuroraEngine.geomagneticLatitudeDeg(lat, lon)
        assertTrue("Riga geomagnetic lat should be ~54.2..55.5°N, got $mlat", mlat in 54.0..55.8)

        val kp3 = AuroraEngine.evaluate(kpIndex = 3.0, geoLatDeg = lat, geoLonDeg = lon, sunAltitudeDeg = -18.0)
        assertEquals(AuroraVisibilityTier.QUIET, kp3.visibilityTier)
        assertEquals(NoaaGScale.G0, kp3.gScale)
        assertTrue(kp3.isDarkEnoughNow)

        val kp5 = AuroraEngine.evaluate(kpIndex = 5.0, geoLatDeg = lat, geoLonDeg = lon, sunAltitudeDeg = -18.0)
        assertEquals(AuroraVisibilityTier.HORIZON_GLOW, kp5.visibilityTier)
        assertEquals(NoaaGScale.G1, kp5.gScale)

        val kp6 = AuroraEngine.evaluate(kpIndex = 6.0, geoLatDeg = lat, geoLonDeg = lon, sunAltitudeDeg = -18.0)
        assertEquals(AuroraVisibilityTier.ACTIVE_ARCS, kp6.visibilityTier)
        assertEquals(NoaaGScale.G2, kp6.gScale)

        val kp63Demo = AuroraEngine.evaluate(kpIndex = OrbitDemoGenerator.DEMO_KP_INDEX, geoLatDeg = lat, geoLonDeg = lon, sunAltitudeDeg = -18.0)
        assertEquals(AuroraVisibilityTier.ACTIVE_ARCS, kp63Demo.visibilityTier)

        val kp7 = AuroraEngine.evaluate(kpIndex = 7.0, geoLatDeg = lat, geoLonDeg = lon, sunAltitudeDeg = -18.0)
        assertEquals(AuroraVisibilityTier.OVERHEAD_CORONA, kp7.visibilityTier)
        assertEquals(NoaaGScale.G3, kp7.gScale)

        val kp9 = AuroraEngine.evaluate(kpIndex = 9.0, geoLatDeg = lat, geoLonDeg = lon, sunAltitudeDeg = +10.0)
        assertEquals(AuroraVisibilityTier.OVERHEAD_CORONA, kp9.visibilityTier)
        assertEquals(NoaaGScale.G5, kp9.gScale)
        assertFalse("Daylight Sun +10° must flag isDarkEnoughNow=false", kp9.isDarkEnoughNow)
    }

    @Test
    fun arcticAndLowLatitudeSitesBehaveRealistically() {
        val tromsoQuiet = AuroraEngine.evaluate(kpIndex = 1.5, geoLatDeg = 69.6492, geoLonDeg = 18.9553, sunAltitudeDeg = -15.0)
        assertEquals(AuroraVisibilityTier.OVERHEAD_CORONA, tromsoQuiet.visibilityTier)

        val madridG1 = AuroraEngine.evaluate(kpIndex = 5.0, geoLatDeg = 40.4168, geoLonDeg = -3.7038, sunAltitudeDeg = -20.0)
        assertEquals(AuroraVisibilityTier.QUIET, madridG1.visibilityTier)
    }

    @Test
    fun noaaSwpcKpJsonParserHandlesValidAndMalformedPayloads() {
        val sampleJson = """
            [
              ["time_tag","Kp","a_running","station_count"],
              ["2026-12-18 12:00:00.000","3.67","22","8"],
              ["2026-12-18 15:00:00.000","5.33","56","8"]
            ]
        """.trimIndent()
        val reading = AuroraEngine.parseNoaaSwpcKpJson(sampleJson)
        assertNotNull(reading)
        assertEquals(5.33, reading!!.kpIndex, 0.001)
        assertEquals("2026-12-18 15:00:00.000", reading.timeTagUtc)

        assertNull(AuroraEngine.parseNoaaSwpcKpJson("[]"))
        assertNull(AuroraEngine.parseNoaaSwpcKpJson("not json"))

        // Modern NOAA SWPC array-of-objects JSON format (numeric Kp & single-entry array)
        val modernJson = """
            [
              {"time_tag":"2026-12-18T18:00:00","Kp":4.67,"a_running":39,"station_count":8},
              {"time_tag":"2026-12-18T21:00:00","Kp":6.33,"a_running":94,"station_count":8}
            ]
        """.trimIndent()
        val modernReading = AuroraEngine.parseNoaaSwpcKpJson(modernJson)
        assertNotNull(modernReading)
        assertEquals(6.33, modernReading!!.kpIndex, 0.001)
        assertEquals("2026-12-18T21:00:00", modernReading.timeTagUtc)

        val singleObjJson = """[{"time_tag":"2026-12-18T21:00:00","kp_index":"5.00"}]"""
        val singleReading = AuroraEngine.parseNoaaSwpcKpJson(singleObjJson)
        assertNotNull(singleReading)
        assertEquals(5.0, singleReading!!.kpIndex, 0.001)

        // Out-of-bounds Kp must be rejected
        assertNull(AuroraEngine.parseNoaaSwpcKpJson("""[{"time_tag":"2026-12-18T21:00:00","Kp":12.0}]"""))
    }

    @Test
    fun southernHemisphereAuroraAustralisEvaluatesAndFormatsSignedHemisphere() {
        // Hobart, Tasmania (-42.88°S, 147.33°E) has southern dipole geomagnetic latitude ~ -49.7°S
        val hobartQuiet = AuroraEngine.evaluate(kpIndex = 2.0, geoLatDeg = -42.8821, geoLonDeg = 147.3272, sunAltitudeDeg = -18.0)
        assertTrue("Hobart geomagnetic latitude must be negative, got ${hobartQuiet.geomagneticLatDeg}", hobartQuiet.geomagneticLatDeg in -51.0..-48.5)
        assertEquals(AuroraVisibilityTier.QUIET, hobartQuiet.visibilityTier)

        val hobartG4 = AuroraEngine.evaluate(kpIndex = 8.0, geoLatDeg = -42.8821, geoLonDeg = 147.3272, sunAltitudeDeg = -18.0)
        assertEquals(AuroraVisibilityTier.HORIZON_GLOW, hobartG4.visibilityTier)

        val hobartG5 = AuroraEngine.evaluate(kpIndex = 9.0, geoLatDeg = -42.8821, geoLonDeg = 147.3272, sunAltitudeDeg = -18.0)
        assertEquals(AuroraVisibilityTier.ACTIVE_ARCS, hobartG5.visibilityTier)

        // Invercargill, NZ (-46.41°S, 168.35°E, mlat ~ -50.3°S) reaches Horizon Glow at Kp 7.0 (G3)
        val invercargillG3 = AuroraEngine.evaluate(kpIndex = 7.0, geoLatDeg = -46.4132, geoLonDeg = 168.3538, sunAltitudeDeg = -18.0)
        assertEquals(AuroraVisibilityTier.HORIZON_GLOW, invercargillG3.visibilityTier)

        assertTrue(OrbitFormatUtils.formatLatSignedHemisphere(hobartQuiet.geomagneticLatDeg, isLatvian = false).endsWith("°S"))
        assertTrue(OrbitFormatUtils.formatLatSignedHemisphere(hobartQuiet.geomagneticLatDeg, isLatvian = true).endsWith("°D"))
        assertTrue(OrbitFormatUtils.formatLatSignedHemisphere(54.75, isLatvian = false).endsWith("°N"))
        assertTrue(OrbitFormatUtils.formatLatSignedHemisphere(54.75, isLatvian = true).endsWith("°Z"))
    }
}
