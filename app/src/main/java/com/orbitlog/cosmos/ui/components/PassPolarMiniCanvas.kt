package com.orbitlog.cosmos.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.orbitlog.cosmos.domain.HorizontalCoords
import com.orbitlog.cosmos.ui.theme.LocalNightVisionRed
import com.orbitlog.cosmos.ui.theme.OrbitColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Compact polar sky-track diagram showing AOS -> Peak -> LOS trajectory of a satellite pass.
 */
@Composable
fun PassPolarMiniCanvas(
    trackPoints: List<HorizontalCoords>,
    isSunlit: Boolean,
    modifier: Modifier = Modifier
) {
    val nightRed = LocalNightVisionRed.current

    Canvas(modifier = modifier.size(72.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = minOf(size.width, size.height) * 0.44f

        val gridCol = if (nightRed) OrbitColors.NightRedBorder else OrbitColors.OledBorder
        val arcCol = when {
            nightRed -> OrbitColors.NightRedPrimary
            isSunlit -> OrbitColors.SolarAmber
            else -> OrbitColors.StarlightIndigo
        }

        drawCircle(color = Color.Black, radius = r, center = Offset(cx, cy))
        drawCircle(color = gridCol, radius = r, center = Offset(cx, cy), style = Stroke(1.4f))
        drawCircle(color = gridCol.copy(alpha = 0.6f), radius = r * 0.5f, center = Offset(cx, cy), style = Stroke(1f))
        // North tick at top rim (matches SkyDomeCanvas sky-view: N top, E left, W right)
        drawLine(
            color = if (nightRed) OrbitColors.NightRedPrimary else OrbitColors.StarlightIndigo,
            start = Offset(cx, cy - r - 3f),
            end = Offset(cx, cy - r + 4f),
            strokeWidth = 2f
        )

        fun toPt(h: HorizontalCoords): Offset {
            val dist = ((90.0 - h.altitudeDeg.coerceIn(0.0, 90.0)) / 90.0) * r
            val azRad = h.azimuthDeg * PI / 180.0
            return Offset(
                x = cx - (dist * sin(azRad)).toFloat(),
                y = cy - (dist * cos(azRad)).toFloat()
            )
        }

        if (trackPoints.size >= 2) {
            for (i in 0 until trackPoints.lastIndex) {
                drawLine(
                    color = arcCol,
                    start = toPt(trackPoints[i]),
                    end = toPt(trackPoints[i + 1]),
                    strokeWidth = 2.6f
                )
            }
            val startPt = toPt(trackPoints.first())
            val endPt = toPt(trackPoints.last())
            drawCircle(color = if (nightRed) OrbitColors.NightRedBright else OrbitColors.AuroraEmerald, radius = 3.2f, center = startPt)
            drawCircle(color = arcCol, radius = 2.8f, center = endPt)
        }
    }
}
