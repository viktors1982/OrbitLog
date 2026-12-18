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
        assertTrue(OptInNetworkClient.isHostAllowed("https://services.swpc.noaa.gov/products/noaa-planetary-k-index.json"))
        assertFalse(OptInNetworkClient.isHostAllowed("http://celestrak.org/insecure"))
        assertFalse(OptInNetworkClient.isHostAllowed("https://analytics.example.com/track"))
    }
}
