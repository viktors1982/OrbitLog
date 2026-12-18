package com.orbitlog.cosmos.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.orbitlog.cosmos.MainActivity
import com.orbitlog.cosmos.OrbitLogApp
import com.orbitlog.cosmos.data.model.AppThemeMode
import com.orbitlog.cosmos.data.model.AuroraVisibilityTier
import com.orbitlog.cosmos.domain.AstronomyEphemerisEngine
import com.orbitlog.cosmos.domain.AuroraEngine
import com.orbitlog.cosmos.domain.SatellitePassEngine
import com.orbitlog.cosmos.util.AppLocaleManager
import com.orbitlog.cosmos.util.OrbitFormatUtils
import java.util.Locale
import kotlin.math.roundToInt

class OrbitLogGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as? OrbitLogApp
        val isLv = AppLocaleManager.isLatvianActive(context)

        var siteText = "Riga, LV"
        var darkWindowText = if (isLv) "Tumšās debesis: —" else "Dark Sky: —"
        var moonText = if (isLv) "Mēness: —" else "Moon: —"
        var auroraText = "Kp 2.0 · Quiet"
        var passText = if (isLv) "SKS: aprēķina…" else "ISS: computing…"
        var isRedVision = false

        if (app != null) {
            runCatching {
                val repo = app.container.repository
                val settings = app.container.settingsRepository.getSnapshot()
                isRedVision = settings.themeMode == AppThemeMode.NIGHT_VISION_RED
                val now = System.currentTimeMillis()
                val lat = settings.observerLatDeg
                val lon = settings.observerLonDeg
                siteText = settings.observerLabel

                val twilight = AstronomyEphemerisEngine.computeTwilightSummary(now, lat, lon)
                val moon = AstronomyEphemerisEngine.computeMoon(now, lat, lon)
                val latestSw = repo.db.spaceWeatherDao().getLatest()
                val kp = latestSw?.kpIndex ?: 2.3
                val aurora = AuroraEngine.evaluate(kp, lat, lon, twilight.currentSun.horizontal.altitudeDeg)

                darkWindowText = when {
                    twilight.isMidnightSun -> if (isLv) "Pusnakts saule" else "Midnight Sun"
                    twilight.isWhiteNight -> if (isLv) "Baltās naktis (>${String.format(Locale.US, "%.0f°", twilight.minSunAltitudeDeg)})" else "White Nights (min ${String.format(Locale.US, "%.0f°", twilight.minSunAltitudeDeg)})"
                    else -> {
                        val dur = OrbitFormatUtils.formatDurationMinutes(twilight.trueDarkSkyDurationMinutes)
                        val start = OrbitFormatUtils.formatLocalTimeHm(twilight.astroTwilight.startEpochMs)
                        val end = OrbitFormatUtils.formatLocalTimeHm(twilight.astroTwilight.endEpochMs)
                        if (isLv) "Tumsa $dur ($start–$end)" else "Dark $dur ($start–$end)"
                    }
                }

                val moonLit = moon.illuminationPct.roundToInt()
                moonText = if (isLv) "Mēness $moonLit%" else "Moon $moonLit%"

                val tierLabel = when (aurora.visibilityTier) {
                    AuroraVisibilityTier.QUIET -> if (isLv) "Mierīgs" else "Quiet"
                    AuroraVisibilityTier.HORIZON_GLOW -> if (isLv) "Horizonta blāzma" else "Horizon Glow"
                    AuroraVisibilityTier.ACTIVE_ARCS -> if (isLv) "Aktīvi loki" else "Active Arcs"
                    AuroraVisibilityTier.OVERHEAD_CORONA -> if (isLv) "Zenīta korona" else "Overhead Corona"
                }
                auroraText = String.format(Locale.US, "Kp %.1f (%s) · %s", kp, aurora.gScale.code, tierLabel)

                val tles = repo.getAllTlesSnapshot()
                val iss = tles.firstOrNull { it.noradId == 25544 } ?: tles.firstOrNull()
                if (iss != null) {
                    val passes = SatellitePassEngine.predictPasses(
                        tle = iss,
                        startEpochMillis = now,
                        observerLatDeg = lat,
                        observerLonDeg = lon,
                        windowHours = 72,
                        minPeakElevationDeg = 10.0,
                        maxPasses = 8
                    )
                    val featured = passes.firstOrNull { it.isVisiblySunlit } ?: passes.firstOrNull()
                    passText = if (featured != null) {
                        val tag = if (featured.isVisiblySunlit) {
                            if (isLv) "REDZAMS" else "SUNLIT"
                        } else {
                            "PASS"
                        }
                        String.format(
                            Locale.US,
                            "ISS [%s] %s · %.0f°",
                            tag,
                            OrbitFormatUtils.formatLocalDateTime(featured.aosEpochMs),
                            featured.maxElevationDeg
                        )
                    } else {
                        if (isLv) "Nav SKS pārlidojumu 72h" else "No ISS passes in 72h"
                    }
                }
            }
        }

        provideContent {
            OrbitWidgetContent(
                siteText = siteText,
                darkWindowText = darkWindowText,
                moonText = moonText,
                auroraText = auroraText,
                passText = passText,
                nightVisionRed = isRedVision
            )
        }
    }

    companion object {
        suspend fun refreshAll(context: Context) {
            OrbitLogGlanceWidget().updateAll(context)
        }
    }
}

@Composable
private fun OrbitWidgetContent(
    siteText: String,
    darkWindowText: String,
    moonText: String,
    auroraText: String,
    passText: String,
    nightVisionRed: Boolean
) {
    val bgColor = if (nightVisionRed) Color(0xFF0A0002) else Color(0xFF060712)
    val accent = ColorProvider(if (nightVisionRed) Color(0xFFFF1744) else Color(0xFF818CF8))
    val emerald = ColorProvider(if (nightVisionRed) Color(0xFFFF5252) else Color(0xFF34D399))
    val amber = ColorProvider(if (nightVisionRed) Color(0xFFFF1744) else Color(0xFFFBBF24))
    val white = ColorProvider(if (nightVisionRed) Color(0xFFFF5252) else Color(0xFFF1F5F9))
    val muted = ColorProvider(if (nightVisionRed) Color(0xFFB71C1C) else Color(0xFF94A3B8))

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(bgColor)
            .cornerRadius(20.dp)
            .padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "OrbitLog",
                style = TextStyle(color = accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = "$siteText · $moonText",
                style = TextStyle(color = muted, fontSize = 10.sp)
            )
        }
        Spacer(modifier = GlanceModifier.height(6.dp))
        Text(
            text = darkWindowText,
            style = TextStyle(color = white, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
        Text(
            text = auroraText,
            style = TextStyle(color = emerald, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        )
        Spacer(modifier = GlanceModifier.height(3.dp))
        Text(
            text = passText,
            style = TextStyle(color = amber, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        )
    }
}

class OrbitLogWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OrbitLogGlanceWidget()
}
