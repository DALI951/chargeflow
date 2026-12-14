package com.dali951.chargeflow.ui.components.aod

import com.dali951.chargeflow.data.prefs.SpeedometerStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure, testable loop-continuity math for every animated SpeedometerStyle.
 * Guarantees that phase=1f lands on the exact geometric equivalence class of phase=0f
 * (and C1-smooth derivatives on waves/sweeps) so infinite animations loop seamlessly
 * without any end-of-cycle stutter or jump.
 */
object SpeedometerLoopMath {

    data class LoopSpec(
        val cycleDurationMs: Int,
        val symmetryPeriodDeg: Float = 360f,
        val layerCount: Int = 1,
    )

    fun specFor(style: SpeedometerStyle): LoopSpec = when (style) {
        SpeedometerStyle.TAPERED_DOT_RING -> LoopSpec(cycleDurationMs = 4_500, symmetryPeriodDeg = 360f, layerCount = 1)
        SpeedometerStyle.SPIRAL_VORTEX -> LoopSpec(cycleDurationMs = 5_000, symmetryPeriodDeg = 360f, layerCount = 5)
        SpeedometerStyle.DUAL_CONCENTRIC_RING -> LoopSpec(cycleDurationMs = 3_200, symmetryPeriodDeg = 360f, layerCount = 1)
        SpeedometerStyle.ORGANIC_DOUBLE_RING -> LoopSpec(cycleDurationMs = 3_000, symmetryPeriodDeg = 360f, layerCount = 2)
        SpeedometerStyle.BLOB_WAVE -> LoopSpec(cycleDurationMs = 3_000, symmetryPeriodDeg = 360f, layerCount = 1)
        SpeedometerStyle.BRAIDED_RING -> LoopSpec(cycleDurationMs = 3_000, symmetryPeriodDeg = 360f, layerCount = 2)
        SpeedometerStyle.ORBITAL_SWIRL -> LoopSpec(cycleDurationMs = 4_500, symmetryPeriodDeg = 360f, layerCount = 4)
        SpeedometerStyle.OFFSET_TRIPLE_RINGS -> LoopSpec(cycleDurationMs = 4_800, symmetryPeriodDeg = 360f, layerCount = 3)
        SpeedometerStyle.ATOM_ORBITS -> LoopSpec(cycleDurationMs = 4_500, symmetryPeriodDeg = 360f, layerCount = 3)
        SpeedometerStyle.SPIROGRAPH_FLOWER -> LoopSpec(cycleDurationMs = 4_800, symmetryPeriodDeg = 180f, layerCount = 6)
        SpeedometerStyle.DASHED_SQUIRCLE -> LoopSpec(cycleDurationMs = 1_400, symmetryPeriodDeg = 360f, layerCount = 1)
        else -> LoopSpec(cycleDurationMs = 2_400, symmetryPeriodDeg = 360f, layerCount = 1)
    }

    /**
     * Converts monotonic frame elapsed nanoseconds into a continuous [0f, 1f) loop phase
     * with exact modular wrap and zero duplicate end-of-cycle stall frame.
     */
    fun framePhase(elapsedNs: Long, periodMs: Int): Float {
        if (periodMs <= 0) return 0f
        val periodNs = periodMs.toLong() * 1_000_000L
        val mod = ((elapsedNs % periodNs) + periodNs) % periodNs
        return (mod.toDouble() / periodNs.toDouble()).toFloat()
    }

    /**
     * Centralized animation activation check:
     * - Always off for static style-picker thumbnails or when explicitly paused.
     * - Always on in Design live preview / full-screen AOD preview (even when unplugged).
     * - Always on during AOD whenever plugged, charging, or full.
     */
    fun shouldAnimate(
        animate: Boolean,
        isChargingOrPlugged: Boolean,
        isPreviewOrMockup: Boolean,
        isThumbnail: Boolean,
    ): Boolean = animate && !isThumbnail && (isPreviewOrMockup || isChargingOrPlugged)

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
     * Smooth C-infinity traveling cosine wave in [0f, 1f] that is strictly equal at phase=0 and phase=1.
     */
    fun periodicWave(positionFrac: Float, phase: Float): Float {
        val angle = (positionFrac - phase) * 2f * PI.toFloat()
        return 0.5f + 0.5f * cos(angle)
    }

    /**
     * Smooth window envelope in [0f, 1f] that vanishes with zero slope at phase=0 and phase=1
     * (sin^2(pi * phase)), eliminating any pop/teleport when a glow comet sweeps open arcs or bars.
     */
    fun windowedSweepAlpha(phase: Float): Float {
        val s = sin(phase.coerceIn(0f, 1f) * PI.toFloat())
        return (s * s).coerceIn(0f, 1f)
    }

    /**
     * Exact one-pitch dash offset so marching dash rings end on the exact pixel pattern they started with.
     */
    fun dashOffset(phase: Float, pitch: Float): Float = -pitch * phase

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
