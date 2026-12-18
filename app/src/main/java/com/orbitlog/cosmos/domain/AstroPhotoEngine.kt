package com.orbitlog.cosmos.domain

import com.orbitlog.cosmos.data.model.FramingVerdict
import com.orbitlog.cosmos.data.model.SensorPreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sqrt

data class ExposurePlan(
    val pixelPitchUm: Double,
    val cropFactor: Double,
    val npfPinpointSec: Double,
    val npfRelaxedSec: Double,
    val rule500Sec: Double,
    val fovWidthDeg: Double,
    val fovHeightDeg: Double,
    val pixelScaleArcsecPerPx: Double
)

data class TargetFramingResult(
    val targetSizeArcmin: Double,
    val fovWidthArcmin: Double,
    val fovHeightArcmin: Double,
    val fillHeightPercent: Double,
    val fillWidthPercent: Double,
    val verdict: FramingVerdict
)

data class RelativeSqmEstimate(
    val relativeMpsas: Double,
    val bortleClass: Int,
    val nelmMin: Double,
    val nelmMax: Double,
    val calibrationOffsetMag: Double,
    val isCalibratedRelativeOnly: Boolean = true
)

/**
 * Pure-Kotlin Astrophotography Planner (NPF Rule, 500-Rule, Sensor/Lens FOV Framing)
 * and Calibrated Relative Sky Quality (Bortle 1-9 / Relative SQM mag/arcsec²) Estimator.
 */
object AstroPhotoEngine {

    private const val DEG2RAD = PI / 180.0
    private const val RAD2DEG = 180.0 / PI
    private const val FULL_FRAME_DIAG_MM = 43.266615305567875 // sqrt(36^2 + 24^2)

    /**
     * Computes average pixel pitch in micrometers (µm) from sensor dimensions (mm) and megapixels.
     */
    fun pixelPitchUm(sensorWidthMm: Double, sensorHeightMm: Double, megapixels: Double): Double {
        val w = sensorWidthMm.coerceAtLeast(1.0)
        val h = sensorHeightMm.coerceAtLeast(1.0)
        val mp = megapixels.coerceIn(0.5, 400.0)
        val areaMm2 = w * h
        return sqrt(areaMm2 / (mp * 1_000_000.0)) * 1000.0
    }

    fun cropFactor(sensorWidthMm: Double, sensorHeightMm: Double): Double {
        val diag = sqrt(sensorWidthMm * sensorWidthMm + sensorHeightMm * sensorHeightMm).coerceAtLeast(1.0)
        return FULL_FRAME_DIAG_MM / diag
    }

    /**
     * Computes trail-free exposure limits using both the refined NPF Rule (SAHavre / Michaud)
     * and the crop-adjusted 500-Rule, plus rectilinear Sensor/Lens FOV and pixel scale.
     *
     * Declination is safely clamped to |dec| <= 80° so cos(dec) never divides by zero near celestial poles.
     */
    fun computeExposureAndFov(
        sensorWidthMm: Double,
        sensorHeightMm: Double,
        megapixels: Double,
        focalLengthMm: Double,
        apertureFStop: Double,
        targetDeclinationDeg: Double = 0.0,
        explicitPixelPitchUm: Double? = null
    ): ExposurePlan {
        val w = sensorWidthMm.coerceAtLeast(1.0)
        val h = sensorHeightMm.coerceAtLeast(1.0)
        val f = focalLengthMm.coerceIn(4.0, 5000.0)
        val n = apertureFStop.coerceIn(0.7, 32.0)
        val pitchUm = explicitPixelPitchUm?.coerceIn(0.5, 30.0)
            ?: pixelPitchUm(w, h, megapixels)

        // Clamp |dec| <= 80° so cos(dec) >= ~0.1736 (prevents singularity at ±90°)
        val clampedDecDeg = targetDeclinationDeg.coerceIn(-80.0, 80.0)
        val cosDec = cos(abs(clampedDecDeg) * DEG2RAD).coerceAtLeast(0.173648)

        // Refined NPF Rule: t = k * (16.856 * N + 0.0997 * f + 13.713 * p) / (f * cos(dec))
        val npfNumerator = 16.856 * n + 0.0997 * f + 13.713 * pitchUm
        val npfPinpoint = (npfNumerator / (f * cosDec)).coerceIn(0.1, 300.0)
        val npfRelaxed = (2.0 * npfPinpoint).coerceIn(0.2, 300.0)

        val crop = cropFactor(w, h)
        val rule500 = (500.0 / (f * crop)).coerceIn(0.1, 300.0)

        val fovWidthDeg = 2.0 * atan(w / (2.0 * f)) * RAD2DEG
        val fovHeightDeg = 2.0 * atan(h / (2.0 * f)) * RAD2DEG
        val pixelScale = (206.2648 * pitchUm) / f

        return ExposurePlan(
            pixelPitchUm = pitchUm,
            cropFactor = crop,
            npfPinpointSec = npfPinpoint,
            npfRelaxedSec = npfRelaxed,
            rule500Sec = rule500,
            fovWidthDeg = fovWidthDeg,
            fovHeightDeg = fovHeightDeg,
            pixelScaleArcsecPerPx = pixelScale
        )
    }

