package com.orbitlog.cosmos.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.orbitlog.cosmos.data.model.AppThemeMode

val LocalNightVisionRed = staticCompositionLocalOf { false }

object OrbitColors {
    val StarlightIndigo = Color(0xFF818CF8)   // Signature OrbitLog accent #818CF8
    val IndigoBright = Color(0xFFA5B4FC)
    val IndigoDeep = Color(0xFF4F46E5)
    val AuroraEmerald = Color(0xFF34D399)
    val SolarAmber = Color(0xFFFBBF24)
    val NebulaViolet = Color(0xFFC084FC)
    val CyanOrbit = Color(0xFF38BDF8)
    val SlateMuted = Color(0xFF94A3B8)
    val AlertCrimson = Color(0xFFEF4444)

    // Astronomer Night-Vision Red Mode palette (zero blue/green emission to preserve dark adaptation)
    val NightRedPrimary = Color(0xFFFF1744)
    val NightRedBright = Color(0xFFFF5252)
    val NightRedDeep = Color(0xFFD50000)
    val NightRedMuted = Color(0xFFB71C1C)
    val NightRedCard = Color(0xFF0D0002)
    val NightRedBorder = Color(0xFF340009)

    val OledCard = Color(0xFF0A0C16)
    val OledBorder = Color(0xFF1F2647)

    fun bvStarColor(bv: Double, nightVisionRed: Boolean): Color {
        if (nightVisionRed) {
            return when {
                bv < 0.3 -> NightRedBright
                bv < 1.0 -> NightRedPrimary
                else -> NightRedDeep
            }
        }
        return when {
            bv < -0.10 -> Color(0xFF9BB2FF)
            bv < 0.15 -> Color(0xFFCAD7FF)
            bv < 0.45 -> Color(0xFFF8F7FF)
            bv < 0.85 -> Color(0xFFFFF4EA)
            bv < 1.35 -> Color(0xFFFFD2A1)
            else -> Color(0xFFFFAD6B)
        }
    }
}

private val OledIndigoColorScheme = darkColorScheme(
    primary = OrbitColors.StarlightIndigo,
    onPrimary = Color(0xFF0C1033),
    primaryContainer = Color(0xFF1A204C),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = OrbitColors.AuroraEmerald,
    onSecondary = Color(0xFF002417),
    secondaryContainer = Color(0xFF053322),
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = OrbitColors.SolarAmber,
    onTertiary = Color(0xFF281800),
    background = Color.Black,
    onBackground = Color(0xFFF1F5F9),
    surface = Color.Black,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = OrbitColors.OledCard,
    onSurfaceVariant = Color(0xFFA6B0CF),
    outline = OrbitColors.OledBorder,
    error = OrbitColors.AlertCrimson
)

private val NightVisionRedColorScheme = darkColorScheme(
    primary = OrbitColors.NightRedPrimary,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF2B0007),
    onPrimaryContainer = OrbitColors.NightRedBright,
    secondary = OrbitColors.NightRedDeep,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF220005),
    onSecondaryContainer = OrbitColors.NightRedBright,
    tertiary = OrbitColors.NightRedBright,
    onTertiary = Color.Black,
    background = Color.Black,
    onBackground = OrbitColors.NightRedBright,
    surface = Color.Black,
    onSurface = OrbitColors.NightRedBright,
    surfaceVariant = OrbitColors.NightRedCard,
    onSurfaceVariant = OrbitColors.NightRedMuted,
    outline = OrbitColors.NightRedBorder,
    error = OrbitColors.NightRedPrimary
)

private val DarkIndigoColorScheme = darkColorScheme(
    primary = OrbitColors.StarlightIndigo,
    onPrimary = Color(0xFF0C1033),
    primaryContainer = Color(0xFF252D63),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = OrbitColors.AuroraEmerald,
    onSecondary = Color(0xFF002417),
    secondaryContainer = Color(0xFF093B29),
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = OrbitColors.SolarAmber,
    background = Color(0xFF0D101D),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF13172A),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1A2038),
    onSurfaceVariant = Color(0xFFB0B9D6),
    outline = Color(0xFF2E3860),
    error = OrbitColors.AlertCrimson
)

private val LightIndigoColorScheme = lightColorScheme(
    primary = Color(0xFF4F46E5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Color(0xFF059669),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = Color(0xFFD97706),
    background = Color(0xFFF8FAFF),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEEF2FF),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626)
)

@Composable
fun OrbitLogTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val isNightRed = themeMode == AppThemeMode.NIGHT_VISION_RED

    val colors = when (themeMode) {
        AppThemeMode.OLED_BLACK -> OledIndigoColorScheme
        AppThemeMode.NIGHT_VISION_RED -> NightVisionRedColorScheme
        AppThemeMode.DARK -> DarkIndigoColorScheme
        AppThemeMode.LIGHT -> LightIndigoColorScheme
        AppThemeMode.SYSTEM -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (systemDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (systemDark) DarkIndigoColorScheme else LightIndigoColorScheme
            }
        }
    }

    CompositionLocalProvider(LocalNightVisionRed provides isNightRed) {
        MaterialTheme(
            colorScheme = colors,
            content = content
        )
    }
}
