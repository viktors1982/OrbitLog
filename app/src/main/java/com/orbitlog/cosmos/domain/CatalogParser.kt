package com.orbitlog.cosmos.domain

import com.orbitlog.cosmos.data.model.BrightStar
import com.orbitlog.cosmos.data.model.ConstellationSegment
import com.orbitlog.cosmos.data.model.DeepSkyObject
import com.orbitlog.cosmos.data.model.DsoType
import java.io.InputStream

/**
 * Pure-Kotlin parsers for bundled CC0 astronomy TSV catalogs (`bright_stars.tsv`,
 * `messier_dso.tsv`, `constellation_lines.tsv`). Validates all coordinate ranges so no
 * NaN or out-of-range coordinates can ever propagate to rendering or ephemeris math.
 */
object CatalogParser {

    fun parseBrightStars(input: InputStream): List<BrightStar> =
        parseBrightStarsText(input.bufferedReader(Charsets.UTF_8).use { it.readText() })

    fun parseBrightStarsText(tsv: String): List<BrightStar> {
        val result = ArrayList<BrightStar>(420)
        tsv.lineSequence().forEachIndexed { idx, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || (idx == 0 && line.startsWith("id\t"))) return@forEachIndexed
            val parts = line.split('\t')
            if (parts.size < 8) return@forEachIndexed
            val id = parts[0].trim()
            val nameEn = parts[1].trim()
            val nameLv = parts[2].trim()
            val constellation = parts[3].trim()
            val ra = parts[4].trim().toDoubleOrNull() ?: return@forEachIndexed
            val dec = parts[5].trim().toDoubleOrNull() ?: return@forEachIndexed
            val vmag = parts[6].trim().toDoubleOrNull() ?: return@forEachIndexed
            val bv = parts[7].trim().toDoubleOrNull() ?: return@forEachIndexed
            if (id.isEmpty() || nameEn.isEmpty() || !isValidCoordinate(ra, dec) || !vmag.isFinite() || !bv.isFinite()) {
                return@forEachIndexed
            }
            result.add(
                BrightStar(
                    id = id,
                    nameEn = nameEn,
                    nameLv = nameLv.ifEmpty { nameEn },
                    constellation = constellation,
                    raDeg = ra,
                    decDeg = dec,
                    vmag = vmag,
                    bvColorIndex = bv
                )
            )
        }
        return result
    }

    fun parseDeepSkyObjects(input: InputStream): List<DeepSkyObject> =
        parseDeepSkyObjectsText(input.bufferedReader(Charsets.UTF_8).use { it.readText() })

    fun parseDeepSkyObjectsText(tsv: String): List<DeepSkyObject> {
        val result = ArrayList<DeepSkyObject>(130)
        tsv.lineSequence().forEachIndexed { idx, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || (idx == 0 && line.startsWith("id\t"))) return@forEachIndexed
            val parts = line.split('\t')
            if (parts.size < 9) return@forEachIndexed
            val id = parts[0].trim()
            val nameEn = parts[1].trim()
            val nameLv = parts[2].trim()
            val type = runCatching { DsoType.valueOf(parts[3].trim()) }.getOrNull() ?: return@forEachIndexed
            val constellation = parts[4].trim()
            val ra = parts[5].trim().toDoubleOrNull() ?: return@forEachIndexed
            val dec = parts[6].trim().toDoubleOrNull() ?: return@forEachIndexed
            val mag = parts[7].trim().toDoubleOrNull() ?: return@forEachIndexed
            val sizeArcmin = parts[8].trim().toDoubleOrNull() ?: return@forEachIndexed
            if (id.isEmpty() || nameEn.isEmpty() || !isValidCoordinate(ra, dec) || !mag.isFinite() || !sizeArcmin.isFinite() || sizeArcmin <= 0.0) {
                return@forEachIndexed
            }
            result.add(
                DeepSkyObject(
                    id = id,
                    commonNameEn = nameEn,
                    commonNameLv = nameLv.ifEmpty { nameEn },
                    type = type,
                    constellation = constellation,
                    raDeg = ra,
                    decDeg = dec,
                    mag = mag,
                    sizeArcmin = sizeArcmin
                )
            )
        }
        return result
    }

    fun parseConstellationLines(input: InputStream): List<ConstellationSegment> =
        parseConstellationLinesText(input.bufferedReader(Charsets.UTF_8).use { it.readText() })

    fun parseConstellationLinesText(tsv: String): List<ConstellationSegment> {
        val result = ArrayList<ConstellationSegment>(300)
        tsv.lineSequence().forEachIndexed { idx, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || (idx == 0 && line.startsWith("constellationCode\t"))) return@forEachIndexed
            val parts = line.split('\t')
            if (parts.size < 7) return@forEachIndexed
            val code = parts[0].trim()
            val nameEn = parts[1].trim()
            val nameLv = parts[2].trim()
            val ra1 = parts[3].trim().toDoubleOrNull() ?: return@forEachIndexed
            val dec1 = parts[4].trim().toDoubleOrNull() ?: return@forEachIndexed
            val ra2 = parts[5].trim().toDoubleOrNull() ?: return@forEachIndexed
            val dec2 = parts[6].trim().toDoubleOrNull() ?: return@forEachIndexed
            if (code.isEmpty() || !isValidCoordinate(ra1, dec1) || !isValidCoordinate(ra2, dec2)) {
                return@forEachIndexed
            }
            result.add(
                ConstellationSegment(
                    code = code,
                    nameEn = nameEn,
                    nameLv = nameLv.ifEmpty { nameEn },
                    ra1Deg = ra1,
                    dec1Deg = dec1,
                    ra2Deg = ra2,
                    dec2Deg = dec2
                )
            )
        }
        return result
    }

    private fun isValidCoordinate(raDeg: Double, decDeg: Double): Boolean {
        return raDeg.isFinite() && decDeg.isFinite() &&
            raDeg >= 0.0 && raDeg < 360.0 &&
            decDeg >= -90.0 && decDeg <= 90.0
    }
}
