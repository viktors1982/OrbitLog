package com.orbitlog.cosmos.data.model

enum class AppThemeMode {
    OLED_BLACK,
    NIGHT_VISION_RED,
    DARK,
    LIGHT,
    SYSTEM
}

enum class DsoType {
    GALAXY,
    NEBULA,
    OPEN_CLUSTER,
    GLOBULAR_CLUSTER,
    PLANETARY_NEBULA,
    SUPERNOVA_REMNANT
}

enum class MoonPhaseName {
    NEW_MOON,
    WAXING_CRESCENT,
    FIRST_QUARTER,
    WAXING_GIBBOUS,
    FULL_MOON,
    WANING_GIBBOUS,
    LAST_QUARTER,
    WANING_CRESCENT
}

enum class MoonInterference {
    NONE,
    LOW,
    MODERATE,
    HIGH
}

enum class SkyDarknessPhase {
    DAYLIGHT,
    CIVIL_TWILIGHT,
    NAUTICAL_TWILIGHT,
    ASTRONOMICAL_TWILIGHT,
    ASTRONOMICAL_DARK
}

enum class PlanetId(val nameEn: String, val nameLv: String, val symbol: String) {
    MERCURY("Mercury", "Merkurs", "☿"),
    VENUS("Venus", "Venera", "♀"),
    MARS("Mars", "Marss", "♂"),
    JUPITER("Jupiter", "Jupiters", "♃"),
    SATURN("Saturn", "Saturns", "♄"),
    URANUS("Uranus", "Urāns", "♅"),
    NEPTUNE("Neptune", "Neptūns", "♆")
}

enum class PlanetVisibility {
    PROMINENT,
    VISIBLE,
    LOW_HORIZON,
    SOLAR_GLARE,
    BELOW_HORIZON
}

enum class TleFreshness {
    FRESH,   // < 7 days
    AGING,   // 7..14 days
    STALE    // > 14 days
}

enum class AuroraVisibilityTier {
    QUIET,
    HORIZON_GLOW,
    ACTIVE_ARCS,
    OVERHEAD_CORONA
}

enum class NoaaGScale(val code: String) {
    G0("G0"),
    G1("G1"),
    G2("G2"),
    G3("G3"),
    G4("G4"),
    G5("G5")
}

enum class SensorPreset(
    val labelEn: String,
    val labelLv: String,
    val widthMm: Double,
    val heightMm: Double,
    val defaultMp: Double
) {
    FULL_FRAME("Full Frame (36×24mm)", "Pilnkadrs (36×24mm)", 36.0, 24.0, 24.0),
    APSC("APS-C (23.5×15.6mm)", "APS-C (23.5×15.6mm)", 23.5, 15.6, 24.0),
    MFT("Micro 4/3 (17.3×13mm)", "Micro 4/3 (17.3×13mm)", 17.3, 13.0, 20.0),
    ONE_INCH("1-Inch (13.2×8.8mm)", "1-collas (13.2×8.8mm)", 13.2, 8.8, 20.0),
    SMARTPHONE("Smartphone 1/1.3\"", "Viedtālrunis 1/1.3\"", 9.8, 7.3, 12.0)
}

enum class FramingVerdict {
    TOO_TINY,
    WIDE_FIELD,
    IDEAL_FRAMING,
    TIGHT_FIT,
    MOSAIC_NEEDED
}

data class ObserverLocation(
    val latitudeDeg: Double = DEFAULT_LAT,
    val longitudeDeg: Double = DEFAULT_LON,
    val label: String = DEFAULT_LABEL
) {
    companion object {
        const val DEFAULT_LAT = 56.9496
        const val DEFAULT_LON = 24.1052
        const val DEFAULT_LABEL = "Riga, LV"
    }
}

data class BrightStar(
    val id: String,
    val nameEn: String,
    val nameLv: String,
    val constellation: String,
    val raDeg: Double,
    val decDeg: Double,
    val vmag: Double,
    val bvColorIndex: Double
)

data class DeepSkyObject(
    val id: String,
    val commonNameEn: String,
    val commonNameLv: String,
    val type: DsoType,
    val constellation: String,
    val raDeg: Double,
    val decDeg: Double,
    val mag: Double,
    val sizeArcmin: Double
) {
    val isMessier: Boolean
        get() = id.startsWith("M") && id.drop(1).toIntOrNull() in 1..110
}

data class ConstellationSegment(
    val code: String,
    val nameEn: String,
    val nameLv: String,
    val ra1Deg: Double,
    val dec1Deg: Double,
    val ra2Deg: Double,
    val dec2Deg: Double
)
