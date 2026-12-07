package com.dali951.chargeflow.ui.widgets

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dali951.chargeflow.R
import com.dali951.chargeflow.data.battery.BatteryFormatters
import com.dali951.chargeflow.data.battery.BatterySnapshot
import com.dali951.chargeflow.data.db.BatterySampleEntity
import com.dali951.chargeflow.ui.components.CfCard
import com.dali951.chargeflow.ui.components.CfSubTopBar
import com.dali951.chargeflow.ui.theme.cfColors
import com.dali951.chargeflow.widget.WidgetBitmapRenderer
import com.dali951.chargeflow.widget.WidgetKind
import com.dali951.chargeflow.widget.WidgetUpdater

@Composable
fun WidgetsGalleryScreen(
    snapshot: BatterySnapshot,
    samples: List<BatterySampleEntity>,
    useFahrenheit: Boolean,
    isDualCell: Boolean,
    healthPercent: Int?,
    effectiveCapacityMah: Int?,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val context = LocalContext.current
    val etaMs = remember(snapshot, effectiveCapacityMah) {
        BatteryFormatters.estimateRemainingMs(snapshot, effectiveCapacityMah)
    }

    val summaryWidgets = listOf(WidgetKind.BATTERY_QUICK, WidgetKind.BATTERY_STATS, WidgetKind.BATTERY_FULL)
    val singleStatWidgets = listOf(WidgetKind.TEMPERATURE, WidgetKind.VOLTAGE, WidgetKind.CURRENT, WidgetKind.POWER, WidgetKind.HEALTH)
    val graphWidgets = listOf(
        WidgetKind.CURRENT_GRAPH,
        WidgetKind.POWER_GRAPH,
        WidgetKind.TEMP_GRAPH,
        WidgetKind.CURRENT_VOLTAGE,
        WidgetKind.WATTAGE_VOLTAGE,
    )

    fun pin(kind: WidgetKind) {
        val ok = WidgetUpdater.requestPin(context, kind)
        if (!ok) {
            Toast.makeText(
                context,
                "Long-press your home screen → Widgets → ChargeFlow to add this widget.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        CfSubTopBar(title = stringResource(R.string.widgets_title), onBack = onBack)

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                WidgetGroupHeader(
                    title = stringResource(R.string.home_screen_widgets),
                    subtitle = stringResource(R.string.home_screen_widgets_sub),
                )
            }
            items(summaryWidgets) { kind ->
                WidgetPreviewCard(kind, snapshot, samples, useFahrenheit, isDualCell, healthPercent, etaMs) { pin(kind) }
            }

            item {
                Spacer(Modifier.height(8.dp))
                WidgetGroupHeader(
                    title = stringResource(R.string.single_stat_widgets),
                    subtitle = stringResource(R.string.single_stat_widgets_sub),
                )
            }
            items(singleStatWidgets) { kind ->
                WidgetPreviewCard(kind, snapshot, samples, useFahrenheit, isDualCell, healthPercent, etaMs) { pin(kind) }
            }

            item {
                Spacer(Modifier.height(8.dp))
                WidgetGroupHeader(
                    title = stringResource(R.string.graph_widgets),
                    subtitle = stringResource(R.string.graph_widgets_sub),
                )
            }
            items(graphWidgets) { kind ->
                WidgetPreviewCard(kind, snapshot, samples, useFahrenheit, isDualCell, healthPercent, etaMs) { pin(kind) }
            }

            item {
                Text(
                    text = stringResource(R.string.widget_footer_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceMuted,
                    modifier = Modifier.padding(vertical = 14.dp, horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun WidgetGroupHeader(title: String, subtitle: String) {
    val colors = MaterialTheme.cfColors
    Column(modifier = Modifier.padding(bottom = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp), color = colors.onSurface)
        Spacer(Modifier.height(2.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun WidgetPreviewCard(
    kind: WidgetKind,
    snapshot: BatterySnapshot,
    samples: List<BatterySampleEntity>,
    useFahrenheit: Boolean,
    isDualCell: Boolean,
    healthPercent: Int?,
    etaMs: Long?,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val context = LocalContext.current
    val bmp = remember(kind, snapshot.level, snapshot.displayVoltageMv, snapshot.currentMa.toInt(), snapshot.tempC, samples.size, useFahrenheit, isDualCell, healthPercent) {
        WidgetBitmapRenderer.render(context, kind, snapshot, samples, useFahrenheit, isDualCell, healthPercent, etaMs).asImageBitmap()
    }
    val aspect = kind.bmpWidth.toFloat() / kind.bmpHeight.toFloat()
    val maxWidthDp = when (kind.sizeLabel) {
        "2x1" -> 220.dp
        "2x2" -> 210.dp
        else -> 340.dp
    }

    CfCard(containerColor = colors.sheet, onClick = onClick) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(kind.titleRes),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = kind.sizeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceMuted,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(kind.description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Image(
                        bitmap = bmp,
                        contentDescription = stringResource(kind.titleRes),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .widthIn(max = maxWidthDp)
                            .fillMaxWidth()
                            .aspectRatio(aspect)
                            .clip(RoundedCornerShape(20.dp)),
                    )
                }
            }
        }
    }
}
