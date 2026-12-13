package com.dali951.chargeflow.ui.components.aod

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dali951.chargeflow.data.prefs.SpeedometerColor
import com.dali951.chargeflow.data.prefs.SpeedometerStyle
import com.dali951.chargeflow.ui.theme.OutfitFamily

/**
 * Unified animated renderer for all 34 unlocked Speedometer styles, shared across
 * full-screen AOD ChargingActivity, Design live phone mockup, and Design style thumbnails.
 */
@Composable
fun SpeedometerGauge(
    style: SpeedometerStyle,
    progress: Float, // 0f..1f
    primaryText: String,
    statusText: String,
    colorChoice: SpeedometerColor,
    brightness: Float,
    isCharging: Boolean,
    showBolt: Boolean = true,
    animate: Boolean = true,
    size: Dp = 240.dp,
    isThumbnail: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val loopSpec = SpeedometerLoopMath.specFor(style)
    val phase: Float = if (animate && isCharging) {
        key(loopSpec.cycleDurationMs) {
            val transition = rememberInfiniteTransition(label = "speedoPhase")
            val p by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    tween(loopSpec.cycleDurationMs, easing = LinearEasing),
                    RepeatMode.Restart,
                ),
                label = "phase",
            )
            p
        }
    } else {
        0.15f
    }

    val p = progress.coerceIn(0f, 1f)
    val accent = SpeedometerPalette.primaryColor(colorChoice, brightness, p)
    val track = SpeedometerPalette.trackColor(accent)

    val textOffsetY: Dp = when (style) {
        SpeedometerStyle.DOUBLE_DOT_ARCH -> size * 0.09f
        SpeedometerStyle.TRIPLE_WAVE -> size * 0.18f
        SpeedometerStyle.BOTTOM_ARCS_STACK -> -size * 0.06f
        SpeedometerStyle.HORIZONTAL_BAR -> -size * 0.05f
        SpeedometerStyle.LIVE_WAVEFORM -> size * 0.18f
        SpeedometerStyle.INVERTED_FUNNEL -> size * 0.24f
        SpeedometerStyle.ANALOG_GAUGE -> size * 0.25f
        SpeedometerStyle.STACKED_BARS -> size * 0.26f
        SpeedometerStyle.EQUALIZER_BARS -> size * 0.24f
        else -> 0.dp
    }
    val textOffsetX: Dp = when (style) {
        SpeedometerStyle.VERTICAL_CAPSULE -> size * 0.16f
        else -> 0.dp
    }

    val scaleRatio = (size.value / 240f).coerceIn(0.22f, 1.4f)
    val primarySp = when {
        isThumbnail -> (if (primaryText.length > 5) 9.8f else 12f).sp
        primaryText.length >= 7 -> (33f * scaleRatio).sp
        primaryText.length >= 6 -> (36f * scaleRatio).sp
        else -> (40f * scaleRatio).sp
    }
    val statusSp = if (isThumbnail) 5.2.sp else (12.5f * scaleRatio).sp
    val needsMask = SpeedometerLoopMath.needsCenterMask(style)

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val brush = SpeedometerPalette.brush(colorChoice, brightness, center)
            val linearBrush = SpeedometerPalette.linearBrush(colorChoice, brightness)
            val idx = style.ordinal
            when {
                idx <= 11 -> drawArcFamily(idx, p, phase, accent, brush, track, isCharging && animate)
                idx <= 22 -> drawShapeFamily(idx, p, phase, accent, brush, linearBrush, track, isCharging && animate)
                else -> drawArtFamily(idx, p, phase, accent, brush, track, isCharging && animate)
            }
            if (needsMask) {
                val maskRadius = this.size.minDimension * 0.34f
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to Color.Black.copy(alpha = 0.94f),
                        0.68f to Color.Black.copy(alpha = 0.86f),
                        1.0f to Color.Transparent,
                        center = center,
                        radius = maskRadius,
                    ),
                    radius = maskRadius,
                    center = center,
                )
            }
        }

        Column(
            modifier = Modifier.offset(x = textOffsetX, y = textOffsetY),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (showBolt && !isThumbnail && isCharging) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size((22f * scaleRatio).dp),
                )
                Spacer(Modifier.height((4f * scaleRatio).dp))
            }
            Text(
                text = primaryText,
                fontFamily = OutfitFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = primarySp,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
            )
            Text(
                text = statusText,
                fontFamily = OutfitFamily,
                fontWeight = FontWeight.Normal,
                fontSize = statusSp,
                letterSpacing = if (isThumbnail) 0.3.sp else (1.4f * scaleRatio).sp,
                color = Color(0xFFA0A0A0),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
