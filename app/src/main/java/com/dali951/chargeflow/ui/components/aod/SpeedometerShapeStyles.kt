package com.dali951.chargeflow.ui.components.aod

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import com.dali951.chargeflow.data.prefs.SpeedometerStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Styles 13–23: Tapered dots, spiral vortex, dense dash, vertical capsule, liquid sphere, dashed squircle, heart, horizontal bar, live waveform, dual ring, corner brackets. */
internal fun DrawScope.drawShapeFamily(
    index: Int,
    progress: Float,
    phase: Float,
    accent: Color,
    brush: Brush,
    linearBrush: Brush,
    track: Color,
    isCharging: Boolean,
) {
    val p = progress.coerceIn(0f, 1f)
    val minDim = size.minDimension
    val cx = size.width / 2f
    val cy = size.height / 2f

    when (index) {
        // 13. TAPERED_DOT_RING
        12 -> {
            val count = 34
            val r = minDim * 0.42f
            val rot = if (isCharging) SpeedometerLoopMath.rotationDeg(SpeedometerStyle.TAPERED_DOT_RING, phase) else 0f
            for (i in 0 until count) {
                val frac = i.toFloat() / count
                val rad = Math.toRadians((-90f + frac * 360f + rot).toDouble())
                val active = frac <= p
                val radiusScale = 0.35f + 0.65f * ((1f - (if (active) (p - frac) / p.coerceAtLeast(0.01f) else 1f)).coerceIn(0f, 1f))
                drawCircle(
                    color = if (active) accent.copy(alpha = 0.4f + 0.6f * radiusScale) else track,
                    radius = minDim * (0.008f + 0.014f * radiusScale),
                    center = Offset(cx + (cos(rad) * r).toFloat(), cy + (sin(rad) * r).toFloat()),
                )
            }
        }
        // 14. SPIRAL_VORTEX
        13 -> {
            val arms = 18
            val rings = 5
            for (ring in 0 until rings) {
                val r = minDim * (0.33f + ring * 0.032f)
                val rot = if (isCharging) SpeedometerLoopMath.rotationDeg(SpeedometerStyle.SPIRAL_VORTEX, phase, layer = ring) else 0f
                for (a in 0 until arms) {
                    val frac = a.toFloat() / arms
                    val twist = ring * 11f + rot
                    val rad = Math.toRadians((-90f + frac * 360f + twist).toDouble())
                    val active = frac <= p
                    drawCircle(
                        color = if (active) accent.copy(alpha = 0.35f + 0.65f * (1f - ring / rings.toFloat())) else track.copy(alpha = 0.40f),
                        radius = minDim * (0.012f - ring * 0.0014f),
                        center = Offset(cx + (cos(rad) * r).toFloat(), cy + (sin(rad) * r).toFloat()),
                    )
                }
            }
        }
        // 15. DENSE_DASH_RING
        14 -> {
            val count = 48
            val outerR = minDim * 0.435f
            val innerR = minDim * 0.35f
            val activeCount = (count * p).toInt()
            for (i in 0 until count) {
                val rad = Math.toRadians((-90f + (360f / count) * i).toDouble())
                val active = i < activeCount
                val w = if (isCharging && active) SpeedometerLoopMath.periodicWave(i.toFloat() / count, phase) else 1f
                val alpha = if (isCharging && active) 0.56f + 0.44f * w else 1f
                val extraOuter = if (isCharging && active) minDim * 0.014f * w * w else 0f
                drawLine(
                    color = if (active) accent.copy(alpha = alpha) else track,
                    start = Offset(cx + (cos(rad) * innerR).toFloat(), cy + (sin(rad) * innerR).toFloat()),
                    end = Offset(cx + (cos(rad) * (outerR + extraOuter)).toFloat(), cy + (sin(rad) * (outerR + extraOuter)).toFloat()),
                    strokeWidth = minDim * 0.016f,
                    cap = StrokeCap.Round,
                )
            }
        }
        // 16. VERTICAL_CAPSULE (vertical pill battery to left of text)
        15 -> {
            val pillW = minDim * 0.21f
            val pillH = minDim * 0.68f
            val left = cx - minDim * 0.35f
            val top = cy - pillH / 2f
            val corner = pillW / 2f
            drawRoundRect(
                color = track,
                topLeft = Offset(left, top),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = minDim * 0.024f),
            )
            val pad = minDim * 0.032f
            val innerW = pillW - pad * 2f
            val maxInnerH = pillH - pad * 2f
            val innerH = maxInnerH * p
            if (innerH > 2f) {
                val innerLeft = left + pad
                val innerTop = top + pad
                val innerClip = Path().apply {
                    addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            left = innerLeft,
                            top = innerTop,
                            right = innerLeft + innerW,
                            bottom = innerTop + maxInnerH,
                            cornerRadius = CornerRadius(innerW / 2f, innerW / 2f),
                        ),
                    )
                }
                clipPath(innerClip) {
                    val fillTop = innerTop + maxInnerH - innerH
                    if (isCharging && p > 0.04f) {
                        val amp = minDim * (if (p < 0.96f) 0.018f else 0.008f)
                        val wavePath = Path().apply {
                            moveTo(innerLeft, innerTop + maxInnerH + 2f)
                            lineTo(innerLeft, fillTop)
                            val steps = 20
                            for (i in 0..steps) {
                                val t = i.toFloat() / steps
                                val x = innerLeft + t * innerW
                                val y = fillTop + sin(t * 2f * PI.toFloat() + phase * 2f * PI.toFloat()) * amp
                                lineTo(x, y)
                            }
                            lineTo(innerLeft + innerW, innerTop + maxInnerH + 2f)
                            close()
                        }
                        drawPath(wavePath, accent)
                        val env = SpeedometerLoopMath.windowedSweepAlpha(phase)
                        if (env > 0.01f) {
                            val bandH = (innerH * 0.32f).coerceAtLeast(minDim * 0.05f)
                            val bandCenterY = (innerTop + maxInnerH) - innerH * phase
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.38f * env), Color.Transparent),
                                    startY = bandCenterY - bandH / 2f,
                                    endY = bandCenterY + bandH / 2f,
                                ),
                                topLeft = Offset(innerLeft, fillTop),
                                size = Size(innerW, innerH),
                            )
                        }
                    } else {
                        drawRect(
                            color = accent,
                            topLeft = Offset(innerLeft, fillTop),
                            size = Size(innerW, innerH),
                        )
                    }
                }
            }
        }
        // 17. LIQUID_SPHERE
        16 -> {
            val r = minDim * 0.41f
            val circlePath = Path().apply {
                addOval(Rect(cx - r, cy - r, cx + r, cy + r))
            }
            clipPath(circlePath) {
                val fillTopY = (cy + r) - (2f * r * p.coerceAtMost(0.95f))
                val amp = when {
                    p < 0.03f -> 0f
                    p > 0.94f -> minDim * 0.020f
                    else -> minDim * 0.038f
                }
                val shift = if (isCharging) phase * 2f * PI.toFloat() else 0.4f
                val wavePath = Path().apply {
                    moveTo(cx - r, cy + r + 4f)
                    lineTo(cx - r, fillTopY)
                    val steps = 40
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps
                        val x = cx - r + t * 2f * r
                        val y = fillTopY + sin(t * 2f * PI.toFloat() + shift) * amp
                        lineTo(x, y)
                    }
                    lineTo(cx + r, cy + r + 4f)
                    close()
                }
                drawPath(wavePath, accent.copy(alpha = 0.30f))
                val waveBack = Path().apply {
                    moveTo(cx - r, cy + r + 4f)
                    lineTo(cx - r, fillTopY)
                    val steps = 40
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps
                        val x = cx - r + t * 2f * r
                        val y = fillTopY + cos(t * 2f * PI.toFloat() - shift) * amp * 0.72f
                        lineTo(x, y)
                    }
                    lineTo(cx + r, cy + r + 4f)
                    close()
                }
                drawPath(waveBack, accent.copy(alpha = 0.18f))
            }
            drawCircle(accent, r, Offset(cx, cy), style = Stroke(minDim * 0.026f))
        }
        // 18. DASHED_SQUIRCLE
        17 -> {
            val box = minDim * 0.76f
            val corner = minDim * 0.18f
            val rect = Rect(cx - box / 2f, cy - box / 2f, cx + box / 2f, cy + box / 2f)
            val fullPath = Path().apply {
                // Start at top-center clockwise
                moveTo(cx, rect.top)
                lineTo(rect.right - corner, rect.top)
                quadraticTo(rect.right, rect.top, rect.right, rect.top + corner)
                lineTo(rect.right, rect.bottom - corner)
                quadraticTo(rect.right, rect.bottom, rect.right - corner, rect.bottom)
                lineTo(rect.left + corner, rect.bottom)
                quadraticTo(rect.left, rect.bottom, rect.left, rect.bottom - corner)
                lineTo(rect.left, rect.top + corner)
                quadraticTo(rect.left, rect.top, rect.left + corner, rect.top)
                close()
            }
            val dash = minDim * 0.055f
            val gap = minDim * 0.042f
            val dashOffset = if (isCharging) SpeedometerLoopMath.dashOffset(phase, dash + gap) else 0f
            val trackEffect = PathEffect.dashPathEffect(floatArrayOf(dash, gap), 0f)
            val activeEffect = PathEffect.dashPathEffect(floatArrayOf(dash, gap), dashOffset)
            val sw = minDim * 0.032f
            drawPath(fullPath, track, style = Stroke(sw, cap = StrokeCap.Round, pathEffect = trackEffect))
            val pm = PathMeasure().apply { setPath(fullPath, false) }
            val seg = Path()
            pm.getSegment(0f, pm.length * p, seg, true)
            drawPath(seg, accent, style = Stroke(sw, cap = StrokeCap.Round, pathEffect = activeEffect))
        }
        // 19. HEART_OUTLINE
        18 -> {
            val heartPath = Path()
            val steps = 120
            val pulseScale = if (isCharging) 1f + 0.025f * sin(phase * 2f * PI.toFloat()) else 1f
            val scale = minDim * 0.0245f * pulseScale
            for (i in 0..steps) {
                val t = (i.toFloat() / steps) * 2.0 * PI
                val hx = 16.0 * sin(t).pow(3.0)
                val hy = -(13.0 * cos(t) - 5.0 * cos(2 * t) - 2.0 * cos(3 * t) - cos(4 * t))
                val x = cx + (hx * scale).toFloat()
                val y = cy + (hy * scale).toFloat() - minDim * 0.02f
                if (i == 0) heartPath.moveTo(x, y) else heartPath.lineTo(x, y)
            }
            heartPath.close()
            val sw = minDim * 0.032f
            drawPath(heartPath, track, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
            val pm = PathMeasure().apply { setPath(heartPath, false) }
            val activeLen = pm.length * p
            val active = Path()
            pm.getSegment(0f, activeLen, active, true)
            drawPath(active, brush, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (isCharging && activeLen > 12f) {
                val env = SpeedometerLoopMath.windowedSweepAlpha(phase)
                if (env > 0.01f) {
                    val sparkLen = activeLen * 0.22f
                    val startDist = (activeLen - sparkLen) * phase
                    val spark = Path()
                    pm.getSegment(startDist, startDist + sparkLen, spark, true)
                    drawPath(spark, Color.White.copy(alpha = 0.45f * env), style = Stroke(sw * 0.72f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
        // 20. HORIZONTAL_BAR
        19 -> {
            val barW = minDim * 0.82f
            val barH = minDim * 0.11f
            val left = cx - barW / 2f
            val top = cy + minDim * 0.22f
            val r = barH / 2f
            drawRoundRect(track, Offset(left, top), Size(barW, barH), CornerRadius(r, r))
            val fillW = (barW * p).coerceAtLeast(barH * 0.6f)
            drawRoundRect(linearBrush, Offset(left, top), Size(fillW, barH), CornerRadius(r, r))
            if (isCharging && fillW > barH) {
                val env = SpeedometerLoopMath.windowedSweepAlpha(phase)
                if (env > 0.01f) {
                    val fillClip = Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                left = left,
                                top = top,
                                right = left + fillW,
                                bottom = top + barH,
                                cornerRadius = CornerRadius(r, r),
                            ),
                        )
                    }
                    clipPath(fillClip) {
                        val bandW = (fillW * 0.36f).coerceAtLeast(barH)
                        val bandCenterX = left + fillW * phase
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.42f * env), Color.Transparent),
                                startX = bandCenterX - bandW / 2f,
                                endX = bandCenterX + bandW / 2f,
                            ),
                            topLeft = Offset(left, top),
                            size = Size(fillW, barH),
                        )
                    }
                }
            }
        }
        // 21. LIVE_WAVEFORM
        20 -> {
            val startX = cx - minDim * 0.39f
            val totalW = minDim * 0.78f
            val baseY = cy - minDim * 0.21f
            val steps = 64
            val fullPath = Path()
            val activePath = Path()
            val shift = if (isCharging) phase * 2f * PI.toFloat() else 0.3f
            for (i in 0..steps) {
                val t = i.toFloat() / steps
                val x = startX + t * totalW
                val env = sin(t * PI.toFloat())
                val y = baseY + (sin(t * 5f * PI.toFloat() - shift) * 0.65f + sin(t * 9f * PI.toFloat() + shift) * 0.35f) * minDim * 0.11f * env
                if (i == 0) {
                    fullPath.moveTo(x, y); activePath.moveTo(x, y)
                } else {
                    fullPath.lineTo(x, y)
                    if (t <= p) activePath.lineTo(x, y)
                }
            }
            drawPath(fullPath, track, style = Stroke(minDim * 0.022f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(activePath, accent, style = Stroke(minDim * 0.030f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        // 22. DUAL_CONCENTRIC_RING
        21 -> {
            val outerR = minDim * 0.43f
            val innerR = minDim * 0.36f
            val orbitDeg = if (isCharging) SpeedometerLoopMath.rotationDeg(SpeedometerStyle.DUAL_CONCENTRIC_RING, phase) else 0f
            drawCircle(track, outerR, Offset(cx, cy), style = Stroke(minDim * 0.014f))
            drawArc(
                accent.copy(alpha = 0.55f),
                -90f + orbitDeg,
                120f,
                false,
                Offset(cx - outerR, cy - outerR),
                Size(outerR * 2f, outerR * 2f),
                style = Stroke(minDim * 0.016f, cap = StrokeCap.Round),
            )
            val tl = Offset(cx - innerR, cy - innerR)
            val sz = Size(innerR * 2f, innerR * 2f)
            val sweep = (360f * p).coerceAtLeast(1f)
            drawArc(track, -90f, 360f, false, tl, sz, style = Stroke(minDim * 0.034f))
            drawArc(brush, -90f, sweep, false, tl, sz, style = Stroke(minDim * 0.034f, cap = StrokeCap.Round))
            if (isCharging && p > 0.02f) {
                drawArcGlowComet(-90f, sweep, phase, tl, sz, minDim * 0.034f, accent)
            }
        }
        // 23. CORNER_BRACKETS
        22 -> {
            val breath = if (isCharging) 0.012f * sin(phase * 2f * PI.toFloat()) else 0f
            val half = minDim * (0.39f + breath)
            val arm = minDim * 0.16f
            val sw = minDim * 0.030f
            val corners = listOf(
                Triple(Offset(cx - half, cy - half), 1f, 1f),
                Triple(Offset(cx + half, cy - half), -1f, 1f),
                Triple(Offset(cx + half, cy + half), -1f, -1f),
                Triple(Offset(cx - half, cy + half), 1f, -1f),
            )
            corners.forEachIndexed { idx, (pt, dx, dy) ->
                val active = p >= (idx + 0.1f) / 4f
                val w = if (isCharging && active) SpeedometerLoopMath.periodicWave(idx / 4f, phase) else 1f
                val alpha = if (isCharging && active) 0.55f + 0.45f * w else 1f
                val c = if (active) accent.copy(alpha = alpha) else track
                val drawSw = if (isCharging && active) sw * (1f + 0.18f * w * w) else sw
                drawLine(c, pt, Offset(pt.x + dx * arm, pt.y), drawSw, StrokeCap.Square)
                drawLine(c, pt, Offset(pt.x, pt.y + dy * arm), drawSw, StrokeCap.Square)
            }
        }
    }
}
