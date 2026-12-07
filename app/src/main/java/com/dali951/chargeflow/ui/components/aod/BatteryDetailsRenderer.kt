package com.dali951.chargeflow.ui.components.aod

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dali951.chargeflow.data.prefs.AodMetric
import com.dali951.chargeflow.data.prefs.BatteryDetailsStyle
import com.dali951.chargeflow.ui.theme.OutfitFamily

data class AodMetricDisplay(
    val metric: AodMetric,
    val label: String,
    val value: String,
    val rawValue: String,
    val unit: String,
    val icon: ImageVector,
)

fun metricIcon(metric: AodMetric): ImageVector = when (metric) {
    AodMetric.TEMP -> Icons.Rounded.DeviceThermostat
    AodMetric.VOLTAGE -> Icons.Rounded.Bolt
    AodMetric.WATTAGE -> Icons.Rounded.BatteryChargingFull
    AodMetric.CURRENT -> Icons.Rounded.Waves
    AodMetric.ESTIMATE -> Icons.Rounded.Schedule
    AodMetric.CHARGING_TIME -> Icons.Rounded.Timer
}

/**
 * Renders all 11 unlocked Battery Details styles for 0..6 chosen metrics (chunked into clean rows of up to 3).
 */
@Composable
fun BatteryDetailsBlock(
    style: BatteryDetailsStyle,
    items: List<AodMetricDisplay>,
    accentColor: Color,
    scale: Float = 1f,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val rows = items.chunked(3)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy((10f * scale).dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        rows.forEach { rowItems ->
            BatteryDetailsRow(style, rowItems, accentColor, scale)
        }
    }
}

