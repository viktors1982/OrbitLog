package com.orbitlog.cosmos.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import com.orbitlog.cosmos.data.model.BrightStar
import com.orbitlog.cosmos.data.model.ConstellationSegment
import com.orbitlog.cosmos.data.model.DeepSkyObject
import com.orbitlog.cosmos.data.model.ObserverLocation
import com.orbitlog.cosmos.domain.AstronomyEphemerisEngine
import com.orbitlog.cosmos.domain.HorizontalCoords
import com.orbitlog.cosmos.domain.MoonEphemeris
import com.orbitlog.cosmos.domain.PlanetEphemeris
import com.orbitlog.cosmos.domain.SunEphemeris
import com.orbitlog.cosmos.ui.theme.LocalNightVisionRed
import com.orbitlog.cosmos.ui.theme.OrbitColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

private data class ProjectedStar(
    val star: BrightStar,
    val horizontal: HorizontalCoords
)

private data class ProjectedSegment(
    val h1: HorizontalCoords,
    val h2: HorizontalCoords
)

private data class ProjectedDso(
    val dso: DeepSkyObject,
    val horizontal: HorizontalCoords
)

/**
 * Interactive 60fps OLED Stereographic Zenith Sky Dome.
 * Supports touch azimuth rotation, pinch zoom, B-V temperature-colored stars,
 * constellation stick figures, ecliptic arc, Sun/Moon/Planets, Messier objects,
 * optional live satellite track overlay, and Astronomer Night-Vision Red Mode.
 */
