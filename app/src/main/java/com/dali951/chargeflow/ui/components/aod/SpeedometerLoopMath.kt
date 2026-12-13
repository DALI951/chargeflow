package com.dali951.chargeflow.ui.components.aod

import com.dali951.chargeflow.data.prefs.SpeedometerStyle
import kotlin.math.PI

/**
 * Pure, testable loop-continuity math for every animated SpeedometerStyle.
 * Guarantees that phase=1f lands on the exact geometric equivalence class of phase=0f
 * so infinite RepeatMode.Restart animations turn smoothly in an endless loop with zero jump/stutter.
 */
object SpeedometerLoopMath {

    data class LoopSpec(
        val cycleDurationMs: Int,
        val symmetryPeriodDeg: Float = 360f,
        val layerCount: Int = 1,
    )

    fun specFor(style: SpeedometerStyle): LoopSpec = when (style) {
        SpeedometerStyle.TAPERED_DOT_RING -> LoopSpec(cycleDurationMs = 9_000, symmetryPeriodDeg = 360f, layerCount = 1)
        SpeedometerStyle.SPIRAL_VORTEX -> LoopSpec(cycleDurationMs = 10_000, symmetryPeriodDeg = 360f, layerCount = 5)
        SpeedometerStyle.DUAL_CONCENTRIC_RING -> LoopSpec(cycleDurationMs = 3_600, symmetryPeriodDeg = 360f, layerCount = 1)
        SpeedometerStyle.ORGANIC_DOUBLE_RING -> LoopSpec(cycleDurationMs = 4_800, symmetryPeriodDeg = 360f, layerCount = 2)
        SpeedometerStyle.BLOB_WAVE -> LoopSpec(cycleDurationMs = 4_800, symmetryPeriodDeg = 360f, layerCount = 1)
        SpeedometerStyle.BRAIDED_RING -> LoopSpec(cycleDurationMs = 4_800, symmetryPeriodDeg = 360f, layerCount = 2)
        SpeedometerStyle.ORBITAL_SWIRL -> LoopSpec(cycleDurationMs = 9_000, symmetryPeriodDeg = 360f, layerCount = 4)
        SpeedometerStyle.OFFSET_TRIPLE_RINGS -> LoopSpec(cycleDurationMs = 9_000, symmetryPeriodDeg = 360f, layerCount = 3)
        SpeedometerStyle.ATOM_ORBITS -> LoopSpec(cycleDurationMs = 10_000, symmetryPeriodDeg = 360f, layerCount = 3)
        SpeedometerStyle.SPIROGRAPH_FLOWER -> LoopSpec(cycleDurationMs = 8_000, symmetryPeriodDeg = 180f, layerCount = 6)
        else -> LoopSpec(cycleDurationMs = 2_600, symmetryPeriodDeg = 360f, layerCount = 1)
    }

    /**
     * Returns continuous rotation in degrees for [phase] in [0f, 1f], strictly periodic
     * modulo [LoopSpec.symmetryPeriodDeg] so phase=1f == phase=0f with zero discontinuity.
     */
    fun rotationDeg(style: SpeedometerStyle, phase: Float, layer: Int = 0): Float = when (style) {
        SpeedometerStyle.TAPERED_DOT_RING -> phase * 360f
        SpeedometerStyle.SPIRAL_VORTEX -> if (layer % 2 == 0) phase * 360f else -phase * 360f
        SpeedometerStyle.DUAL_CONCENTRIC_RING -> phase * 360f
        SpeedometerStyle.ORBITAL_SWIRL -> if (layer % 2 == 0) phase * 360f else -phase * 360f
        SpeedometerStyle.OFFSET_TRIPLE_RINGS -> when (layer % 3) {
            0 -> phase * 360f
            1 -> -phase * 360f
            else -> phase * 720f
        }
        SpeedometerStyle.ATOM_ORBITS -> phase * 360f
        SpeedometerStyle.SPIROGRAPH_FLOWER -> phase * 180f
        else -> phase * 360f
    }

    /**
     * Returns continuous wave angle in radians for [phase] in [0f, 1f], strictly an integer
     * multiple of 2*PI at phase=1f so sin/cos contours loop seamlessly.
     */
    fun wavePhaseRad(style: SpeedometerStyle, phase: Float, layer: Int = 0): Float {
        val twoPi = (2.0 * PI).toFloat()
        return when (style) {
            SpeedometerStyle.ORGANIC_DOUBLE_RING -> if (layer % 2 == 0) phase * twoPi else -phase * twoPi
            SpeedometerStyle.BRAIDED_RING -> phase * twoPi
            else -> phase * twoPi
        }
    }

    /**
     * Styles whose looping geometry passes close to or behind the central percentage readout,
     * requiring a subtle OLED-black radial center mask so digits remain razor-sharp and uncluttered.
     */
    fun needsCenterMask(style: SpeedometerStyle): Boolean = when (style) {
        SpeedometerStyle.ATOM_ORBITS,
        SpeedometerStyle.SPIROGRAPH_FLOWER,
        SpeedometerStyle.ORBITAL_SWIRL,
        SpeedometerStyle.SPIRAL_VORTEX,
        -> true
        else -> false
    }
}
