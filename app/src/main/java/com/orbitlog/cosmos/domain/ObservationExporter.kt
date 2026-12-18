package com.orbitlog.cosmos.domain

import com.orbitlog.cosmos.data.local.ObservationEntity
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Exports OrbitLog observation logbook to JSON, formula-safe RFC-4180 CSV, and Markdown.
 */
object ObservationExporter {

    private val ISO_FMT: DateTimeFormatter = DateTimeFormatter.ISO_INSTANT

    fun toJson(observations: List<ObservationEntity>, messierUniqueCount: Int): String {
        val root = JSONObject()
        root.put("schema", "orbitlog_observations_v1")
        root.put("exportedAtUtc", ISO_FMT.format(Instant.now()))
        root.put("messierMarathonCount", messierUniqueCount)
        root.put("messierMarathonTotal", 110)
        val arr = JSONArray()
        for (obs in observations) {
            arr.put(
                JSONObject().apply {
                    put("id", obs.id)
                    put("targetId", obs.targetId)
                    put("targetName", obs.targetName)
                    put("targetType", obs.targetType)
                    put("timestampUtc", ISO_FMT.format(Instant.ofEpochMilli(obs.timestampMs)))
                    put("observerLatDeg", obs.observerLatDeg)
                    put("observerLonDeg", obs.observerLonDeg)
                    put("locationLabel", obs.locationLabel)
                    put("bortleClass", obs.bortleClass)
                    put("seeingRating", obs.seeingRating)
                    put("transparencyRating", obs.transparencyRating)
                    put("opticEquipment", obs.opticEquipment)
                    put("notes", obs.notes)
                    put("isDemo", obs.isDemo)
                }
            )
        }
        root.put("observations", arr)
        return root.toString(2)
    }

    fun toCsv(observations: List<ObservationEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("timestamp_utc,target_id,target_name,target_type,lat_deg,lon_deg,site,bortle,seeing_5,transparency_5,optics,notes")
        for (obs in observations) {
            val cols = listOf(
                ISO_FMT.format(Instant.ofEpochMilli(obs.timestampMs)),
                obs.targetId,
                obs.targetName,
                obs.targetType,
                String.format(Locale.US, "%.4f", obs.observerLatDeg),
                String.format(Locale.US, "%.4f", obs.observerLonDeg),
                obs.locationLabel,
                obs.bortleClass.toString(),
                obs.seeingRating.toString(),
                obs.transparencyRating.toString(),
                obs.opticEquipment,
                obs.notes
            )
            sb.appendLine(cols.joinToString(",") { escapeFormulaSafeCsv(it) })
        }
        return sb.toString()
    }

    fun toMarkdown(observations: List<ObservationEntity>, messierUniqueCount: Int): String {
        val sb = StringBuilder()
        sb.appendLine("# OrbitLog Astronomical Observation Logbook")
        sb.appendLine()
        sb.appendLine("- **Exported (UTC):** ${ISO_FMT.format(Instant.now())}")
        sb.appendLine("- **Messier Marathon Progress:** $messierUniqueCount / 110")
        sb.appendLine("- **Total Logged Sessions:** ${observations.size}")
        sb.appendLine()
        sb.appendLine("| UTC Date | Target | Type | Site | Bortle | Seeing | Transp. | Optics | Notes |")
        sb.appendLine("|---|---|---|---|---|---|---|---|---|")
        val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneOffset.UTC)
        for (obs in observations) {
            val dt = dateFmt.format(Instant.ofEpochMilli(obs.timestampMs))
            val safeName = obs.targetName.replace("|", "/")
            val safeSite = obs.locationLabel.replace("|", "/")
            val safeOptics = obs.opticEquipment.replace("|", "/")
            val safeNotes = obs.notes.replace("|", "/").replace("\n", " ")
            sb.appendLine(
                "| $dt | ${obs.targetId} — $safeName | ${obs.targetType} | $safeSite | B${obs.bortleClass} | ${obs.seeingRating}/5 | ${obs.transparencyRating}/5 | $safeOptics | $safeNotes |"
            )
        }
        return sb.toString()
    }

    private fun escapeFormulaSafeCsv(value: String): String {
        val sanitized = if (value.isNotEmpty() && value[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$value"
        } else {
            value
        }
        return if (sanitized.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + sanitized.replace("\"", "\"\"") + "\""
        } else {
            sanitized
        }
    }
}
