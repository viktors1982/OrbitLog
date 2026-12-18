package com.orbitlog.cosmos.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object OrbitFormatUtils {

    private val TIME_HM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val DATE_HM: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM dd HH:mm", Locale.US)

    fun formatLocalTimeHm(epochMs: Long?): String {
        if (epochMs == null) return "—"
        return Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(TIME_HM)
    }

    fun formatLocalDateTime(epochMs: Long): String =
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(DATE_HM)

    fun formatDurationMinutes(minutes: Int): String {
        if (minutes <= 0) return "0h 00m"
        val h = minutes / 60
        val m = minutes % 60
        return String.format(Locale.US, "%dh %02dm", h, m)
    }

    fun formatDurationSeconds(seconds: Long): String {
        val clamped = seconds.coerceAtLeast(0L)
        val m = clamped / 60L
        val s = clamped % 60L
        return String.format(Locale.US, "%dm %02ds", m, s)
    }

    fun formatCoords(latDeg: Double, lonDeg: Double): String {
        val latDir = if (latDeg >= 0.0) "N" else "S"
        val lonDir = if (lonDeg >= 0.0) "E" else "W"
        return String.format(Locale.US, "%.4f°%s, %.4f°%s", abs(latDeg), latDir, abs(lonDeg), lonDir)
    }

    fun formatAzimuthCardinal(azDeg: Double, isLatvian: Boolean = false): String {
        val dirsEn = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val dirsLv = arrayOf("Z", "ZA", "A", "DA", "D", "DR", "R", "ZR")
        val idx = (((azDeg % 360.0) + 360.0) % 360.0 / 45.0).roundToInt() % 8
        val label = if (isLatvian) dirsLv[idx] else dirsEn[idx]
        return String.format(Locale.US, "%.0f° %s", ((azDeg % 360.0) + 360.0) % 360.0, label)
    }

    fun formatAltitude(altDeg: Double): String =
        String.format(Locale.US, "%+.1f°", altDeg)

    fun formatLatSignedHemisphere(latDeg: Double, isLatvian: Boolean = false): String {
        val hemi = if (latDeg >= 0.0) {
            if (isLatvian) "Z" else "N"
        } else {
            if (isLatvian) "D" else "S"
        }
        return String.format(Locale.US, "%.1f°%s", abs(latDeg), hemi)
    }

    fun formatHoursOffset(offsetHours: Float, isLatvian: Boolean = false): String {
        val rounded = (offsetHours * 4f).roundToInt() / 4f
        return when {
            abs(rounded) < 0.05f -> if (isLatvian) "Tiešraide (0h)" else "Live (0h)"
            rounded > 0f -> String.format(Locale.US, "+%.2fh", rounded)
            else -> String.format(Locale.US, "%.2fh", rounded)
        }
    }
}
