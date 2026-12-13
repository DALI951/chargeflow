package com.dali951.chargeflow.ui.components.aod

import com.dali951.chargeflow.data.prefs.SpeedometerStyle
import org.junit.Assert.assertEquals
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

            // Primary rotation angle must match at phase=0 and phase=1 modulo its symmetry period
            val a0 = SpeedometerLoopMath.rotationDeg(style, 0f, layer = 0)
            val a1 = SpeedometerLoopMath.rotationDeg(style, 1f, layer = 0)
            assertEquals(
                "Layer 0 discontinuity on $style: start=$a0 end=$a1 period=${spec.symmetryPeriodDeg}",
                0f,
                angularDiffDeg(a0, a1, spec.symmetryPeriodDeg),
                eps,
            )

            // Secondary/multi-layer rotations must also wrap seamlessly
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
    fun centeredOrbitStylesHaveCenterScrimEnabledToPreventTextClutter() {
        assertTrue(SpeedometerLoopMath.needsCenterMask(SpeedometerStyle.ATOM_ORBITS))
        assertTrue(SpeedometerLoopMath.needsCenterMask(SpeedometerStyle.SPIROGRAPH_FLOWER))
        assertTrue(SpeedometerLoopMath.needsCenterMask(SpeedometerStyle.ORBITAL_SWIRL))
        assertTrue(SpeedometerLoopMath.needsCenterMask(SpeedometerStyle.SPIRAL_VORTEX))
    }
}
