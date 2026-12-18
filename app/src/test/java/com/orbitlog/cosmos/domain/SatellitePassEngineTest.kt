package com.orbitlog.cosmos.domain

import com.orbitlog.cosmos.data.model.ObserverLocation
import com.orbitlog.cosmos.data.model.TleFreshness
import com.orbitlog.cosmos.data.network.NetworkOptInDisabledException
import com.orbitlog.cosmos.data.network.OptInNetworkClient
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SatellitePassEngineTest {

    private val issLine1 = "1 25544U 98067A   26351.50000000  .00016717  00000-0  29542-4 0  9990"
    private val issLine2 = "2 25544  51.6416 247.4627 0006703 130.5360 325.0288 15.50124830543213"

    @Test
    fun tleChecksumValidationAcceptsValidAndRejectsCorruptedLines() {
        assertTrue(SatellitePassEngine.verifyLineChecksum(issLine1))
        assertTrue(SatellitePassEngine.verifyLineChecksum(issLine2))

        val valid = SatellitePassEngine.parseSingleTle("ISS (ZARYA)", issLine1, issLine2)
        assertTrue("Valid ISS TLE must parse", valid is TleParseResult.Valid)
        val tle = (valid as TleParseResult.Valid).tle
        assertEquals(25544, tle.noradId)
        assertEquals(2026, tle.epochYear)
        assertEquals(92.89, tle.orbitalPeriodMinutes, 0.2)

        // Corrupt checksum digit on Line 1
        val badL1 = issLine1.dropLast(1) + "9"
        assertFalse(SatellitePassEngine.verifyLineChecksum(badL1))
        assertTrue(SatellitePassEngine.parseSingleTle("ISS", badL1, issLine2) is TleParseResult.Invalid)

        // Corrupt checksum digit on Line 2
        val badL2 = issLine2.dropLast(1) + "8"
        assertFalse(SatellitePassEngine.verifyLineChecksum(badL2))
        assertTrue(SatellitePassEngine.parseSingleTle("ISS", issLine1, badL2) is TleParseResult.Invalid)

        // Short / malformed input
        assertTrue(SatellitePassEngine.parseSingleTle("BAD", "1 25544", "2 25544") is TleParseResult.Invalid)
    }

    @Test
    fun tleStalenessDecayTiersClassifyFreshAgingAndStaleCorrectly() {
        val tle = (SatellitePassEngine.parseSingleTle("ISS", issLine1, issLine2) as TleParseResult.Valid).tle
        val dayMs = 86_400_000L

        assertEquals(TleFreshness.FRESH, tle.freshnessAt(tle.epochMillis + 3 * dayMs))
        assertEquals(TleFreshness.AGING, tle.freshnessAt(tle.epochMillis + 10 * dayMs))
        assertEquals(TleFreshness.STALE, tle.freshnessAt(tle.epochMillis + 20 * dayMs))
    }

    @Test
    fun issPropagationYieldsRealisticLeoAltitudeAndMultiple72hPassesOverRiga() {
        val tle = (SatellitePassEngine.parseSingleTle("ISS (ZARYA)", issLine1, issLine2) as TleParseResult.Valid).tle
        val pos = SatellitePassEngine.propagate(
            tle = tle,
            epochMillis = tle.epochMillis,
            observerLatDeg = ObserverLocation.DEFAULT_LAT,
            observerLonDeg = ObserverLocation.DEFAULT_LON
        )
        assertTrue("ISS altitude should be in LEO 380-450 km, got ${pos.altitudeKm}", pos.altitudeKm in 380.0..450.0)
        assertTrue(pos.elevationDeg in -90.0..90.0)
        assertTrue(pos.azimuthDeg in 0.0..360.0)
        assertTrue(pos.slantRangeKm > 350.0)

        val passes = SatellitePassEngine.predictPasses(
            tle = tle,
            startEpochMillis = tle.epochMillis,
            observerLatDeg = ObserverLocation.DEFAULT_LAT,
            observerLonDeg = ObserverLocation.DEFAULT_LON,
            windowHours = 72,
            minPeakElevationDeg = 10.0,
            maxPasses = 20
        )
        assertTrue("ISS (51.6° incl) should have multiple passes over Riga in 72h, got ${passes.size}", passes.size >= 3)
        for (p in passes) {
            assertTrue(p.aosEpochMs < p.maxEpochMs)
            assertTrue(p.maxEpochMs < p.losEpochMs)
            assertTrue(p.maxElevationDeg >= 10.0)
            assertTrue("LEO pass duration should be 60..900s, got ${p.durationSeconds}", p.durationSeconds in 60L..900L)
            assertTrue(p.trackPoints.size >= 10)
            assertEquals(p.isSunlitAtMax && p.sunAltitudeAtMaxDeg < -6.0, p.isVisiblySunlit)
        }
    }

    @Test
    fun optInNetworkGateBlocksAllFetchesWhenDisabledAndEnforcesAllowlist() = runTest {
        val tleResult = OptInNetworkClient.fetchCelesTrakTles(networkOptInEnabled = false)
        assertTrue(tleResult.isFailure)
        assertTrue(tleResult.exceptionOrNull() is NetworkOptInDisabledException)

        val kpResult = OptInNetworkClient.fetchNoaaSwpcKp(networkOptInEnabled = false)
        assertTrue(kpResult.isFailure)
        assertTrue(kpResult.exceptionOrNull() is NetworkOptInDisabledException)

        assertTrue(OptInNetworkClient.isHostAllowed("https://celestrak.org/NORAD/elements/gp.php?GROUP=stations&FORMAT=tle"))
        assertTrue(OptInNetworkClient.isHostAllowed("https://www.celestrak.org/NORAD/elements/gp.php?GROUP=stations&FORMAT=tle"))
        assertTrue(OptInNetworkClient.isHostAllowed("https://services.swpc.noaa.gov/products/noaa-planetary-k-index.json"))
        assertFalse(OptInNetworkClient.isHostAllowed("http://celestrak.org/insecure"))
        assertFalse(OptInNetworkClient.isHostAllowed("https://analytics.example.com/track"))

        // Verify allowlist-checked redirect resolution
        assertEquals(
            "https://www.celestrak.org/NORAD/elements/gp.php?GROUP=stations&FORMAT=tle",
            OptInNetworkClient.resolveAllowedRedirect(
                "https://celestrak.org/NORAD/elements/gp.php?GROUP=stations&FORMAT=tle",
                "https://www.celestrak.org/NORAD/elements/gp.php?GROUP=stations&FORMAT=tle"
            )
        )
        assertEquals(
            "https://celestrak.org/NORAD/elements/gp.php?GROUP=visual&FORMAT=tle",
            OptInNetworkClient.resolveAllowedRedirect(
                "https://celestrak.org/NORAD/elements/gp.php?GROUP=stations&FORMAT=tle",
                "/NORAD/elements/gp.php?GROUP=visual&FORMAT=tle"
            )
        )
        assertEquals(
            null,
            OptInNetworkClient.resolveAllowedRedirect(
                "https://celestrak.org/NORAD/elements/gp.php",
                "https://tracker.evil.example/steal"
            )
        )
        assertEquals(
            null,
            OptInNetworkClient.resolveAllowedRedirect(
                "https://celestrak.org/NORAD/elements/gp.php",
                "http://celestrak.org/downgraded"
            )
        )
    }

    private fun withValidChecksum(prefix68: String): String {
        val padded = prefix68.padEnd(68, ' ').substring(0, 68)
        val cs = SatellitePassEngine.computeChecksum(padded)
        return padded + cs.toString()
    }

    @Test
    fun indentedMolniyaHeoAndEarthImpactingTlesAreHandledCorrectly() {
        // Leading spaces from copied text must parse cleanly
        val indented = SatellitePassEngine.parseSingleTle("  ISS (ZARYA)  ", "   $issLine1  ", "  $issLine2 ")
        assertTrue("Indented TLE should parse cleanly", indented is TleParseResult.Valid)

        // High-eccentricity Molniya orbit (e=0.74, mm=2.006 rev/day)
        val molL1 = withValidChecksum("1 99001U 26001A   26351.50000000  .00000100  00000-0  00000-0 0  999")
        val molL2 = withValidChecksum("2 99001  63.4000 120.0000 7400000 270.0000  15.0000  2.0060000001000")
        val molRes = SatellitePassEngine.parseSingleTle("MOLNIYA TEST", molL1, molL2)
        assertTrue("Valid Molniya TLE must parse: $molRes", molRes is TleParseResult.Valid)
        val molTle = (molRes as TleParseResult.Valid).tle
        val molPos = SatellitePassEngine.propagate(molTle, molTle.epochMillis, ObserverLocation.DEFAULT_LAT, ObserverLocation.DEFAULT_LON)
        assertTrue("Molniya altitude should be finite and realistic (400..42000 km), got ${molPos.altitudeKm}", molPos.altitudeKm in 400.0..42_000.0)
        assertTrue(molPos.elevationDeg.isFinite() && molPos.azimuthDeg.isFinite())

        // High-altitude HEO orbit with mm = 0.30 rev/day (< 0.5) must NOT be clamped to 0.5!
        val heoL1 = withValidChecksum("1 99002U 26002A   26351.50000000  .00000000  00000-0  00000-0 0  999")
        val heoL2 = withValidChecksum("2 99002  28.5000  45.0000 0010000  90.0000 180.0000  0.3000000000100")
        val heoRes = SatellitePassEngine.parseSingleTle("HEO TEST", heoL1, heoL2)
        assertTrue("Valid HEO (mm=0.30) must parse: $heoRes", heoRes is TleParseResult.Valid)
        val heoTle = (heoRes as TleParseResult.Valid).tle
        val heoPos = SatellitePassEngine.propagate(heoTle, heoTle.epochMillis, ObserverLocation.DEFAULT_LAT, ObserverLocation.DEFAULT_LON)
        // Semi-major axis for 0.30 rev/day is ~94,000 km -> altitude ~87,000 km (whereas clamped 0.5 would be ~60,000 km)
        assertTrue("HEO mm=0.30 altitude should be ~87,000 km (unclamped), got ${heoPos.altitudeKm}", heoPos.altitudeKm > 80_000.0)

        // Physically impossible Earth-impacting orbit (mm=15.0, e=0.90 -> perigee ~680 km inside Earth!)
        val badOrbitL1 = withValidChecksum("1 99003U 26003A   26351.50000000  .00000000  00000-0  00000-0 0  999")
        val badOrbitL2 = withValidChecksum("2 99003  51.6000 100.0000 9000000 100.0000  10.0000 15.0000000000100")
        assertTrue(
            "Earth-impacting perigee TLE must be rejected",
            SatellitePassEngine.parseSingleTle("CRASH", badOrbitL1, badOrbitL2) is TleParseResult.Invalid
        )
    }
}
