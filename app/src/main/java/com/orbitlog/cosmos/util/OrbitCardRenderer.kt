package com.orbitlog.cosmos.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import com.orbitlog.cosmos.data.model.BrightStar
import com.orbitlog.cosmos.data.model.ConstellationSegment
import com.orbitlog.cosmos.data.model.ObserverLocation
import com.orbitlog.cosmos.domain.AstronomyEphemerisEngine
import com.orbitlog.cosmos.domain.AuroraForecast
import com.orbitlog.cosmos.domain.MoonEphemeris
import com.orbitlog.cosmos.domain.SatellitePass
import com.orbitlog.cosmos.domain.TwilightSummary
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Renders a crisp 1080×1350 OLED Pure Black Observatory Brief Card PNG:
 * - Supports both Starlight Indigo (#818CF8) and Astronomer Night-Vision Red (#FF1744)
 * - Mini stereographic zenith Sky Dome with tonight's visible constellations & bright stars
 * - Dark Sky Window / White Nights alert + Moon phase illumination
 * - 57°N / Local Geomagnetic Aurora Oval Kp gauge & tier
 * - Next Visible ISS / Satellite Pass + Messier Marathon (X / 110) counter
 */
object OrbitCardRenderer {

    fun renderToFile(
        context: Context,
        location: ObserverLocation,
        epochMillis: Long,
        stars: List<BrightStar>,
        constellations: List<ConstellationSegment>,
        twilight: TwilightSummary,
        moon: MoonEphemeris,
        aurora: AuroraForecast,
        nextPass: SatellitePass?,
        messierCount: Int,
        nightVisionRed: Boolean = false
    ): File {
        val width = 1080
        val height = 1350
        val bmp = createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val accent = if (nightVisionRed) "#FF1744".toColorInt() else "#818CF8".toColorInt()
        val accentSoft = if (nightVisionRed) "#FF5252".toColorInt() else "#C7D2FE".toColorInt()
        val emerald = if (nightVisionRed) "#D50000".toColorInt() else "#34D399".toColorInt()
        val amber = if (nightVisionRed) "#FF1744".toColorInt() else "#FBBF24".toColorInt()
        val muted = if (nightVisionRed) "#B71C1C".toColorInt() else "#94A3B8".toColorInt()
        val textWhite = if (nightVisionRed) "#FF5252".toColorInt() else "#F1F5F9".toColorInt()
        val borderCol = if (nightVisionRed) "#38000A".toColorInt() else "#1E2547".toColorInt()
        val cardCol = if (nightVisionRed) "#0C0002".toColorInt() else "#090B14".toColorInt()

        canvas.drawColor(Color.BLACK)
        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                intArrayOf(
                    if (nightVisionRed) "#140004".toColorInt() else "#0D1025".toColorInt(),
                    Color.BLACK,
                    if (nightVisionRed) "#0A0002".toColorInt() else "#070914".toColorInt()
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardCol }
        val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderCol
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }

        val dateStr = Instant.ofEpochMilli(epochMillis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US))

        // Header
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 36f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.14f
        }
        canvas.drawText("ORBITLOG // NIGHT-SKY BRIEF", 64f, 86f, brandPaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            textSize = 23f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText(
            "${location.label}  ·  ${OrbitFormatUtils.formatCoords(location.latitudeDeg, location.longitudeDeg)}  ·  $dateStr",
            64f, 126f, subPaint
        )

        // Section 1: Mini Stereographic Sky Dome
        val domeCard = RectF(64f, 156f, width - 64f, 676f)
        canvas.drawRoundRect(domeCard, 28f, 28f, cardFill)
        canvas.drawRoundRect(domeCard, 28f, 28f, cardStroke)

        val cx = width / 2f
        val cy = 416f
        val domeR = 224f

        val domeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        canvas.drawCircle(cx, cy, domeR, domeBg)

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderCol
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawCircle(cx, cy, domeR, gridPaint)
        canvas.drawCircle(cx, cy, domeR * 0.577f, gridPaint) // ~30 deg alt
        canvas.drawCircle(cx, cy, domeR * 0.268f, gridPaint) // ~60 deg alt

        val jd = AstronomyEphemerisEngine.epochMillisToJulianDate(epochMillis)
        fun project(altDeg: Double, azDeg: Double): Pair<Float, Float>? {
            if (altDeg < 0.0) return null
            val zenithRad = ((90.0 - altDeg) * PI / 180.0).coerceIn(0.0, PI / 2.0)
            val rNorm = tan(zenithRad / 2.0).toFloat()
            val azRad = (azDeg * PI / 180.0)
            // Sky-view orientation: N top, E left, S bottom, W right
            val x = cx - (domeR * rNorm * sin(azRad)).toFloat()
            val y = cy - (domeR * rNorm * cos(azRad)).toFloat()
            return x to y
        }

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (nightVisionRed) "#5A0012".toColorInt() else "#2C3566".toColorInt()
            strokeWidth = 1.6f
        }
        for (seg in constellations) {
            val h1 = AstronomyEphemerisEngine.equatorialToHorizontal(seg.ra1Deg, seg.dec1Deg, location.latitudeDeg, location.longitudeDeg, jd, false)
            val h2 = AstronomyEphemerisEngine.equatorialToHorizontal(seg.ra2Deg, seg.dec2Deg, location.latitudeDeg, location.longitudeDeg, jd, false)
            if (h1.altitudeDeg > 0.0 && h2.altitudeDeg > 0.0) {
                val p1 = project(h1.altitudeDeg, h1.azimuthDeg)
                val p2 = project(h2.altitudeDeg, h2.azimuthDeg)
                if (p1 != null && p2 != null) {
                    canvas.drawLine(p1.first, p1.second, p2.first, p2.second, linePaint)
                }
            }
        }

        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (star in stars) {
            val h = AstronomyEphemerisEngine.equatorialToHorizontal(star.raDeg, star.decDeg, location.latitudeDeg, location.longitudeDeg, jd, false)
            val p = project(h.altitudeDeg, h.azimuthDeg) ?: continue
            val radius = (4.2 - star.vmag * 0.65).coerceIn(1.2, 4.8).toFloat()
            starPaint.color = if (nightVisionRed) {
                accentSoft
            } else {
                bvToColorInt(star.bvColorIndex)
            }
            canvas.drawCircle(p.first, p.second, radius, starPaint)
        }

        // Cardinal compass labels
        val compassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 22f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("N", cx, cy - domeR - 10f, compassPaint)
        canvas.drawText("S", cx, cy + domeR + 24f, compassPaint)
        canvas.drawText("E", cx - domeR - 20f, cy + 8f, compassPaint)
        canvas.drawText("W", cx + domeR + 20f, cy + 8f, compassPaint)

        // Section 2: Ephemeris & Moon (Two side-by-side cards)
        val leftCard = RectF(64f, 704f, 526f, 956f)
        val rightCard = RectF(554f, 704f, width - 64f, 956f)
        canvas.drawRoundRect(leftCard, 24f, 24f, cardFill)
        canvas.drawRoundRect(leftCard, 24f, 24f, cardStroke)
        canvas.drawRoundRect(rightCard, 24f, 24f, cardFill)
        canvas.drawRoundRect(rightCard, 24f, 24f, cardStroke)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            textSize = 20f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textWhite
            textSize = 36f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentSoft
            textSize = 22f
        }

        canvas.drawText("DARK SKY WINDOW", 96f, 752f, labelPaint)
        val darkHeadline = when {
            twilight.isMidnightSun -> "Midnight Sun"
            twilight.isWhiteNight -> "White Nights"
            else -> OrbitFormatUtils.formatDurationMinutes(twilight.trueDarkSkyDurationMinutes)
        }
        canvas.drawText(darkHeadline, 96f, 814f, valuePaint)
        canvas.drawText(
            "Astro: ${OrbitFormatUtils.formatLocalTimeHm(twilight.astroTwilight.startEpochMs)} – ${OrbitFormatUtils.formatLocalTimeHm(twilight.astroTwilight.endEpochMs)}",
            96f, 864f, detailPaint
        )
        canvas.drawText(
            String.format(Locale.US, "Min Sun Alt: %.1f°", twilight.minSunAltitudeDeg),
            96f, 912f, subPaint
        )

        canvas.drawText("MOON & MESSIER", 586f, 752f, labelPaint)
        canvas.drawText(String.format(Locale.US, "%.0f%% Lit", moon.illuminationPct), 586f, 814f, valuePaint)
        canvas.drawText(
            String.format(Locale.US, "Age %.1fd · Alt %.0f°", moon.lunarAgeDays, moon.horizontal.altitudeDeg),
            586f, 864f, detailPaint
        )
        canvas.drawText("Messier Marathon: $messierCount / 110", 586f, 912f, subPaint)

        // Section 3: Aurora Oval & Next Satellite Pass
        val bottomCard = RectF(64f, 984f, width - 64f, 1246f)
        canvas.drawRoundRect(bottomCard, 28f, 28f, cardFill)
        canvas.drawRoundRect(bottomCard, 28f, 28f, cardStroke)

        canvas.drawText("GEOMAGNETIC AURORA & SATELLITE PASS", 96f, 1034f, labelPaint)

        val auroraColor = if (aurora.kpIndex >= 5.0) emerald else accent
        val kpPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = auroraColor
            textSize = 44f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(
            String.format(Locale.US, "Kp %.1f (%s) · %s", aurora.kpIndex, aurora.gScale.code, aurora.visibilityTier.name.replace('_', ' ')),
            96f, 1098f, kpPaint
        )

        val passText = if (nextPass != null) {
            val tag = if (nextPass.isVisiblySunlit) "SUNLIT" else "PASS"
            String.format(
                Locale.US,
                "Next %s [%s]: %s · Max %.0f° (%s)",
                nextPass.satelliteName,
                tag,
                OrbitFormatUtils.formatLocalDateTime(nextPass.aosEpochMs),
                nextPass.maxElevationDeg,
                OrbitFormatUtils.formatAzimuthCardinal(nextPass.maxAzimuthDeg)
            )
        } else {
            "No satellite passes >10° in next 72h"
        }
        val passPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (nextPass?.isVisiblySunlit == true) amber else textWhite
            textSize = 25f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(passText, 96f, 1164f, passPaint)

        val mlatStr = OrbitFormatUtils.formatLatSignedHemisphere(aurora.geomagneticLatDeg, isLatvian = false)
        val ovalSigned = if (aurora.geomagneticLatDeg >= 0.0) aurora.ovalEquatorwardBoundaryMlatDeg else -aurora.ovalEquatorwardBoundaryMlatDeg
        val ovalStr = OrbitFormatUtils.formatLatSignedHemisphere(ovalSigned, isLatvian = false)
        canvas.drawText(
            "Geomagnetic Lat $mlatStr · Auroral Oval Edge $ovalStr",
            96f, 1212f, subPaint
        )

        // Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            textSize = 21f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        canvas.drawText("OrbitLog v1.0.0 · Log Suite · Offline-First Astronomy Observatory", 64f, 1304f, footerPaint)

        val cardsDir = File(context.cacheDir, "cards").apply { mkdirs() }
        val file = File(cardsDir, "orbitlog_sky_card_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
        return file
    }

    fun bvToColorInt(bv: Double): Int = when {
        bv < -0.10 -> "#9BB2FF".toColorInt()
        bv < 0.15 -> "#CAD7FF".toColorInt()
        bv < 0.45 -> "#F8F7FF".toColorInt()
        bv < 0.85 -> "#FFF4EA".toColorInt()
        bv < 1.35 -> "#FFD2A1".toColorInt()
        else -> "#FFAD6B".toColorInt()
    }
}
