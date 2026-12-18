package com.orbitlog.cosmos.ui

import com.orbitlog.cosmos.R
import com.orbitlog.cosmos.data.model.AppThemeMode
import com.orbitlog.cosmos.data.model.AuroraVisibilityTier
import com.orbitlog.cosmos.data.model.DsoType
import com.orbitlog.cosmos.data.model.FramingVerdict
import com.orbitlog.cosmos.data.model.MoonInterference
import com.orbitlog.cosmos.data.model.MoonPhaseName
import com.orbitlog.cosmos.data.model.PlanetVisibility
import com.orbitlog.cosmos.data.model.SkyDarknessPhase
import com.orbitlog.cosmos.util.AppLanguage

fun AppThemeMode.labelRes(): Int = when (this) {
    AppThemeMode.OLED_BLACK -> R.string.settings_theme_oled
    AppThemeMode.NIGHT_VISION_RED -> R.string.settings_theme_red
    AppThemeMode.DARK -> R.string.settings_theme_dark
    AppThemeMode.LIGHT -> R.string.settings_theme_light
    AppThemeMode.SYSTEM -> R.string.settings_theme_system
}

fun AppLanguage.labelRes(): Int = when (this) {
    AppLanguage.SYSTEM -> R.string.lang_system
    AppLanguage.ENGLISH -> R.string.lang_english
    AppLanguage.LATVIAN -> R.string.lang_latvian
}

fun MoonPhaseName.localizedName(isLv: Boolean): String = when (this) {
    MoonPhaseName.NEW_MOON -> if (isLv) "Jauns Mēness" else "New Moon"
    MoonPhaseName.WAXING_CRESCENT -> if (isLv) "Augošs sirpis" else "Waxing Crescent"
    MoonPhaseName.FIRST_QUARTER -> if (isLv) "Pirmais ceturksnis" else "First Quarter"
    MoonPhaseName.WAXING_GIBBOUS -> if (isLv) "Augošs Mēness" else "Waxing Gibbous"
    MoonPhaseName.FULL_MOON -> if (isLv) "Pilnmēness" else "Full Moon"
    MoonPhaseName.WANING_GIBBOUS -> if (isLv) "Dilstošs Mēness" else "Waning Gibbous"
    MoonPhaseName.LAST_QUARTER -> if (isLv) "Pēdējais ceturksnis" else "Last Quarter"
    MoonPhaseName.WANING_CRESCENT -> if (isLv) "Dilstošs sirpis" else "Waning Crescent"
}

fun MoonInterference.localizedName(isLv: Boolean): String = when (this) {
    MoonInterference.NONE -> if (isLv) "Nav" else "None"
    MoonInterference.LOW -> if (isLv) "Zems" else "Low"
    MoonInterference.MODERATE -> if (isLv) "Vidējs" else "Moderate"
    MoonInterference.HIGH -> if (isLv) "Augsts" else "High"
}

fun SkyDarknessPhase.localizedName(isLv: Boolean): String = when (this) {
    SkyDarknessPhase.DAYLIGHT -> if (isLv) "Diena" else "Daylight"
    SkyDarknessPhase.CIVIL_TWILIGHT -> if (isLv) "Civilā krēsla" else "Civil Twilight"
    SkyDarknessPhase.NAUTICAL_TWILIGHT -> if (isLv) "Jūras krēsla" else "Nautical Twilight"
    SkyDarknessPhase.ASTRONOMICAL_TWILIGHT -> if (isLv) "Astro krēsla" else "Astro Twilight"
    SkyDarknessPhase.ASTRONOMICAL_DARK -> if (isLv) "Tumšās debesis" else "True Dark Sky"
}

fun PlanetVisibility.localizedName(isLv: Boolean): String = when (this) {
    PlanetVisibility.PROMINENT -> if (isLv) "Spilgta" else "Prominent"
    PlanetVisibility.VISIBLE -> if (isLv) "Redzama" else "Visible"
    PlanetVisibility.LOW_HORIZON -> if (isLv) "Zemu pie horiz." else "Low Horizon"
    PlanetVisibility.SOLAR_GLARE -> if (isLv) "Saules gaismā" else "Solar Glare"
    PlanetVisibility.BELOW_HORIZON -> if (isLv) "Zem horizonta" else "Below Horizon"
}

fun DsoType.localizedName(isLv: Boolean): String = when (this) {
    DsoType.GALAXY -> if (isLv) "Galaktika" else "Galaxy"
    DsoType.NEBULA -> if (isLv) "Miglājs" else "Nebula"
    DsoType.OPEN_CLUSTER -> if (isLv) "Vaļējā kopa" else "Open Cluster"
    DsoType.GLOBULAR_CLUSTER -> if (isLv) "Lodveida kopa" else "Globular"
    DsoType.PLANETARY_NEBULA -> if (isLv) "Planet. miglājs" else "Planetary"
    DsoType.SUPERNOVA_REMNANT -> if (isLv) "Supernova" else "SNR"
}

fun AuroraVisibilityTier.labelRes(): Int = when (this) {
    AuroraVisibilityTier.QUIET -> R.string.aurora_status_quiet
    AuroraVisibilityTier.HORIZON_GLOW -> R.string.aurora_status_horizon
    AuroraVisibilityTier.ACTIVE_ARCS -> R.string.aurora_status_arcs
    AuroraVisibilityTier.OVERHEAD_CORONA -> R.string.aurora_status_overhead
}

fun FramingVerdict.localizedName(isLv: Boolean): String = when (this) {
    FramingVerdict.TOO_TINY -> if (isLv) "Ļoti mazs kadrā (<3%)" else "Tiny in Frame (<3%)"
    FramingVerdict.WIDE_FIELD -> if (isLv) "Plaša lauka kadrējums" else "Wide-Field Context"
    FramingVerdict.IDEAL_FRAMING -> if (isLv) "Ideāls kadrējums" else "Ideal Framing"
    FramingVerdict.TIGHT_FIT -> if (isLv) "Ciešs kadrējums" else "Tight Fit"
    FramingVerdict.MOSAIC_NEEDED -> if (isLv) "Pārsniedz kadru (mozaīka)" else "Exceeds FOV (Mosaic)"
}

fun bortleDescription(bortle: Int, isLv: Boolean): String = when (bortle.coerceIn(1, 9)) {
    1 -> if (isLv) "Bortle 1 — Ideāli tumša vieta" else "Bortle 1 — Excellent Dark-Sky Site"
    2 -> if (isLv) "Bortle 2 — Patiesi tumšas debesis" else "Bortle 2 — Typical Truly Dark Site"
    3 -> if (isLv) "Bortle 3 — Lauku debesis" else "Bortle 3 — Rural Sky"
    4 -> if (isLv) "Bortle 4 — Lauku / piepilsētas pāreja" else "Bortle 4 — Rural / Suburban Transition"
    5 -> if (isLv) "Bortle 5 — Piepilsētas debesis" else "Bortle 5 — Suburban Sky"
    6 -> if (isLv) "Bortle 6 — Gaiša piepilsēta" else "Bortle 6 — Bright Suburban Sky"
    7 -> if (isLv) "Bortle 7 — Piepilsētas / pilsētas robeža" else "Bortle 7 — Suburban / Urban Transition"
    8 -> if (isLv) "Bortle 8 — Pilsētas debesis (Rīga)" else "Bortle 8 — City Sky (e.g. Riga)"
    else -> if (isLv) "Bortle 9 — Pilsētas centrs" else "Bortle 9 — Inner-City Sky"
}