@Composable
fun SkyDomeCanvas(
    epochMillis: Long,
    location: ObserverLocation,
    stars: List<BrightStar>,
    constellations: List<ConstellationSegment>,
    dsos: List<DeepSkyObject>,
    sun: SunEphemeris,
    moon: MoonEphemeris,
    planets: List<PlanetEphemeris>,
    satelliteTrack: List<HorizontalCoords>,
    azimuthOffsetDeg: Float,
    zoomScale: Float,
    showConstellations: Boolean,
    showMessier: Boolean,
    showPlanets: Boolean,
    showGrid: Boolean,
    isLatvian: Boolean,
    onGestureChange: (deltaAzimuthDeg: Float, zoomFactor: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val nightRed = LocalNightVisionRed.current
    val latestOnGestureChange by rememberUpdatedState(onGestureChange)

    // Precompute horizontal coordinates whenever timestamp (minute-quantized for smoothness) or location changes
    val timeBucket = epochMillis / 15_000L
    val projectedStars = remember(timeBucket, location, stars) {
        val jd = AstronomyEphemerisEngine.epochMillisToJulianDate(epochMillis)
        stars.mapNotNull { s ->
            val h = AstronomyEphemerisEngine.equatorialToHorizontal(
                s.raDeg, s.decDeg, location.latitudeDeg, location.longitudeDeg, jd, applyRefraction = false
            )
            if (h.altitudeDeg > 0.0) ProjectedStar(s, h) else null
        }
    }

    val projectedConstellations = remember(timeBucket, location, constellations, showConstellations) {
        if (!showConstellations) emptyList() else {
            val jd = AstronomyEphemerisEngine.epochMillisToJulianDate(epochMillis)
            constellations.mapNotNull { seg ->
                val h1 = AstronomyEphemerisEngine.equatorialToHorizontal(
                    seg.ra1Deg, seg.dec1Deg, location.latitudeDeg, location.longitudeDeg, jd, applyRefraction = false
                )
                val h2 = AstronomyEphemerisEngine.equatorialToHorizontal(
                    seg.ra2Deg, seg.dec2Deg, location.latitudeDeg, location.longitudeDeg, jd, applyRefraction = false
                )
                if (h1.altitudeDeg > -2.0 && h2.altitudeDeg > -2.0) ProjectedSegment(h1, h2) else null
            }
        }
    }

    val projectedDsos = remember(timeBucket, location, dsos, showMessier) {
        if (!showMessier) emptyList() else {
            val jd = AstronomyEphemerisEngine.epochMillisToJulianDate(epochMillis)
            dsos.filter { it.mag <= 8.5 }.mapNotNull { d ->
                val h = AstronomyEphemerisEngine.equatorialToHorizontal(
                    d.raDeg, d.decDeg, location.latitudeDeg, location.longitudeDeg, jd, applyRefraction = false
                )
                if (h.altitudeDeg > 5.0) ProjectedDso(d, h) else null
            }
        }
    }

    val eclipticPoints = remember(timeBucket, location) {
        AstronomyEphemerisEngine.computeEclipticArc(epochMillis, location.latitudeDeg, location.longitudeDeg, 48)
    }

    val labelPaint = remember(nightRed) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            color = (if (nightRed) OrbitColors.NightRedPrimary else OrbitColors.StarlightIndigo).toArgb()
        }
    }

    val objectPaint = remember(nightRed) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 20f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            color = (if (nightRed) OrbitColors.NightRedBright else Color(0xFFE0E7FF)).toArgb()
        }
    }

    val dsoPaint = remember(nightRed) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 17f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            color = (if (nightRed) OrbitColors.NightRedMuted else OrbitColors.IndigoBright).toArgb()
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, rotation ->
                    // Dragging horizontally or two-finger twisting rotates azimuth smoothly
                    val deltaAz = (pan.x * 0.35f) + rotation
                    latestOnGestureChange(deltaAz, zoom)
                }
            }
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseRadius = (minOf(size.width, size.height) * 0.455f)
        val radius = baseRadius * zoomScale.coerceIn(1.0f, 2.8f)

        val borderCol = if (nightRed) OrbitColors.NightRedBorder else OrbitColors.OledBorder
        val lineCol = if (nightRed) Color(0xFF4F0010) else Color(0xFF283263)
        val eclipticCol = if (nightRed) Color(0xFF7A0018) else Color(0x55FBBF24)
        val dsoCol = if (nightRed) OrbitColors.NightRedPrimary else OrbitColors.StarlightIndigo
        val satCol = if (nightRed) OrbitColors.NightRedBright else OrbitColors.AuroraEmerald

        // Background OLED pure black sky circle
        drawCircle(color = Color.Black, radius = baseRadius, center = Offset(cx, cy))

        fun project(altDeg: Double, azDeg: Double): Offset {
            val zRad = ((90.0 - altDeg.coerceIn(0.0, 90.0)) * PI / 180.0)
            val rNorm = tan(zRad / 2.0).toFloat()
            val relAzRad = ((azDeg - azimuthOffsetDeg) * PI / 180.0)
            // Sky-dome convention looking UP: East is counter-clockwise (left) of North
            val x = cx - (radius * rNorm * sin(relAzRad)).toFloat()
            val y = cy - (radius * rNorm * cos(relAzRad)).toFloat()
            return Offset(x, y)
        }

        val clipCircle = Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(cx - baseRadius, cy - baseRadius, cx + baseRadius, cy + baseRadius))
        }

        clipPath(clipCircle) {
            // Altitude & azimuth grid
            if (showGrid) {
                // 30° and 60° stereographic altitude rings
                drawCircle(color = borderCol, radius = radius * 0.5774f, center = Offset(cx, cy), style = Stroke(1.2f))
                drawCircle(color = borderCol, radius = radius * 0.2679f, center = Offset(cx, cy), style = Stroke(1.2f))
                // Crosshairs
                for (az in listOf(0.0, 90.0)) {
                    val pA = project(0.0, az)
                    val pB = project(0.0, az + 180.0)
                    drawLine(color = borderCol.copy(alpha = 0.55f), start = pA, end = pB, strokeWidth = 1f)
                }
            }

            // Ecliptic dashed arc
            val eclipticDash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
            for (i in eclipticPoints.indices) {
                val p1 = eclipticPoints[i]
                val p2 = eclipticPoints[(i + 1) % eclipticPoints.size]
                if (p1.altitudeDeg > 0.0 && p2.altitudeDeg > 0.0) {
                    drawLine(
                        color = eclipticCol,
                        start = project(p1.altitudeDeg, p1.azimuthDeg),
                        end = project(p2.altitudeDeg, p2.azimuthDeg),
                        strokeWidth = 2f,
                        pathEffect = eclipticDash
                    )
                }
            }

            // Constellation stick figures
            if (showConstellations) {
                for (seg in projectedConstellations) {
                    drawLine(
                        color = lineCol,
                        start = project(seg.h1.altitudeDeg.coerceAtLeast(0.0), seg.h1.azimuthDeg),
                        end = project(seg.h2.altitudeDeg.coerceAtLeast(0.0), seg.h2.azimuthDeg),
                        strokeWidth = 1.8f
                    )
                }
            }

            // Active satellite pass trajectory overlay
            if (satelliteTrack.size >= 2) {
                for (i in 0 until satelliteTrack.lastIndex) {
                    val a = satelliteTrack[i]
                    val b = satelliteTrack[i + 1]
                    if (a.altitudeDeg > 0.0 && b.altitudeDeg > 0.0) {
                        drawLine(
                            color = satCol.copy(alpha = 0.85f),
                            start = project(a.altitudeDeg, a.azimuthDeg),
                            end = project(b.altitudeDeg, b.azimuthDeg),
                            strokeWidth = 3f
                        )
                    }
                }
            }

            // B-V colored bright stars
            for (ps in projectedStars) {
                val pt = project(ps.horizontal.altitudeDeg, ps.horizontal.azimuthDeg)
                val starR = (5.0 - ps.star.vmag * 0.78).coerceIn(1.3, 6.2).toFloat()
                val col = OrbitColors.bvStarColor(ps.star.bvColorIndex, nightRed)
                if (ps.star.vmag < 1.1) {
                    drawCircle(color = col.copy(alpha = 0.22f), radius = starR * 2.2f, center = pt)
                }
                drawCircle(color = col, radius = starR, center = pt)
                if (ps.star.vmag <= 1.25 || ps.star.id == "Polaris") {
                    val name = if (isLatvian) ps.star.nameLv else ps.star.nameEn
                    drawContext.canvas.nativeCanvas.drawText(name, pt.x + starR + 5f, pt.y + 6f, dsoPaint)
                }
            }

            // Messier deep-sky objects
            if (showMessier) {
                for (pd in projectedDsos) {
                    val pt = project(pd.horizontal.altitudeDeg, pd.horizontal.azimuthDeg)
                    drawCircle(color = dsoCol.copy(alpha = 0.75f), radius = 5.5f, center = pt, style = Stroke(1.6f))
                    if (pd.dso.mag <= 6.2 || zoomScale >= 1.5f) {
                        drawContext.canvas.nativeCanvas.drawText(pd.dso.id, pt.x + 8f, pt.y - 4f, dsoPaint)
                    }
                }
            }

            // Planets
            if (showPlanets) {
                for (pl in planets) {
                    if (pl.horizontal.altitudeDeg <= 0.0) continue
                    val pt = project(pl.horizontal.altitudeDeg, pl.horizontal.azimuthDeg)
                    val pCol = if (nightRed) OrbitColors.NightRedBright else OrbitColors.SolarAmber
                    drawCircle(color = pCol.copy(alpha = 0.28f), radius = 11f, center = pt)
                    drawCircle(color = pCol, radius = 5.5f, center = pt)
                    val label = "${pl.planet.symbol} ${if (isLatvian) pl.planet.nameLv else pl.planet.nameEn}"
                    drawContext.canvas.nativeCanvas.drawText(label, pt.x + 10f, pt.y + 6f, objectPaint)
                }
            }

            // Moon
            if (moon.horizontal.altitudeDeg > -1.0) {
                val pt = project(moon.horizontal.altitudeDeg.coerceAtLeast(0.0), moon.horizontal.azimuthDeg)
                val moonCol = if (nightRed) OrbitColors.NightRedPrimary else Color(0xFFE2E8F0)
                drawCircle(color = moonCol.copy(alpha = 0.25f), radius = 15f, center = pt)
                drawCircle(color = moonCol, radius = 8.5f, center = pt)
                val moonLbl = if (isLatvian) "Mēness" else "Moon"
                drawContext.canvas.nativeCanvas.drawText(moonLbl, pt.x + 12f, pt.y + 6f, objectPaint)
            }

            // Sun (if above horizon)
            if (sun.horizontal.altitudeDeg > -1.0) {
                val pt = project(sun.horizontal.altitudeDeg.coerceAtLeast(0.0), sun.horizontal.azimuthDeg)
                val sunCol = if (nightRed) OrbitColors.NightRedPrimary else Color(0xFFFDE047)
                drawCircle(color = sunCol.copy(alpha = 0.30f), radius = 18f, center = pt)
                drawCircle(color = sunCol, radius = 10f, center = pt)
            }
        }

        // Horizon ring border
        drawCircle(
            color = if (nightRed) OrbitColors.NightRedPrimary else OrbitColors.StarlightIndigo,
            radius = baseRadius,
            center = Offset(cx, cy),
            style = Stroke(2.4f)
        )

        // Cardinal compass markers around the horizon rim
        drawCardinalMarkers(cx, cy, baseRadius + 22f, azimuthOffsetDeg, isLatvian, labelPaint)
    }
}

private fun DrawScope.drawCardinalMarkers(
    cx: Float,
    cy: Float,
    markerRadius: Float,
    azimuthOffsetDeg: Float,
    isLatvian: Boolean,
    paint: Paint
) {
    val cardinals = if (isLatvian) {
        listOf(0.0 to "Z", 90.0 to "A", 180.0 to "D", 270.0 to "R")
    } else {
        listOf(0.0 to "N", 90.0 to "E", 180.0 to "S", 270.0 to "W")
    }
    for ((az, lbl) in cardinals) {
        val rad = ((az - azimuthOffsetDeg) * PI / 180.0)
        val x = cx - (markerRadius * sin(rad)).toFloat()
        val y = cy - (markerRadius * cos(rad)).toFloat() + 8f
        drawContext.canvas.nativeCanvas.drawText(lbl, x, y, paint)
    }
}
