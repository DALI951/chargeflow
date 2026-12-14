package com.dali951.chargeflow.ui.components.aod

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Styles 1–12: Classic arcs, radial ticks, dots, arches, triple wave, flanking dot matrix, bottom cradle arcs. */
internal fun DrawScope.drawArcFamily(
    index: Int,
    progress: Float,
    phase: Float,
    accent: Color,
    brush: Brush,
    track: Color,
    isCharging: Boolean,
) {
    val p = progress.coerceIn(0f, 1f)
    val minDim = size.minDimension
    val cx = size.width / 2f
    val cy = size.height / 2f
    val pulse = if (isCharging) 0.5f + 0.5f * sin(phase * 2f * PI.toFloat()) else 0f

    when (index) {
        // 1. THIN_ARC
        0 -> {
            val sw = minDim * 0.036f
            val inset = sw / 2f + minDim * 0.06f
            val s = Size(minDim - inset * 2f, minDim - inset * 2f)
            val tl = Offset(cx - s.width / 2f, cy - s.height / 2f)
            val sweep = (270f * p).coerceAtLeast(1f)
            drawArc(track, 135f, 270f, false, tl, s, style = Stroke(sw, cap = StrokeCap.Round))
            drawArc(brush, 135f, sweep, false, tl, s, style = Stroke(sw, cap = StrokeCap.Round))
            if (isCharging && p > 0.02f) {
                drawArcGlowComet(135f, sweep, phase, tl, s, sw, accent)
                val endRad = Math.toRadians((135f + 270f * p).toDouble())
                val r = s.width / 2f
                drawCircle(
                    accent.copy(alpha = 0.22f + 0.30f * pulse),
                    sw * (1.25f + 0.35f * pulse),
                    Offset(cx + (cos(endRad) * r).toFloat(), cy + (sin(endRad) * r).toFloat()),
                )
            }
        }
        // 2. THICK_RING_FULL
        1 -> {
            val sw = minDim * 0.095f
            val inset = sw / 2f + minDim * 0.05f
            val s = Size(minDim - inset * 2f, minDim - inset * 2f)
            val tl = Offset(cx - s.width / 2f, cy - s.height / 2f)
            val sweep = (360f * p).coerceAtLeast(1f)
            drawArc(track, -90f, 360f, false, tl, s, style = Stroke(sw))
            drawArc(brush, -90f, sweep, false, tl, s, style = Stroke(sw, cap = StrokeCap.Round))
            if (isCharging && p > 0.02f) {
                drawArcGlowComet(-90f, sweep, phase, tl, s, sw, accent)
            }
        }
        // 3. THICK_ARC_OPEN (default)
        2 -> {
            val sw = minDim * 0.075f
            val inset = sw / 2f + minDim * 0.055f
            val s = Size(minDim - inset * 2f, minDim - inset * 2f)
            val tl = Offset(cx - s.width / 2f, cy - s.height / 2f)
            val sweep = (264f * p).coerceAtLeast(1f)
            drawArc(track, 138f, 264f, false, tl, s, style = Stroke(sw, cap = StrokeCap.Round))
            drawArc(brush, 138f, sweep, false, tl, s, style = Stroke(sw, cap = StrokeCap.Round))
            if (isCharging && p > 0.02f) {
                drawArcGlowComet(138f, sweep, phase, tl, s, sw, accent)
                val endRad = Math.toRadians((138f + sweep).toDouble())
                val r = s.width / 2f
                drawCircle(
                    accent.copy(alpha = 0.16f + 0.24f * pulse),
                    sw * (0.95f + 0.22f * pulse),
                    Offset(cx + (cos(endRad) * r).toFloat(), cy + (sin(endRad) * r).toFloat()),
                )
            }
        }
        // 4. RADIAL_TICKS_OPEN
        3 -> {
            val count = 30
            val outerR = minDim * 0.44f
            val innerR = minDim * 0.37f
            val sw = minDim * 0.018f
            val activeCount = (count * p).toInt()
            for (i in 0 until count) {
                val deg = 135f + (270f / (count - 1)) * i
                val rad = Math.toRadians(deg.toDouble())
                val active = i < activeCount
                val w = if (isCharging && active) SpeedometerLoopMath.periodicWave(i.toFloat() / count, phase) else 1f
                val alpha = if (isCharging && active) 0.58f + 0.42f * w else 1f
                val extraOuter = if (isCharging && active) sw * 0.65f * w * w else 0f
                drawLine(
                    color = if (active) accent.copy(alpha = alpha) else track,
                    start = Offset(cx + (cos(rad) * innerR).toFloat(), cy + (sin(rad) * innerR).toFloat()),
                    end = Offset(cx + (cos(rad) * (outerR + extraOuter)).toFloat(), cy + (sin(rad) * (outerR + extraOuter)).toFloat()),
                    strokeWidth = sw,
                    cap = StrokeCap.Round,
                )
            }
        }
        // 5. RADIAL_BARS_FULL
        4 -> {
            val count = 28
            val outerR = minDim * 0.44f
            val innerR = minDim * 0.34f
            val sw = minDim * 0.032f
            val activeCount = (count * p).toInt()
            for (i in 0 until count) {
                val deg = -90f + (360f / count) * i
                val rad = Math.toRadians(deg.toDouble())
                val active = i < activeCount
                val w = if (isCharging && active) SpeedometerLoopMath.periodicWave(i.toFloat() / count, phase) else 1f
                val alpha = if (isCharging && active) 0.58f + 0.42f * w else 1f
                val extraOuter = if (isCharging && active) minDim * 0.014f * w * w else 0f
                drawLine(
                    color = if (active) accent.copy(alpha = alpha) else track,
                    start = Offset(cx + (cos(rad) * innerR).toFloat(), cy + (sin(rad) * innerR).toFloat()),
                    end = Offset(cx + (cos(rad) * (outerR + extraOuter)).toFloat(), cy + (sin(rad) * (outerR + extraOuter)).toFloat()),
                    strokeWidth = sw,
                    cap = StrokeCap.Butt,
                )
            }
        }
        // 6. RADIAL_BARS_OPEN
        5 -> {
            val count = 24
            val outerR = minDim * 0.43f
            val innerR = minDim * 0.33f
            val sw = minDim * 0.028f
            val activeCount = (count * p).toInt()
            for (i in 0 until count) {
                val deg = 135f + (270f / (count - 1)) * i
                val rad = Math.toRadians(deg.toDouble())
                val active = i < activeCount
                val w = if (isCharging && active) SpeedometerLoopMath.periodicWave(i.toFloat() / count, phase) else 1f
                val alpha = if (isCharging && active) 0.56f + 0.44f * w else 1f
                val extraOuter = if (isCharging && active) minDim * 0.015f * w * w else 0f
                drawLine(
                    color = if (active) accent.copy(alpha = alpha) else track,
                    start = Offset(cx + (cos(rad) * innerR).toFloat(), cy + (sin(rad) * innerR).toFloat()),
                    end = Offset(cx + (cos(rad) * (outerR + extraOuter)).toFloat(), cy + (sin(rad) * (outerR + extraOuter)).toFloat()),
                    strokeWidth = sw,
                    cap = StrokeCap.Round,
                )
            }
        }
        // 7. MINIMAL_TEXT — intentionally empty canvas
        6 -> Unit
        // 8. DOTTED_CIRCLE
        7 -> {
            val count = 36
            val r = minDim * 0.41f
            val dotR = minDim * 0.018f
            val activeCount = (count * p).toInt()
            for (i in 0 until count) {
                val deg = -90f + (360f / count) * i
                val rad = Math.toRadians(deg.toDouble())
                val active = i < activeCount
                val w = if (isCharging && active) SpeedometerLoopMath.periodicWave(i.toFloat() / count, phase) else 1f
                val boost = if (isCharging && active) 1f + 0.45f * w * w else 1f
                val alpha = if (isCharging && active) 0.62f + 0.38f * w else 1f
                drawCircle(
                    color = if (active) accent.copy(alpha = alpha) else track,
                    radius = dotR * boost,
                    center = Offset(cx + (cos(rad) * r).toFloat(), cy + (sin(rad) * r).toFloat()),
                )
            }
        }
        // 9. DOUBLE_DOT_ARCH
        8 -> {
            val outerN = 21
            val innerN = 17
            val archCy = cy + minDim * 0.14f
            val outerR = minDim * 0.40f
            val innerR = minDim * 0.32f
            for (i in 0 until outerN) {
                val frac = i.toFloat() / (outerN - 1)
                val rad = Math.toRadians((180f + 180f * frac).toDouble())
                val active = frac <= p
                val w = if (isCharging && active) SpeedometerLoopMath.periodicWave(frac, phase) else 1f
                val alpha = if (isCharging && active) 0.58f + 0.42f * w else 1f
                val boost = if (isCharging && active) 1f + 0.28f * w * w else 1f
                drawCircle(
                    color = if (active) accent.copy(alpha = alpha) else track,
                    radius = minDim * (0.016f + 0.008f * sin(frac * PI).toFloat()) * boost,
                    center = Offset(cx + (cos(rad) * outerR).toFloat(), archCy + (sin(rad) * outerR).toFloat()),
                )
            }
            for (i in 0 until innerN) {
                val frac = i.toFloat() / (innerN - 1)
                val rad = Math.toRadians((180f + 180f * frac).toDouble())
                val active = frac <= p
                val w = if (isCharging && active) SpeedometerLoopMath.periodicWave(frac, phase) else 1f
                val alpha = if (isCharging && active) 0.42f + 0.45f * w else 0.72f
                val boost = if (isCharging && active) 1f + 0.22f * w * w else 1f
                drawCircle(
                    color = if (active) accent.copy(alpha = alpha) else track.copy(alpha = 0.6f),
                    radius = minDim * 0.013f * boost,
                    center = Offset(cx + (cos(rad) * innerR).toFloat(), archCy + (sin(rad) * innerR).toFloat()),
                )
            }
        }
        // 10. TRIPLE_WAVE (3 layered animated sine ribbons above text)
        9 -> {
            val baseY = cy - minDim * 0.21f
            val startX = cx - minDim * 0.38f
            val totalW = minDim * 0.76f
            val activeW = totalW * p
            val steps = 54
            for (layer in 0 until 3) {
                val trackPath = Path()
                val fillPath = Path()
                val yOff = (layer - 1) * minDim * 0.036f
                val amp = minDim * (0.068f - layer * 0.01f)
                val shift = (if (isCharging) phase * 2f * PI.toFloat() else 0.3f) + layer * 0.6f
                for (s in 0..steps) {
                    val t = s.toFloat() / steps
                    val x = startX + totalW * t
                    val y = baseY + yOff + sin(t * 2.5f * PI.toFloat() - shift) * amp
                    if (s == 0) {
                        trackPath.moveTo(x, y)
                        fillPath.moveTo(x, y)
                    } else {
                        trackPath.lineTo(x, y)
                        if (x <= startX + activeW) fillPath.lineTo(x, y)
                    }
                }
                drawPath(trackPath, track, style = Stroke(minDim * 0.014f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(
                    fillPath,
                    accent.copy(alpha = 1f - layer * 0.25f),
                    style = Stroke(minDim * (0.022f - layer * 0.004f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
        // 11. SIDE_MATRIX (angled perspective flanking dot columns)
        10 -> {
            val rows = 7
            val cols = 4
            val activeRows = (rows * p).toInt()
            val topY = cy - minDim * 0.22f
            val rowGap = minDim * 0.072f
            val colGap = minDim * 0.044f
            for (side in listOf(-1, 1)) {
                for (r in 0 until rows) {
                    val fromBottom = rows - 1 - r
                    val active = fromBottom < activeRows
                    val w = if (isCharging && active) SpeedometerLoopMath.periodicWave(fromBottom.toFloat() / rows, phase) else 1f
                    for (c in 0 until cols) {
                        val x = cx + side * (minDim * 0.25f + c * colGap)
                        val slant = c * minDim * 0.028f * (if (r < rows / 2) -0.8f else 0.8f)
                        val y = topY + r * rowGap + slant
                        val depthAlpha = 0.5f + 0.5f * (1f - c / cols.toFloat())
                        val animAlpha = if (isCharging && active) (0.55f + 0.45f * w) * depthAlpha else depthAlpha
                        val boost = if (isCharging && active) 1f + 0.24f * w * w else 1f
                        drawCircle(
                            color = if (active) accent.copy(alpha = animAlpha) else track,
                            radius = minDim * (0.014f + 0.004f * (cols - c) / cols) * boost,
                            center = Offset(x, y),
                        )
                    }
                }
            }
        }
        // 12. BOTTOM_ARCS_STACK (5 stacked cradle arcs beneath text)
        11 -> {
            val layers = 5
            for (i in 0 until layers) {
                val r = minDim * (0.28f + i * 0.040f)
                val tl = Offset(cx - r, cy - r * 0.90f)
                val s = Size(r * 2f, r * 2f)
                val sw = minDim * 0.017f
                drawArc(track, 20f, 140f, false, tl, s, style = Stroke(sw, cap = StrokeCap.Round))
                val sweep = (140f * p).coerceAtLeast(1f)
                val baseAlpha = 1f - i * 0.14f
                val w = if (isCharging) SpeedometerLoopMath.periodicWave(i.toFloat() / layers, phase) else 1f
                val animAlpha = if (isCharging) (baseAlpha * (0.52f + 0.48f * w)).coerceIn(0.15f, 1f) else baseAlpha
                val animSw = if (isCharging) sw * (1f + 0.22f * w * w) else sw
                drawArc(
                    accent.copy(alpha = animAlpha),
                    160f - sweep,
                    sweep,
                    false,
                    tl,
                    s,
                    style = Stroke(animSw, cap = StrokeCap.Round),
                )
            }
        }
    }
}

/**
 * Draws a smooth luminous charging glow gliding along an arc with zero loop-boundary pop.
 * Full closed rings orbit continuously 360°; open/partial arcs smoothly fade in/out via sin^2(pi*phase).
 */
internal fun DrawScope.drawArcGlowComet(
    startDeg: Float,
    totalSweep: Float,
    phase: Float,
    topLeft: Offset,
    arcSize: Size,
    strokeWidth: Float,
    accent: Color,
) {
    if (totalSweep < 10f) return
    val cometLen = minOf(44f, totalSweep * 0.32f)
    if (totalSweep >= 355f) {
        val headStart = startDeg + phase * 360f
        drawArc(
            color = Color.White.copy(alpha = 0.34f),
            startAngle = headStart,
            sweepAngle = cometLen,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(strokeWidth * 0.72f, cap = StrokeCap.Round),
        )
        drawArc(
            color = accent.copy(alpha = 0.42f),
            startAngle = headStart - 8f,
            sweepAngle = cometLen + 16f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(strokeWidth * 1.18f, cap = StrokeCap.Round),
        )
    } else {
        val env = SpeedometerLoopMath.windowedSweepAlpha(phase)
        if (env <= 0.01f) return
        val travel = (totalSweep - cometLen).coerceAtLeast(0f)
        val headStart = startDeg + travel * phase
        drawArc(
            color = accent.copy(alpha = 0.40f * env),
            startAngle = headStart,
            sweepAngle = cometLen,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(strokeWidth * 1.18f, cap = StrokeCap.Round),
        )
        drawArc(
            color = Color.White.copy(alpha = 0.38f * env),
            startAngle = headStart + cometLen * 0.18f,
            sweepAngle = cometLen * 0.64f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(strokeWidth * 0.56f, cap = StrokeCap.Round),
        )
    }
}
