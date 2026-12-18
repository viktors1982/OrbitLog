package com.orbitlog.cosmos.domain

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CatalogParserTest {

    private fun assetFile(name: String): File {
        val direct = File("src/main/assets/$name")
        if (direct.exists()) return direct
        val fromRoot = File("app/src/main/assets/$name")
        if (fromRoot.exists()) return fromRoot
        error("Asset file not found: $name (cwd=${File(".").absolutePath})")
    }

    @Test
    fun bundledBrightStarsCatalogHasZeroCorruptOrOutOfRangeRows() {
        val stars = assetFile("bright_stars.tsv").inputStream().use { CatalogParser.parseBrightStars(it) }
        assertTrue("Expected at least 250 bright stars, got ${stars.size}", stars.size >= 250)

        for (s in stars) {
            assertTrue(s.raDeg.isFinite() && s.raDeg in 0.0..359.9999)
            assertTrue(s.decDeg.isFinite() && s.decDeg in -90.0..90.0)
            assertTrue(s.vmag.isFinite() && s.vmag in -2.0..6.0)
            assertTrue(s.bvColorIndex.isFinite() && s.bvColorIndex in -0.5..3.0)
            assertTrue(s.nameEn.isNotBlank() && s.nameLv.isNotBlank())
        }

        val sirius = stars.firstOrNull { it.id == "Sirius" }
        assertNotNull(sirius)
        assertEquals(-1.46, sirius!!.vmag, 0.01)
        assertEquals("Sīriuss", sirius.nameLv)

        val polaris = stars.firstOrNull { it.id == "Polaris" }
        assertNotNull(polaris)
        assertTrue(polaris!!.decDeg > 89.0)
        assertEquals("Polārzvaigzne", polaris.nameLv)

        // Ensure no duplicate IDs and no accidental duplicate stars (Alpha Cen A/B is the only visual pair within 0.05°)
        assertEquals("Star IDs must be unique", stars.size, stars.map { it.id }.toSet().size)
        val sham = stars.firstOrNull { it.id == "AlphaSge" }
        assertNotNull("Sham must use AlphaSge ID", sham)
        for (i in stars.indices) {
            for (j in i + 1 until stars.size) {
                val a = stars[i]
                val b = stars[j]
                val sameCoord = kotlin.math.abs(a.raDeg - b.raDeg) < 0.01 && kotlin.math.abs(a.decDeg - b.decDeg) < 0.01
                val isAlphaCenPair = setOf(a.id, b.id) == setOf("RigilKent", "AlphaCenB")
                assertFalse("Duplicate star coordinates: ${a.id} vs ${b.id}", sameCoord && !isAlphaCenPair)
            }
        }
    }

    @Test
    fun bundledMessierCatalogContainsAll110MessierObjectsWithValidCoordinates() {
        val dsos = assetFile("messier_dso.tsv").inputStream().use { CatalogParser.parseDeepSkyObjects(it) }
        val messier = dsos.filter { it.isMessier }
        assertEquals("Must contain all 110 Messier objects", 110, messier.size)

        val ids = messier.map { it.id }.toSet()
        for (n in 1..110) {
            assertTrue("Missing Messier object M$n", "M$n" in ids)
        }

        for (d in dsos) {
            assertTrue(d.raDeg.isFinite() && d.raDeg in 0.0..359.9999)
            assertTrue(d.decDeg.isFinite() && d.decDeg in -90.0..90.0)
            assertTrue(d.mag.isFinite() && d.mag in 0.0..15.0)
            assertTrue(d.sizeArcmin.isFinite() && d.sizeArcmin > 0.0)
            assertTrue(d.commonNameEn.isNotBlank() && d.commonNameLv.isNotBlank())
        }

        // Verify negative-zero declination bug is fixed for M2 (-0° 49' = -0.8167°) and M77 (-0° 01')
        val m2 = dsos.first { it.id == "M2" }
        assertTrue("M2 declination must be negative (-0.8167°), got ${m2.decDeg}", m2.decDeg < -0.5)
        val m77 = dsos.first { it.id == "M77" }
        assertTrue("M77 declination must be negative (-0.0167°), got ${m77.decDeg}", m77.decDeg < 0.0)

        // Verify extra NGC/Caldwell objects bundled
        assertTrue(dsos.size >= 120)
    }

    @Test
    fun bundledConstellationLinesHaveValidCoordinatesAndMajorSkyCoverage() {
        val lines = assetFile("constellation_lines.tsv").inputStream().use { CatalogParser.parseConstellationLines(it) }
        assertTrue("Expected >= 200 constellation segments, got ${lines.size}", lines.size >= 200)
        val codes = lines.map { it.code }.toSet()
        assertTrue(codes.size >= 30)
        assertTrue("UMa" in codes && "Ori" in codes && "Cas" in codes && "Cru" in codes)

        for (seg in lines) {
            assertTrue(seg.ra1Deg in 0.0..359.9999 && seg.ra2Deg in 0.0..359.9999)
            assertTrue(seg.dec1Deg in -90.0..90.0 && seg.dec2Deg in -90.0..90.0)
            assertTrue(seg.nameEn.isNotBlank() && seg.nameLv.isNotBlank())
        }
    }

    @Test
    fun bundledDefaultTlesPassStrictNoradChecksumVerification() {
        val raw = assetFile("default_tles.txt").readText(Charsets.UTF_8)
        val tles = SatellitePassEngine.parseTleCatalog(raw)
        assertTrue("Expected at least 6 bundled TLEs, got ${tles.size}", tles.size >= 6)

        val noradIds = tles.map { it.noradId }.toSet()
        assertTrue("ISS (25544) must be bundled", 25544 in noradIds)
        assertTrue("Tiangong CSS (48274) must be bundled", 48274 in noradIds)
        assertTrue("HST (20580) must be bundled", 20580 in noradIds)
        assertTrue("NOAA-20 (43013) must be bundled", 43013 in noradIds)
        assertTrue("Sentinel-2A (40697) must be bundled", 40697 in noradIds)

        for (t in tles) {
            assertTrue(SatellitePassEngine.verifyLineChecksum(t.line1))
            assertTrue(SatellitePassEngine.verifyLineChecksum(t.line2))
        }
    }

    @Test
    fun demoGeneratorAndExportersProduceValidSafeOutputs() {
        val demoObs = OrbitDemoGenerator.generateDemoObservations()
        assertEquals(10, demoObs.size)
        assertTrue(demoObs.all { it.isDemo })

        val messierCount = demoObs.map { it.targetId }.filter { it.startsWith("M") && it.drop(1).toIntOrNull() in 1..110 }.distinct().size
        assertEquals(8, messierCount)

        val jsonStr = ObservationExporter.toJson(demoObs, messierCount)
        val parsed = JSONObject(jsonStr)
        assertEquals("orbitlog_observations_v1", parsed.getString("schema"))
        assertEquals(8, parsed.getInt("messierMarathonCount"))
        assertEquals(10, parsed.getJSONArray("observations").length())

        // Verify formula-injection protection in CSV export
        val dangerous = demoObs.first().copy(notes = "=CMD|' /C calc'!A0")
        val csv = ObservationExporter.toCsv(listOf(dangerous))
        assertTrue(csv.contains("'=CMD"))
        assertFalse(csv.contains(",=CMD"))

        val md = ObservationExporter.toMarkdown(demoObs, messierCount)
        assertTrue(md.contains("# OrbitLog Astronomical Observation Logbook"))
        assertTrue(md.contains("8 / 110"))
    }
}
