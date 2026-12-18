package com.orbitlog.cosmos.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.orbitlog.cosmos.domain.AuroraForecast
import com.orbitlog.cosmos.ui.theme.LocalNightVisionRed
import com.orbitlog.cosmos.ui.theme.OrbitColors
import kotlin.math.abs

/**
 * Polar Geomagnetic Auroral Oval Canvas:
 * Plots concentric geomagnetic latitude rings (80°, 70°, 60°, 50°, 40°), the expanding
 * Kp-driven auroral oval band + 4.5° northern horizon visibility skirt, and the observer's
 * live geomagnetic latitude marker (e.g. Riga 54.8°N mlat).
 */
@Composable
fun AuroraOvalCanvas(
    forecast: AuroraForecast,
    siteLabel: String,
    modifier: Modifier = Modifier
) {
    val nightRed = LocalNightVisionRed.current

    val labelPaint = remember(nightRed) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 20f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            color = (if (nightRed) OrbitColors.NightRedMuted else OrbitColors.SlateMuted).toArgb()
        }
    }
    val sitePaint = remember(nightRed) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 22f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            color = (if (nightRed) OrbitColors.NightRedBright else Color.White).toArgb()
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.25f)
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxR = minOf(size.width, size.height) * 0.44f

        // Map geomagnetic latitude [90° -> 0, 40° -> maxR]
        fun mlatToRadius(mlatDeg: Double): Float {
            val colat = (90.0 - abs(mlatDeg).coerceIn(40.0, 90.0)) / 50.0
            return (colat * maxR).toFloat()
        }

        drawCircle(color = Color.Black, radius = maxR, center = Offset(cx, cy))

        val ovalOuterR = mlatToRadius(forecast.ovalEquatorwardBoundaryMlatDeg)
        val ovalInnerR = mlatToRadius((forecast.ovalEquatorwardBoundaryMlatDeg + 7.5).coerceAtMost(84.0))
        val horizonR = mlatToRadius((forecast.ovalEquatorwardBoundaryMlatDeg - 4.5).coerceAtLeast(42.0))

        val auroraPrimary = if (nightRed) OrbitColors.NightRedPrimary else OrbitColors.AuroraEmerald
        val auroraOuter = if (nightRed) OrbitColors.NightRedDeep else OrbitColors.StarlightIndigo

        // Horizon visibility skirt
        drawCircle(
            color = auroraOuter.copy(alpha = 0.14f),
            radius = horizonR,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = auroraOuter.copy(alpha = 0.55f),
            radius = horizonR,
            center = Offset(cx, cy),
            style = Stroke(
                width = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            )
        )

        // Glowing active auroral oval band
        val ringThickness = (ovalOuterR - ovalInnerR).coerceAtLeast(10f)
        val midR = (ovalOuterR + ovalInnerR) / 2f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.Transparent,
                    auroraPrimary.copy(alpha = (0.28f + forecast.kpIndex.toFloat() * 0.055f).coerceAtMost(0.85f)),
                    auroraPrimary.copy(alpha = 0.15f)
                ),
                center = Offset(cx, cy),
                radius = ovalOuterR.coerceAtLeast(1f)
            ),
            radius = midR,
            center = Offset(cx, cy),
            style = Stroke(width = ringThickness)
        )

        // Concentric geomagnetic latitude grid rings
        val hemiSuffix = if (forecast.geomagneticLatDeg >= 0.0) "°N" else "°S"
        val gridCol = if (nightRed) OrbitColors.NightRedBorder else OrbitColors.OledBorder
        for (mlat in listOf(80.0, 70.0, 60.0, 50.0, 40.0)) {
            val r = mlatToRadius(mlat)
            drawCircle(color = gridCol, radius = r, center = Offset(cx, cy), style = Stroke(1.3f))
            drawContext.canvas.nativeCanvas.drawText("${mlat.toInt()}$hemiSuffix", cx, cy - r + 18f, labelPaint)
        }

        // Geomagnetic pole cross
        drawCircle(color = auroraPrimary, radius = 4f, center = Offset(cx, cy))

        // Observer geomagnetic position marker (keep label cleanly inside canvas bounds)
        val obsR = mlatToRadius(forecast.geomagneticLatDeg)
        val obsPt = Offset(cx + obsR * 0.45f, cy + obsR * 0.89f)
        val markerCol = if (nightRed) OrbitColors.NightRedBright else OrbitColors.SolarAmber
        drawCircle(color = markerCol.copy(alpha = 0.30f), radius = 14f, center = obsPt)
        drawCircle(color = markerCol, radius = 6.5f, center = obsPt)
        val textW = sitePaint.measureText(siteLabel)
        val labelX = if (obsPt.x + 12f + textW <= size.width - 8f) {
            obsPt.x + 12f
        } else {
            (obsPt.x - 12f - textW).coerceAtLeast(8f)
        }
        drawContext.canvas.nativeCanvas.drawText(siteLabel, labelX, obsPt.y + 6f, sitePaint)
    }
}
