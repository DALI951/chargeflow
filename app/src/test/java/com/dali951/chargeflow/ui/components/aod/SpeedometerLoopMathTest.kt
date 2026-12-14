package com.dali951.chargeflow.ui.components.aod

import com.dali951.chargeflow.data.prefs.SpeedometerStyle
import com.dali951.chargeflow.data.prefs.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

class SpeedometerLoopMathTest {

    private fun angularDiffDeg(a: Float, b: Float, periodDeg: Float): Float {
        val modA = ((a % periodDeg) + periodDeg) % periodDeg
        val modB = ((b % periodDeg) + periodDeg) % periodDeg
        val d = abs(modA - modB)
        return minOf(d, periodDeg - d)
    }

    @Test
    fun everyRotatingStyleLoopsSeamlesslyWithZeroDiscontinuity() {
        val eps = 1e-3f
        for (style in SpeedometerStyle.entries) {
            val spec = SpeedometerLoopMath.specFor(style)
            assertTrue("Cycle duration for $style must be positive", spec.cycleDurationMs > 0)
            assertTrue("Cycle duration for $style should be lively (<= 6000ms)", spec.cycleDurationMs <= 6_000)

            val a0 = SpeedometerLoopMath.rotationDeg(style, 0f, layer = 0)
            val a1 = SpeedometerLoopMath.rotationDeg(style, 1f, layer = 0)
            assertEquals(
                "Layer 0 discontinuity on $style: start=$a0 end=$a1 period=${spec.symmetryPeriodDeg}",
                0f,
                angularDiffDeg(a0, a1, spec.symmetryPeriodDeg),
                eps,
            )

            for (layer in 0 until spec.layerCount) {
                val l0 = SpeedometerLoopMath.rotationDeg(style, 0f, layer = layer)
                val l1 = SpeedometerLoopMath.rotationDeg(style, 1f, layer = layer)
                assertEquals(
                    "Layer $layer discontinuity on $style: start=$l0 end=$l1 period=${spec.symmetryPeriodDeg}",
                    0f,
                    angularDiffDeg(l0, l1, spec.symmetryPeriodDeg),
                    eps,
                )

                val rad0 = SpeedometerLoopMath.wavePhaseRad(style, 0f, layer = layer)
                val rad1 = SpeedometerLoopMath.wavePhaseRad(style, 1f, layer = layer)
                val twoPi = (2.0 * PI).toFloat()
                assertEquals(
                    "Wave phase discontinuity on $style layer $layer",
                    0f,
                    angularDiffDeg(rad0, rad1, twoPi),
                    eps,
                )
            }
        }
    }

    @Test
    fun framePhaseWrapsSmoothlyAcrossCycleBoundaryWithoutStall() {
        val periodMs = 4_000
        val periodNs = periodMs.toLong() * 1_000_000L
        val justBeforeEnd = SpeedometerLoopMath.framePhase(periodNs - 16_000_000L, periodMs)
        val exactEnd = SpeedometerLoopMath.framePhase(periodNs, periodMs)
        val justAfterEnd = SpeedometerLoopMath.framePhase(periodNs + 16_000_000L, periodMs)

        assertEquals(0.996f, justBeforeEnd, 0.001f)
        assertEquals(0.0f, exactEnd, 0.0001f)
        assertEquals(0.004f, justAfterEnd, 0.001f)
    }

    @Test
    fun periodicWaveAndWindowedSweepAreContinuousAtLoopEnds() {
        for (frac in listOf(0f, 0.25f, 0.5f, 0.73f, 1f)) {
            assertEquals(
                SpeedometerLoopMath.periodicWave(frac, 0f),
                SpeedometerLoopMath.periodicWave(frac, 1f),
                1e-4f,
            )
        }
        assertEquals(0f, SpeedometerLoopMath.windowedSweepAlpha(0f), 1e-4f)
        assertEquals(1f, SpeedometerLoopMath.windowedSweepAlpha(0.5f), 1e-4f)
        assertEquals(0f, SpeedometerLoopMath.windowedSweepAlpha(1f), 1e-4f)

        val pitch = 42f
        assertEquals(0f, SpeedometerLoopMath.dashOffset(0f, pitch), 1e-4f)
        assertEquals(-pitch, SpeedometerLoopMath.dashOffset(1f, pitch), 1e-4f)
    }

    @Test
    fun shouldAnimateStaysActiveInPreviewMockupAndPluggedStates() {
        // Preview & mini mockup always animate even when unplugged
        assertTrue(
            SpeedometerLoopMath.shouldAnimate(
                animate = true,
                isChargingOrPlugged = false,
                isPreviewOrMockup = true,
                isThumbnail = false,
            ),
        )
        // Plugged AOD always animates
        assertTrue(
            SpeedometerLoopMath.shouldAnimate(
                animate = true,
                isChargingOrPlugged = true,
                isPreviewOrMockup = false,
                isThumbnail = false,
            ),
        )
        // Explicitly paused or static style picker thumbnail stays paused
        assertFalse(
            SpeedometerLoopMath.shouldAnimate(
                animate = false,
                isChargingOrPlugged = true,
                isPreviewOrMockup = false,
                isThumbnail = false,
            ),
        )
        assertFalse(
            SpeedometerLoopMath.shouldAnimate(
                animate = true,
                isChargingOrPlugged = true,
                isPreviewOrMockup = true,
                isThumbnail = true,
            ),
        )
    }

    @Test
    fun defaultPreferencesNeverStopAodAnimationAfterTimeout() {
        assertEquals(0, UserPreferences().powerSavingSeconds)
    }

    @Test
    fun centeredOrbitStylesHaveCenterScrimEnabledToPreventTextClutter() {
        assertTrue(SpeedometerLoopMath.needsCenterMask(SpeedometerStyle.ATOM_ORBITS))
        assertTrue(SpeedometerLoopMath.needsCenterMask(SpeedometerStyle.SPIROGRAPH_FLOWER))
        assertTrue(SpeedometerLoopMath.needsCenterMask(SpeedometerStyle.ORBITAL_SWIRL))
        assertTrue(SpeedometerLoopMath.needsCenterMask(SpeedometerStyle.SPIRAL_VORTEX))
    }
}
