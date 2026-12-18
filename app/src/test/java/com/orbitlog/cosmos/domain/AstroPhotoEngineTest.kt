package com.orbitlog.cosmos.domain

import com.orbitlog.cosmos.data.model.FramingVerdict
import com.orbitlog.cosmos.data.model.SensorPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AstroPhotoEngineTest {

    @Test
    fun npfRuleIsStricterThan500RuleAndHandlesPolarDeclinationSafely() {
        val plan24 = AstroPhotoEngine.computeExposureForPreset(
            preset = SensorPreset.FULL_FRAME,
            focalLengthMm = 24.0,
            apertureFStop = 1.8,
            targetDeclinationDeg = 0.0
        )
        assertEquals(1.0, plan24.cropFactor, 0.01)
        assertEquals(20.83, plan24.rule500Sec, 0.1)
        assertTrue("NPF pinpoint should be stricter than 500-rule", plan24.npfPinpointSec < plan24.rule500Sec)
        assertEquals(plan24.npfPinpointSec * 2.0, plan24.npfRelaxedSec, 0.01)
        assertTrue("Full frame 24mm horizontal FOV should be ~73.7°", plan24.fovWidthDeg in 72.0..75.0)

        // Longer focal length -> shorter shutter & narrower FOV
        val plan200 = AstroPhotoEngine.computeExposureForPreset(
            preset = SensorPreset.FULL_FRAME,
            focalLengthMm = 200.0,
            apertureFStop = 2.8,
            targetDeclinationDeg = 0.0
        )
        assertTrue(plan200.npfPinpointSec < plan24.npfPinpointSec)
        assertTrue(plan200.fovWidthDeg < plan24.fovWidthDeg)

        // Celestial Pole boundary (+90° and -90°) must never divide by zero or produce NaN/Infinity
        val poleNorth = AstroPhotoEngine.computeExposureForPreset(SensorPreset.APSC, 50.0, 2.0, 90.0)
        val poleSouth = AstroPhotoEngine.computeExposureForPreset(SensorPreset.APSC, 50.0, 2.0, -90.0)
        assertTrue(poleNorth.npfPinpointSec.isFinite() && poleNorth.npfPinpointSec in 0.1..300.0)
        assertTrue(poleSouth.npfPinpointSec.isFinite() && poleSouth.npfPinpointSec in 0.1..300.0)
        assertEquals(poleNorth.npfPinpointSec, poleSouth.npfPinpointSec, 1e-6)
    }

    @Test
    fun fovFramingEvaluatorClassifiesTargetsAccurately() {
        // Andromeda Galaxy M31 = 178 arcmin (~2.97 deg)
        val plan200Ff = AstroPhotoEngine.computeExposureForPreset(SensorPreset.FULL_FRAME, 200.0, 2.8)
        val m31On200 = AstroPhotoEngine.evaluateFraming(plan200Ff, 178.0)
        assertEquals(FramingVerdict.IDEAL_FRAMING, m31On200.verdict)

        val plan800Ff = AstroPhotoEngine.computeExposureForPreset(SensorPreset.FULL_FRAME, 800.0, 5.6)
        val m31On800 = AstroPhotoEngine.evaluateFraming(plan800Ff, 178.0)
        assertEquals(FramingVerdict.MOSAIC_NEEDED, m31On800.verdict)

        // Ring Nebula M57 = 1.4 arcmin on wide 24mm lens -> TOO_TINY
        val plan24Ff = AstroPhotoEngine.computeExposureForPreset(SensorPreset.FULL_FRAME, 24.0, 1.8)
        val m57On24 = AstroPhotoEngine.evaluateFraming(plan24Ff, 1.4)
        assertEquals(FramingVerdict.TOO_TINY, m57On24.verdict)
    }

    @Test
    fun calibratedRelativeSqmBortleMappingIsMonotonicAndHonest() {
        val darkSample = AstroPhotoEngine.estimateFromCameraLuminance(meanLuminance0To255 = 2.0, calibrationOffsetMag = 0.0)
        val citySample = AstroPhotoEngine.estimateFromCameraLuminance(meanLuminance0To255 = 120.0, calibrationOffsetMag = 0.0)

        assertTrue(darkSample.isCalibratedRelativeOnly)
        assertTrue("Darker frame must yield higher mag/arcsec²", darkSample.relativeMpsas > citySample.relativeMpsas)
        assertTrue("Darker frame must yield lower Bortle class", darkSample.bortleClass < citySample.bortleClass)

        val shifted = AstroPhotoEngine.estimateFromBortleClass(bortleClass = 5, calibrationOffsetMag = +1.0)
        val unshifted = AstroPhotoEngine.estimateFromBortleClass(bortleClass = 5, calibrationOffsetMag = 0.0)
        assertTrue(shifted.relativeMpsas > unshifted.relativeMpsas)
        assertTrue(shifted.relativeMpsas in 16.0..22.0)
    }
}
