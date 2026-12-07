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
                drawRoundRect(
                    color = if (active) accent else track,
                    topLeft = Offset(cx - w / 2f, y),
                    size = Size(w, barH),
                    cornerRadius = CornerRadius(barH / 2f, barH / 2f),
                )
            }
        }
        // 25. ORGANIC_DOUBLE_RING
        24 -> {
            val baseR = minDim * 0.38f
            for (ring in 0 until 2) {
                val path = Path()
                val steps = 90
                val freq = if (ring == 0) 5f else 4f
                val amp = minDim * (if (ring == 0) 0.026f else 0.020f)
                val shift = animAngle * (if (ring == 0) 1f else -0.8f) + ring * 1.2f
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
                    drawPath(seg, accent, style = Stroke(minDim * 0.026f, cap = StrokeCap.Round))
                } else {
                    drawPath(path, accent.copy(alpha = 0.42f), style = Stroke(minDim * 0.014f))
                }
            }
        }
        // 26. BLOB_WAVE
        25 -> {
            val path = Path()
            val steps = 100
            val baseR = minDim * 0.36f
            for (i in 0..steps) {
                val t = (i.toFloat() / steps) * 2f * PI.toFloat()
                val r = baseR + sin(t * 4f + animAngle) * minDim * 0.065f + cos(t * 3f - animAngle) * minDim * 0.025f
                val x = cx + cos(t - PI.toFloat() / 2f) * r
                val y = cy + sin(t - PI.toFloat() / 2f) * r
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, track, style = Stroke(minDim * 0.022f))
            val pm = PathMeasure().apply { setPath(path, false) }
            val seg = Path()
            pm.getSegment(0f, pm.length * p, seg, true)
            drawPath(seg, brush, style = Stroke(minDim * 0.028f, cap = StrokeCap.Round))
        }
        // 27. BRAIDED_RING
        26 -> {
            val baseR = minDim * 0.38f
            val steps = 120
            for (strand in 0 until 2) {
                val path = Path()
                val strandOffset = strand * PI.toFloat()
                for (i in 0..steps) {
                    val t = (i.toFloat() / steps) * 2f * PI.toFloat()
                    val r = baseR + sin(t * 8f + strandOffset + animAngle) * minDim * 0.036f
                    val x = cx + cos(t - PI.toFloat() / 2f) * r
                    val y = cy + sin(t - PI.toFloat() / 2f) * r
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, track.copy(alpha = 0.6f), style = Stroke(minDim * 0.015f))
                val pm = PathMeasure().apply { setPath(path, false) }
                val seg = Path()
                pm.getSegment(0f, pm.length * p, seg, true)
                drawPath(seg, accent.copy(alpha = if (strand == 0) 1f else 0.62f), style = Stroke(minDim * 0.021f, cap = StrokeCap.Round))
            }
        }
        // 28. ORBITAL_SWIRL
        27 -> {
            val rotDeg = if (isCharging) phase * 360f else 0f
            for (i in 0 until 4) {
                val angle = i * 45f + rotDeg * (if (i % 2 == 0) 0.5f else -0.35f)
                rotate(angle, Offset(cx, cy)) {
                    val rx = minDim * 0.41f
                    val ry = minDim * 0.34f
                    val oval = Rect(cx - rx, cy - ry, cx + rx, cy + ry)
                    drawArc(
                        color = accent.copy(alpha = if (i < (p * 4f).toInt().coerceAtLeast(1)) 0.85f else 0.22f),
                        startAngle = 0f,
                        sweepAngle = 210f * p.coerceAtLeast(0.25f),
                        useCenter = false,
                        topLeft = oval.topLeft,
                        size = oval.size,
                        style = Stroke(minDim * 0.017f, cap = StrokeCap.Round),
                    )
                }
            }
        }
        // 29. OFFSET_TRIPLE_RINGS
        28 -> {
            val baseR = minDim * 0.38f
            val rotDeg = if (isCharging) phase * 360f else 0f
            for (i in 0 until 3) {
                val r = baseR - i * minDim * 0.026f
                val tl = Offset(cx - r, cy - r)
                val s = Size(r * 2f, r * 2f)
                drawArc(track.copy(alpha = 0.5f), -90f, 360f, false, tl, s, style = Stroke(minDim * 0.012f))
                drawArc(
                    accent.copy(alpha = 1f - i * 0.24f),
                    -90f + i * 28f + rotDeg * (0.2f * (i + 1)),
                    (360f * p * (1f - i * 0.1f)).coerceAtLeast(15f),
                    false,
                    tl,
                    s,
                    style = Stroke(minDim * 0.018f, cap = StrokeCap.Round),
                )
            }
        }
        // 30. ANALOG_GAUGE (classic speedometer dial with ticks and needle)
        29 -> {
            val dialCy = cy + minDim * 0.08f
            val r = minDim * 0.39f
            val tl = Offset(cx - r, dialCy - r)
            val s = Size(r * 2f, r * 2f)
            drawArc(track, 195f, 150f, false, tl, s, style = Stroke(minDim * 0.018f, cap = StrokeCap.Round))
            drawArc(accent, 195f, 150f * p, false, tl, s, style = Stroke(minDim * 0.024f, cap = StrokeCap.Round))
            val ticks = 11
            for (i in 0 until ticks) {
                val frac = i.toFloat() / (ticks - 1)
                val rad = Math.toRadians((195f + 150f * frac).toDouble())
                val inner = if (i % 2 == 0) r * 0.83f else r * 0.90f
                drawLine(
                    color = if (frac <= p) accent else track,
                    start = Offset(cx + (cos(rad) * inner).toFloat(), dialCy + (sin(rad) * inner).toFloat()),
                    end = Offset(cx + (cos(rad) * r).toFloat(), dialCy + (sin(rad) * r).toFloat()),
                    strokeWidth = minDim * (if (i % 2 == 0) 0.018f else 0.011f),
                    cap = StrokeCap.Round,
                )
            }
            val needleDeg = 195f + 150f * p
            val nRad = Math.toRadians(needleDeg.toDouble())
            val nLen = r * 0.78f
            drawLine(
                color = Color.White,
                start = Offset(cx, dialCy),
                end = Offset(cx + (cos(nRad) * nLen).toFloat(), dialCy + (sin(nRad) * nLen).toFloat()),
                strokeWidth = minDim * 0.022f,
                cap = StrokeCap.Round,
            )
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
                drawRoundRect(
                    color = if (active) accent else track,
                    topLeft = Offset(cx - barW / 2f, topY + i * (barH + gap)),
                    size = Size(barW, barH),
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
                val wobble = if (isCharging && i < activeCount) 1f + 0.08f * sin(animAngle + i * 0.7f) else 1f
                val h = (maxH * (0.22f + 0.78f * frac) * wobble).coerceAtMost(maxH)
                drawRoundRect(
                    color = if (i < activeCount) accent else track,
                    topLeft = Offset(startX + i * slot, baseY - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                )
            }
        }
        // 33. ATOM_ORBITS (3 intersecting tilted ellipses)
        32 -> {
            val rotDeg = if (isCharging) phase * 360f else 0f
            val rx = minDim * 0.42f
            val ry = minDim * 0.17f
            for (i in 0 until 3) {
                rotate(i * 60f + rotDeg * 0.25f, Offset(cx, cy)) {
                    val oval = Rect(cx - rx, cy - ry, cx + rx, cy + ry)
                    drawOval(track.copy(alpha = 0.6f), oval.topLeft, oval.size, style = Stroke(minDim * 0.015f))
                    drawArc(
                        accent,
                        startAngle = rotDeg + i * 120f,
                        sweepAngle = 220f * p.coerceAtLeast(0.25f),
                        useCenter = false,
                        topLeft = oval.topLeft,
                        size = oval.size,
                        style = Stroke(minDim * 0.022f, cap = StrokeCap.Round),
                    )
                }
            }
        }
        // 34. SPIROGRAPH_FLOWER (6 intersecting lotus ellipses)
        33 -> {
            val rotDeg = if (isCharging) phase * 360f else 0f
            val rx = minDim * 0.42f
            val ry = minDim * 0.19f
            for (i in 0 until 6) {
                rotate(i * 30f + rotDeg * 0.18f, Offset(cx, cy)) {
                    val oval = Rect(cx - rx, cy - ry, cx + rx, cy + ry)
                    val active = i < (6f * p).toInt().coerceAtLeast(1)
                    drawOval(
                        color = if (active) accent.copy(alpha = 0.75f) else track.copy(alpha = 0.5f),
                        topLeft = oval.topLeft,
                        size = oval.size,
                        style = Stroke(minDim * 0.015f),
                    )
                }
            }
        }
    }
}