@Composable
private fun BatteryDetailsRow(
    style: BatteryDetailsStyle,
    items: List<AodMetricDisplay>,
    accent: Color,
    scale: Float,
) {
    val valSp = (16.5f * scale).coerceAtLeast(6.5f).sp
    val lblSp = (11f * scale).coerceAtLeast(4.8f).sp
    val corner = (14f * scale).dp
    val cardH = (86f * scale).coerceAtLeast(28f).dp
    val borderTint = accent.copy(alpha = 0.36f)
    val dimText = Color(0xFF9E9E9E)
    val gap = (10f * scale).coerceAtLeast(3f).dp

    when (style) {
        // 1. SUBTLE_CARDS
        BatteryDetailsStyle.SUBTLE_CARDS -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                items.forEach { it ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(cardH)
                            .clip(RoundedCornerShape(corner))
                            .background(Color(0xFF0A0A0A))
                            .border(0.75.dp, Color(0xFF222222), RoundedCornerShape(corner))
                            .padding((6f * scale).dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(it.value, fontFamily = OutfitFamily, fontWeight = FontWeight.SemiBold, fontSize = valSp, color = Color.White, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
                        Spacer(Modifier.height((3f * scale).dp))
                        Text(it.label, fontFamily = OutfitFamily, fontSize = lblSp, color = dimText, maxLines = 1)
                    }
                }
            }
        }
        // 2. OUTLINED_CARDS (default)
        BatteryDetailsStyle.OUTLINED_CARDS -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                items.forEach { it ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(cardH)
                            .clip(RoundedCornerShape(corner))
                            .background(Color.Black)
                            .border((1.2f * scale).coerceAtLeast(0.7f).dp, borderTint, RoundedCornerShape(corner))
                            .padding((6f * scale).dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(it.value, fontFamily = OutfitFamily, fontWeight = FontWeight.SemiBold, fontSize = valSp, color = Color.White, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
                        Spacer(Modifier.height((4f * scale).dp))
                        Text(it.label, fontFamily = OutfitFamily, fontSize = lblSp, color = dimText, maxLines = 1)
                    }
                }
            }
        }
        // 3. TOP_LABEL_CARDS
        BatteryDetailsStyle.TOP_LABEL_CARDS -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                items.forEach { it ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(cardH)
                            .clip(RoundedCornerShape(corner))
                            .background(Color(0xFF101010))
                            .padding(horizontal = (10f * scale).dp, vertical = (9f * scale).dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(it.label, fontFamily = OutfitFamily, fontSize = lblSp, color = dimText, maxLines = 1)
                        Text(it.value, fontFamily = OutfitFamily, fontWeight = FontWeight.Bold, fontSize = valSp, color = Color.White, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
                    }
                }
            }
        }
        // 4. ICON_OUTLINED_CARDS
        BatteryDetailsStyle.ICON_OUTLINED_CARDS -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                items.forEach { it ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(cardH)
                            .clip(RoundedCornerShape(corner))
                            .background(Color.Black)
                            .border(1.dp, Color(0xFF454545), RoundedCornerShape(corner))
                            .padding((5f * scale).dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(it.icon, null, tint = Color.White, modifier = Modifier.size((15f * scale).coerceAtLeast(7f).dp))
                        Spacer(Modifier.height((4f * scale).dp))
                        Text(it.value, fontFamily = OutfitFamily, fontWeight = FontWeight.SemiBold, fontSize = valSp * 0.92f, color = Color.White, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
                        Text(it.label, fontFamily = OutfitFamily, fontSize = lblSp * 0.92f, color = dimText, maxLines = 1)
                    }
                }
            }
        }
        // 5. CORNER_BRACKET_CARDS
        BatteryDetailsStyle.CORNER_BRACKET_CARDS -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                items.forEach { it ->
                    Box(
                        modifier = Modifier.weight(1f).height(cardH),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val arm = (size.minDimension * 0.24f)
                            val sw = (1.6f * scale).coerceAtLeast(0.9f).dp.toPx()
                            // Top-left L
                            drawLine(Color.White, Offset(0f, 0f), Offset(arm, 0f), sw, StrokeCap.Square)
                            drawLine(Color.White, Offset(0f, 0f), Offset(0f, arm), sw, StrokeCap.Square)
                            // Bottom-right L
                            drawLine(Color.White, Offset(size.width, size.height), Offset(size.width - arm, size.height), sw, StrokeCap.Square)
                            drawLine(Color.White, Offset(size.width, size.height), Offset(size.width, size.height - arm), sw, StrokeCap.Square)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(it.value, fontFamily = OutfitFamily, fontWeight = FontWeight.SemiBold, fontSize = valSp * 0.95f, color = Color.White, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
                            Spacer(Modifier.height((3f * scale).dp))
                            Text(it.label, fontFamily = OutfitFamily, fontSize = lblSp, color = dimText, maxLines = 1)
                        }
                    }
                }
            }
        }
        // 6. ICON_FILLED_CARDS
        BatteryDetailsStyle.ICON_FILLED_CARDS -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                items.forEach { it ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(cardH)
                            .clip(RoundedCornerShape(corner))
                            .background(Color(0xFF151515))
                            .border(0.8.dp, Color(0xFF333333), RoundedCornerShape(corner))
                            .padding((5f * scale).dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(it.icon, null, tint = accent, modifier = Modifier.size((15f * scale).coerceAtLeast(7f).dp))
                        Spacer(Modifier.height((4f * scale).dp))
                        Text(it.value, fontFamily = OutfitFamily, fontWeight = FontWeight.SemiBold, fontSize = valSp * 0.92f, color = Color.White, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
                        Text(it.label, fontFamily = OutfitFamily, fontSize = lblSp * 0.92f, color = dimText, maxLines = 1)
                    }
                }
            }
        }
        // 7. SINGLE_PILL
        BatteryDetailsStyle.SINGLE_PILL -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height((cardH * 0.78f).coerceAtLeast(24.dp))
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black)
                    .border(1.dp, borderTint.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .padding(horizontal = (6f * scale).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { idx, it ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(it.value, fontFamily = OutfitFamily, fontWeight = FontWeight.SemiBold, fontSize = valSp * 0.88f, color = Color.White, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
                        Text(it.label, fontFamily = OutfitFamily, fontSize = lblSp * 0.88f, color = dimText, maxLines = 1)
                    }
                    if (idx < items.lastIndex) {
                        Box(modifier = Modifier.width(1.dp).height(cardH * 0.42f).background(Color(0xFF3A3A3A)))
                    }
                }
            }
        }
        // 8. CIRCULAR_BADGES
        BatteryDetailsStyle.CIRCULAR_BADGES -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
            ) {
                items.forEach { it ->
                    Box(
                        modifier = Modifier
                            .size((86f * scale).coerceAtLeast(28f).dp)
                            .clip(CircleShape)
                            .background(Color.Black)
                            .border(1.dp, Color(0xFF555555), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(it.value, fontFamily = OutfitFamily, fontWeight = FontWeight.SemiBold, fontSize = valSp * 0.82f, color = Color.White, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
                            Text(it.label, fontFamily = OutfitFamily, fontSize = lblSp * 0.82f, color = dimText, maxLines = 1)
                        }
                    }
                }
            }
        }
        // 9. MINIMAL_TOP_RULE
        BatteryDetailsStyle.MINIMAL_TOP_RULE -> {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(borderTint.copy(alpha = 0.6f)))
                Spacer(Modifier.height((10f * scale).dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    items.forEach { it ->
                        Column(horizontalAlignment = Alignment.Start) {
                            Text(it.value, fontFamily = OutfitFamily, fontWeight = FontWeight.SemiBold, fontSize = valSp, color = Color.White, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
                            Spacer(Modifier.height((2f * scale).dp))
                            Text(it.label, fontFamily = OutfitFamily, fontSize = lblSp, color = dimText, maxLines = 1)
                        }
                    }
                }
            }
        }
        // 10. MONO_LABELED_CARDS
        BatteryDetailsStyle.MONO_LABELED_CARDS -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                items.forEach { it ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(cardH)
                            .clip(RoundedCornerShape((8f * scale).dp))
                            .background(Color.Black)
                            .border(1.dp, Color(0xFF555555), RoundedCornerShape((8f * scale).dp))
                            .padding((5f * scale).dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(it.rawValue, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = valSp * 0.90f, color = Color.White, maxLines = 1)
                        Spacer(Modifier.height((4f * scale).dp))
                        val combined = if (it.unit.isNotBlank()) "${it.unit} · ${it.label}" else it.label
                        Text(combined, fontFamily = OutfitFamily, fontSize = lblSp * 0.82f, color = dimText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        // 11. INLINE_ROW (fixed crisp spacing with zero text overlap!)
        BatteryDetailsStyle.INLINE_ROW -> {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = (8f * scale).dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEach { it ->
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy((3f * scale).coerceAtLeast(1.5f).dp),
                    ) {
                        Text(it.label, fontFamily = OutfitFamily, fontSize = lblSp * 0.82f, color = dimText, maxLines = 1)
                        Text(it.value, fontFamily = OutfitFamily, fontWeight = FontWeight.SemiBold, fontSize = valSp * 0.78f, color = Color.White, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
                    }
                }
            }
        }
    }
}
