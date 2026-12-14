package com.dali951.chargeflow.ui.components.aod

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.dali951.chargeflow.data.prefs.SpeedometerStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Styles 24–34: Funnel, organic double ring, blob wave, braided ring, orbital swirl, offset triple rings, analog gauge, stacked bars, equalizer, atom orbits, spirograph flower. */
internal fun DrawScope.drawArtFamily(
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
    val animAngle = if (isCharging) phase * 2f * PI.toFloat() else 0f

    when (index) {
        // 24. INVERTED_FUNNEL (tapering horizontal bars above text)
        23 -> {
            val count = 7
            val activeCount = (count * p).toInt()
            val barH = minDim * 0.028f
            val gap = minDim * 0.026f
            val topY = cy - minDim * 0.34f
            for (i in 0 until count) {
                val widthFrac = 0.72f - (i.toFloat() / (count - 1)) * 0.54f
                val w = minDim * widthFrac
                val y = topY + i * (barH + gap)
                val fromBottom = count - 1 - i
                val active = fromBottom < activeCount
                val wave = if (isCharging && active) SpeedometerLoopMath.periodicWave(fromBottom.toFloat() / count, phase) else 1f
                val alpha = if (isCharging && active) 0.54f + 0.46f * wave else 1f
                val animW = if (isCharging && active) w * (1f + 0.06f * wave * wave) else w
                drawRoundRect(
                    color = if (active) accent.copy(alpha = alpha) else track,
                    topLeft = Offset(cx - animW / 2f, y),
                    size = Size(animW, barH),
                    cornerRadius = CornerRadius(barH / 2f, barH / 2f),
                )
            }
        }
        // 25. ORGANIC_DOUBLE_RING
        24 -> {
            val baseR = minDim * 0.40f
            for (ring in 0 until 2) {
                val path = Path()
                val steps = 90
                val freq = if (ring == 0) 5f else 4f
                val amp = minDim * (if (ring == 0) 0.024f else 0.018f)
                val shift = (if (isCharging) SpeedometerLoopMath.wavePhaseRad(SpeedometerStyle.ORGANIC_DOUBLE_RING, phase, layer = ring) else 0f) + ring * 1.2f
                for (i in 0..steps) {
                    val t = (i.toFloat() / steps) * 2f * PI.toFloat()
                    val r = baseR + sin(t * freq + shift) * amp
                    val x = cx + cos(t - PI.toFloat() / 2f) * r
                    val y = cy + sin(t - PI.toFloat() / 2f) * r
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                if (ring == 0) {
                    drawPath(path, track, style = Stroke(minDim * 0.018f))
                    val pm = PathMeasure().apply { setPath(path, false) }
                    val seg = Path()
                    pm.getSegment(0f, pm.length * p, seg, true)
                    drawPath(seg, accent, style = Stroke(minDim * 0.025f, cap = StrokeCap.Round))
                } else {
                    drawPath(path, accent.copy(alpha = 0.42f), style = Stroke(minDim * 0.013f))
                }
            }
        }
        // 26. BLOB_WAVE
        25 -> {
            val path = Path()
            val steps = 100
            val baseR = minDim * 0.39f
            val waveShift = if (isCharging) SpeedometerLoopMath.wavePhaseRad(SpeedometerStyle.BLOB_WAVE, phase) else 0f
            for (i in 0..steps) {
                val t = (i.toFloat() / steps) * 2f * PI.toFloat()
                val r = baseR + sin(t * 4f + waveShift) * minDim * 0.050f + cos(t * 3f - waveShift) * minDim * 0.020f
                val x = cx + cos(t - PI.toFloat() / 2f) * r
                val y = cy + sin(t - PI.toFloat() / 2f) * r
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, track, style = Stroke(minDim * 0.022f))
            val pm = PathMeasure().apply { setPath(path, false) }
            val seg = Path()
            pm.getSegment(0f, pm.length * p, seg, true)
            drawPath(seg, brush, style = Stroke(minDim * 0.027f, cap = StrokeCap.Round))
        }
        // 27. BRAIDED_RING
        26 -> {
            val baseR = minDim * 0.40f
            val steps = 120
            val braidShift = if (isCharging) SpeedometerLoopMath.wavePhaseRad(SpeedometerStyle.BRAIDED_RING, phase) else 0f
            for (strand in 0 until 2) {
                val path = Path()
                val strandOffset = strand * PI.toFloat()
                for (i in 0..steps) {
                    val t = (i.toFloat() / steps) * 2f * PI.toFloat()
                    val r = baseR + sin(t * 8f + strandOffset + braidShift) * minDim * 0.030f
                    val x = cx + cos(t - PI.toFloat() / 2f) * r
                    val y = cy + sin(t - PI.toFloat() / 2f) * r
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, track.copy(alpha = 0.55f), style = Stroke(minDim * 0.014f))
                val pm = PathMeasure().apply { setPath(path, false) }
                val seg = Path()
                pm.getSegment(0f, pm.length * p, seg, true)
                drawPath(seg, accent.copy(alpha = if (strand == 0) 1f else 0.62f), style = Stroke(minDim * 0.020f, cap = StrokeCap.Round))
            }
        }
        // 28. ORBITAL_SWIRL
        27 -> {
            for (i in 0 until 4) {
                val rotDeg = if (isCharging) SpeedometerLoopMath.rotationDeg(SpeedometerStyle.ORBITAL_SWIRL, phase, layer = i) else 0f
                val angle = i * 45f + rotDeg
                rotate(angle, Offset(cx, cy)) {
                    val rx = minDim * 0.43f
                    val ry = minDim * 0.37f
                    val oval = Rect(cx - rx, cy - ry, cx + rx, cy + ry)
                    drawArc(
                        color = accent.copy(alpha = if (i < (p * 4f).toInt().coerceAtLeast(1)) 0.85f else 0.22f),
                        startAngle = 0f,
                        sweepAngle = 210f * p.coerceAtLeast(0.25f),
                        useCenter = false,
                        topLeft = oval.topLeft,
                        size = oval.size,
                        style = Stroke(minDim * 0.015f, cap = StrokeCap.Round),
                    )
                }
            }
        }
        // 29. OFFSET_TRIPLE_RINGS
        28 -> {
            val baseR = minDim * 0.42f
            for (i in 0 until 3) {
                val r = baseR - i * minDim * 0.032f
                val tl = Offset(cx - r, cy - r)
                val s = Size(r * 2f, r * 2f)
                val rotDeg = if (isCharging) SpeedometerLoopMath.rotationDeg(SpeedometerStyle.OFFSET_TRIPLE_RINGS, phase, layer = i) else 0f
                drawArc(track.copy(alpha = 0.48f), -90f, 360f, false, tl, s, style = Stroke(minDim * 0.012f))
                drawArc(
                    accent.copy(alpha = 1f - i * 0.24f),
                    -90f + i * 28f + rotDeg,
                    (360f * p * (1f - i * 0.1f)).coerceAtLeast(15f),
                    false,
                    tl,
                    s,
                    style = Stroke(minDim * 0.017f, cap = StrokeCap.Round),
                )
            }
        }
        // 30. ANALOG_GAUGE (classic speedometer dial with ticks and needle)
        29 -> {
            val dialCy = cy + minDim * 0.08f
            val r = minDim * 0.39f
            val tl = Offset(cx - r, dialCy - r)
            val s = Size(r * 2f, r * 2f)
            val sweep = 150f * p
            drawArc(track, 195f, 150f, false, tl, s, style = Stroke(minDim * 0.018f, cap = StrokeCap.Round))
            drawArc(accent, 195f, sweep, false, tl, s, style = Stroke(minDim * 0.024f, cap = StrokeCap.Round))
            if (isCharging && p > 0.03f) {
                drawArcGlowComet(195f, sweep, phase, tl, s, minDim * 0.024f, accent)
            }
            val ticks = 11
            for (i in 0 until ticks) {
                val frac = i.toFloat() / (ticks - 1)
                val rad = Math.toRadians((195f + 150f * frac).toDouble())
                val inner = if (i % 2 == 0) r * 0.83f else r * 0.90f
                val active = frac <= p
                val w = if (isCharging && active) SpeedometerLoopMath.periodicWave(frac, phase) else 1f
                val alpha = if (isCharging && active) 0.58f + 0.42f * w else 1f
                drawLine(
                    color = if (active) accent.copy(alpha = alpha) else track,
                    start = Offset(cx + (cos(rad) * inner).toFloat(), dialCy + (sin(rad) * inner).toFloat()),
                    end = Offset(cx + (cos(rad) * r).toFloat(), dialCy + (sin(rad) * r).toFloat()),
                    strokeWidth = minDim * (if (i % 2 == 0) 0.018f else 0.011f),
                    cap = StrokeCap.Round,
                )
            }
            val needleBreath = if (isCharging) 1.4f * sin(animAngle) else 0f
            val needleDeg = (195f + 150f * p + needleBreath).coerceIn(195f, 345f)
            val nRad = Math.toRadians(needleDeg.toDouble())
            val nLen = r * 0.78f
            drawLine(
                color = Color.White,
                start = Offset(cx, dialCy),
                end = Offset(cx + (cos(nRad) * nLen).toFloat(), dialCy + (sin(nRad) * nLen).toFloat()),
                strokeWidth = minDim * 0.022f,
                cap = StrokeCap.Round,
            )
            val hubPulse = if (isCharging) 0.5f + 0.5f * sin(animAngle) else 0f
            if (isCharging) {
                drawCircle(accent.copy(alpha = 0.25f * hubPulse), minDim * (0.052f + 0.015f * hubPulse), Offset(cx, dialCy))
            }
            drawCircle(accent, minDim * 0.036f, Offset(cx, dialCy))
        }
        // 31. STACKED_BARS (6 equal-width horizontal bars stacking bottom-to-top)
        30 -> {
            val count = 6
            val barW = minDim * 0.52f
            val barH = minDim * 0.044f
            val gap = minDim * 0.025f
            val topY = cy - minDim * 0.34f
            val activeCount = (count * p + 0.4f).toInt().coerceIn(0, count)
            for (i in 0 until count) {
                val fromBottom = count - 1 - i
                val active = fromBottom < activeCount
                val w = if (isCharging && active) SpeedometerLoopMath.periodicWave(fromBottom.toFloat() / count, phase) else 1f
                val alpha = if (isCharging && active) 0.52f + 0.48f * w else 1f
                val animW = if (isCharging && active) barW * (1f + 0.05f * w * w) else barW
                drawRoundRect(
                    color = if (active) accent.copy(alpha = alpha) else track,
                    topLeft = Offset(cx - animW / 2f, topY + i * (barH + gap)),
                    size = Size(animW, barH),
                    cornerRadius = CornerRadius(barH / 2f, barH / 2f),
                )
            }
        }
        // 32. EQUALIZER_BARS (ascending vertical bars filling left-to-right)
        31 -> {
            val count = 15
            val totalW = minDim * 0.78f
            val slot = totalW / count
            val barW = slot * 0.56f
            val startX = cx - totalW / 2f + (slot - barW) / 2f
            val baseY = cy + minDim * 0.06f
            val maxH = minDim * 0.36f
            val activeCount = (count * p).toInt()
            for (i in 0 until count) {
                val frac = (i + 1f) / count
                val active = i < activeCount
                val wobble = if (isCharging && active) 1f + 0.14f * sin(animAngle + i * 0.7f) else 1f
                val w = if (isCharging && active) SpeedometerLoopMath.periodicWave(i.toFloat() / count, phase) else 1f
                val alpha = if (isCharging && active) 0.68f + 0.32f * w else 1f
                val h = (maxH * (0.22f + 0.78f * frac) * wobble).coerceAtMost(maxH)
                drawRoundRect(
                    color = if (active) accent.copy(alpha = alpha) else track,
                    topLeft = Offset(startX + i * slot, baseY - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                )
            }
        }
        // 33. ATOM_ORBITS (3 intersecting tilted ellipses)
        32 -> {
            val rx = minDim * 0.44f
            val ry = minDim * 0.18f
            for (i in 0 until 3) {
                val rotDeg = if (isCharging) SpeedometerLoopMath.rotationDeg(SpeedometerStyle.ATOM_ORBITS, phase, layer = i) else 0f
                rotate(i * 60f + rotDeg, Offset(cx, cy)) {
                    val oval = Rect(cx - rx, cy - ry, cx + rx, cy + ry)
                    drawOval(track.copy(alpha = 0.50f), oval.topLeft, oval.size, style = Stroke(minDim * 0.012f))
                    drawArc(
                        accent,
                        startAngle = rotDeg * 2f + i * 120f,
                        sweepAngle = 210f * p.coerceAtLeast(0.25f),
                        useCenter = false,
                        topLeft = oval.topLeft,
                        size = oval.size,
                        style = Stroke(minDim * 0.019f, cap = StrokeCap.Round),
                    )
                }
            }
        }
        // 34. SPIROGRAPH_FLOWER (6 intersecting lotus ellipses)
        33 -> {
            val rx = minDim * 0.44f
            val ry = minDim * 0.20f
            for (i in 0 until 6) {
                val rotDeg = if (isCharging) SpeedometerLoopMath.rotationDeg(SpeedometerStyle.SPIROGRAPH_FLOWER, phase, layer = i) else 0f
                rotate(i * 30f + rotDeg, Offset(cx, cy)) {
                    val oval = Rect(cx - rx, cy - ry, cx + rx, cy + ry)
                    val active = i < (6f * p).toInt().coerceAtLeast(1)
                    drawOval(
                        color = if (active) accent.copy(alpha = 0.75f) else track.copy(alpha = 0.42f),
                        topLeft = oval.topLeft,
                        size = oval.size,
                        style = Stroke(minDim * 0.013f),
                    )
                }
            }
        }
    }
}