    fun computeExposureForPreset(
        preset: SensorPreset,
        focalLengthMm: Double,
        apertureFStop: Double,
        targetDeclinationDeg: Double = 0.0
    ): ExposurePlan = computeExposureAndFov(
        sensorWidthMm = preset.widthMm,
        sensorHeightMm = preset.heightMm,
        megapixels = preset.defaultMp,
        focalLengthMm = focalLengthMm,
        apertureFStop = apertureFStop,
        targetDeclinationDeg = targetDeclinationDeg
    )

    /**
     * Evaluates how well a DSO of angular size `sizeArcmin` fits inside the camera's FOV.
     */
    fun evaluateFraming(plan: ExposurePlan, targetSizeArcmin: Double): TargetFramingResult {
        val size = targetSizeArcmin.coerceAtLeast(0.1)
        val fovWArcmin = plan.fovWidthDeg * 60.0
        val fovHArcmin = plan.fovHeightDeg * 60.0
        val fillH = (size / fovHArcmin.coerceAtLeast(0.1)) * 100.0
        val fillW = (size / fovWArcmin.coerceAtLeast(0.1)) * 100.0

        val verdict = when {
            fillH < 3.0 -> FramingVerdict.TOO_TINY
            fillH < 18.0 -> FramingVerdict.WIDE_FIELD
            fillH <= 72.0 -> FramingVerdict.IDEAL_FRAMING
            fillH <= 98.0 -> FramingVerdict.TIGHT_FIT
            else -> FramingVerdict.MOSAIC_NEEDED
        }
        return TargetFramingResult(
            targetSizeArcmin = size,
            fovWidthArcmin = fovWArcmin,
            fovHeightArcmin = fovHArcmin,
            fillHeightPercent = fillH,
            fillWidthPercent = fillW,
            verdict = verdict
        )
    }

    /**
     * Maps a relative Sky Quality value (mag/arcsec²) to Bortle Class (1..9) and NELM range.
     */
    fun estimateFromMpsas(mpsas: Double, calibrationOffsetMag: Double = 0.0): RelativeSqmEstimate {
        val clamped = mpsas.coerceIn(16.0, 22.0)
        val (bortle, nelmMin, nelmMax) = when {
            clamped >= 21.99 -> Triple(1, 7.6, 8.0)
            clamped >= 21.89 -> Triple(2, 7.1, 7.5)
            clamped >= 21.69 -> Triple(3, 6.6, 7.0)
            clamped >= 20.49 -> Triple(4, 6.1, 6.5)
            clamped >= 19.50 -> Triple(5, 5.6, 6.0)
            clamped >= 18.94 -> Triple(6, 5.1, 5.5)
            clamped >= 18.38 -> Triple(7, 4.6, 5.0)
            clamped >= 17.80 -> Triple(8, 4.1, 4.5)
            else -> Triple(9, 3.5, 4.0)
        }
        return RelativeSqmEstimate(
            relativeMpsas = clamped,
            bortleClass = bortle,
            nelmMin = nelmMin,
            nelmMax = nelmMax,
            calibrationOffsetMag = calibrationOffsetMag,
            isCalibratedRelativeOnly = true
        )
    }

    /**
     * Typical midpoint relative mag/arcsec² for a manually chosen Bortle Class (1..9).
     */
    fun estimateFromBortleClass(bortleClass: Int, calibrationOffsetMag: Double = 0.0): RelativeSqmEstimate {
        val baseMpsas = when (bortleClass.coerceIn(1, 9)) {
            1 -> 22.00
            2 -> 21.94
            3 -> 21.78
            4 -> 21.10
            5 -> 20.00
            6 -> 19.20
            7 -> 18.65
            8 -> 18.10
            else -> 17.40
        }
        return estimateFromMpsas(baseMpsas + calibrationOffsetMag, calibrationOffsetMag)
    }

    /**
     * Converts an average Camera2 Y-plane frame luminance (0..255) + exposure + ISO + user
     * zero-point calibration offset into a Calibrated Relative Sky Quality estimate (mag/arcsec²).
     *
     * Explicitly relative: requires user zero-point calibration against a reference site or SQM.
     */
    fun estimateFromCameraLuminance(
        meanLuminance0To255: Double,
        iso: Int = 800,
        exposureSec: Double = 0.25,
        calibrationOffsetMag: Double = 0.0
    ): RelativeSqmEstimate {
        val lum = meanLuminance0To255.coerceIn(0.25, 255.0)
        val normIso = (iso.coerceIn(50, 12800)) / 800.0
        val normExp = exposureSec.coerceIn(0.001, 30.0) / 0.25
        // Relative surface brightness proxy normalized by gain*exposure
        val normalizedSignal = (lum / (normIso * normExp)).coerceAtLeast(0.05)
        // Logarithmic magnitude scale (-2.5 * log10(flux)) anchored around suburban ~19.5 at lum=18
        val rawMpsas = 22.65 - 2.5 * log10(normalizedSignal) + calibrationOffsetMag
        return estimateFromMpsas(rawMpsas, calibrationOffsetMag)
    }
}
