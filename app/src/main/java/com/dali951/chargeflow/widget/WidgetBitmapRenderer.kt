package com.dali951.chargeflow.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.dali951.chargeflow.R
import com.dali951.chargeflow.data.battery.BatteryFormatters
import com.dali951.chargeflow.data.battery.BatterySnapshot
import com.dali951.chargeflow.data.battery.ChargeStatus
import com.dali951.chargeflow.data.battery.PluggedType
import com.dali951.chargeflow.data.db.BatterySampleEntity
import com.dali951.chargeflow.ui.components.PermissionHelpers
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class WidgetKind(
    val titleRes: Int,
    val description: String,
    val sizeLabel: String,
    val bmpWidth: Int,
    val bmpHeight: Int,
) {
    BATTERY_QUICK(R.string.widget_battery_quick, "Quick battery status with percentage and charging info", "2x1", 520, 210),
    BATTERY_STATS(R.string.widget_battery_stats, "Battery status with temperature and voltage", "2x2", 480, 440),
    BATTERY_FULL(R.string.widget_battery_full, "Complete battery information with all stats", "4x2", 780, 360),
    TEMPERATURE(R.string.widget_temperature, "Battery temperature widget", "2x1", 480, 190),
    VOLTAGE(R.string.widget_voltage, "Battery voltage widget", "2x1", 480, 190),
    CURRENT(R.string.widget_current, "Charging/discharging current widget", "2x1", 480, 190),
    POWER(R.string.widget_power, "Charging power (Watts) widget", "2x1", 480, 190),
    HEALTH(R.string.widget_health, "Battery health status widget", "2x1", 480, 190),
    CURRENT_GRAPH(R.string.widget_current_graph, "Live current with a recent-history graph", "4x2", 780, 310),
    POWER_GRAPH(R.string.widget_power_graph, "Live wattage with a recent-history graph", "4x2", 780, 310),
    TEMP_GRAPH(R.string.widget_temp_graph, "Battery temperature with a recent-history graph", "4x2", 780, 310),
    CURRENT_VOLTAGE(R.string.widget_current_voltage, "Live current and voltage on one chart", "4x3", 780, 420),
    WATTAGE_VOLTAGE(R.string.widget_wattage_voltage, "Live wattage and voltage on one chart", "4x3", 780, 420),
}

object WidgetBitmapRenderer {

    private const val BG_COLOR = 0xFF2E3038.toInt()
    private const val SUB_BG = 0xFF3A3D47.toInt()
    private const val TEXT_PRIMARY = 0xFFE8EAF0.toInt()
    private const val TEXT_MUTED = 0xFFAEB4C4.toInt()
    private const val RING_TRACK = 0xFF474A57.toInt()
    private const val RING_CHARGING = 0xFF9DD49E.toInt()
    private const val RING_DISCHARGING = 0xFFD0D4E0.toInt()
    private const val LINE_GREEN = 0xFF34D399.toInt()
    private const val LINE_BLUE = 0xFF3B82F6.toInt()
    private const val LINE_AMBER = 0xFFF59E0B.toInt()

    fun render(
        context: Context,
        kind: WidgetKind,
        snapshot: BatterySnapshot,
        samples: List<BatterySampleEntity>,
        useFahrenheit: Boolean,
        isDualCell: Boolean,
        healthPercent: Int?,
        etaMs: Long?,
        forRemoteViews: Boolean = false,
    ): Bitmap {
        val w = kind.bmpWidth
        val h = kind.bmpHeight
        // Keep RemoteViews bitmaps safely below Android's 1 MB Binder transaction limit (~620 KB max)
        val rawBytes = w * h * 4
        val scale = if (forRemoteViews && rawBytes > 640_000) {
            kotlin.math.sqrt(640_000.0 / rawBytes.toDouble()).toFloat()
        } else 1f
        val outW = (w * scale).roundToInt().coerceAtLeast(1)
        val outH = (h * scale).roundToInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (scale != 1f) c.scale(scale, scale)
        val (tfBold, tfMed) = loadOutfitTypefaces(context)

        // Rounded card background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BG_COLOR }
        c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 42f, 42f, bgPaint)

        val ringColor = if (snapshot.isCharging || snapshot.isFull) RING_CHARGING else RING_DISCHARGING
        val statusUpper = when (snapshot.status) {
            ChargeStatus.CHARGING -> "CHARGING"
            ChargeStatus.FULL -> "CHARGED"
            ChargeStatus.DISCHARGING -> "DISCHARGING"
            else -> "READY"
        }
        val subtitle = when {
            snapshot.isFull -> "Fully charged"
            etaMs != null && snapshot.isCharging -> "${BatteryFormatters.formatDurationShort(etaMs)} to full"
            etaMs != null -> "${BatteryFormatters.formatDurationShort(etaMs)} left"
            else -> "Ready to use"
        }
        val ordered = samples.sortedBy { it.timestampMs }.takeLast(36)

        when (kind) {
            WidgetKind.BATTERY_QUICK -> {
                drawRing(c, 128f, h / 2f, 60f, 11f, snapshot.level, ringColor, tfBold, 34f)
                val pTitle = textPaint(tfBold, 28f, TEXT_PRIMARY)
                val pSub = textPaint(tfMed, 22f, TEXT_MUTED)
                c.drawText(statusUpper, 224f, h / 2f - 6f, pTitle)
                c.drawText(subtitle, 224f, h / 2f + 30f, pSub)
            }
            WidgetKind.BATTERY_STATS -> {
                drawRing(c, w / 2f, 138f, 76f, 13f, snapshot.level, ringColor, tfBold, 42f)
                val pTitle = textPaint(tfBold, 26f, TEXT_PRIMARY, Paint.Align.CENTER)
                val pSub = textPaint(tfMed, 20f, TEXT_MUTED, Paint.Align.CENTER)
                val pTiny = textPaint(tfMed, 18f, TEXT_MUTED, Paint.Align.CENTER)
                c.drawText(statusUpper, w / 2f, 266f, pTitle)
                c.drawText(subtitle, w / 2f, 298f, pSub)
                val curStr = "${abs(snapshot.currentMa).roundToInt()} mA  |  ${BatteryFormatters.formatWattageCompact(snapshot.wattageW)}"
                c.drawText(curStr, w / 2f, 326f, pTiny)
                val pStat = textPaint(tfBold, 23f, TEXT_PRIMARY, Paint.Align.CENTER)
                c.drawText(BatteryFormatters.formatTemp(snapshot.tempC, useFahrenheit), w * 0.30f, 392f, pStat)
                c.drawText(BatteryFormatters.formatVoltageVCompact(snapshot.displayVoltageMv), w * 0.70f, 392f, pStat)
            }
            WidgetKind.BATTERY_FULL -> {
                drawRing(c, 118f, 108f, 64f, 11f, snapshot.level, ringColor, tfBold, 34f)
                c.drawText(statusUpper, 212f, 102f, textPaint(tfBold, 30f, TEXT_PRIMARY))
                c.drawText(subtitle, 212f, 138f, textPaint(tfMed, 22f, TEXT_MUTED))
                c.drawText(
                    BatteryFormatters.formatWattageCompact(snapshot.wattageW),
                    w - 42f,
                    102f,
                    textPaint(tfBold, 34f, TEXT_PRIMARY, Paint.Align.RIGHT),
                )
                c.drawText(
                    "${abs(snapshot.currentMa).roundToInt()} mA",
                    w - 42f,
                    136f,
                    textPaint(tfMed, 21f, TEXT_MUTED, Paint.Align.RIGHT),
                )
                val healthStr = healthPercent?.let { "$it%" } ?: PermissionHelpers.systemHealthLabel(snapshot.systemHealthCode)
                val srcStr = when (snapshot.plugged) {
                    PluggedType.AC -> "AC"
                    PluggedType.USB -> "USB"
                    PluggedType.WIRELESS -> "Wireless"
                    PluggedType.DOCK -> "Dock"
                    PluggedType.NONE -> "Battery"
                }
                val tiles = listOf(
                    "Temp" to BatteryFormatters.formatTemp(snapshot.tempC, useFahrenheit),
                    "Voltage" to BatteryFormatters.formatVoltageVCompact(snapshot.displayVoltageMv),
                    "Health" to healthStr,
                    "Source" to srcStr,
                )
                val padX = 36f
                val gap = 18f
                val tileW = (w - padX * 2f - gap * 3f) / 4f
                val topY = 204f
                val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUB_BG }
                tiles.forEachIndexed { idx, (lbl, value) ->
                    val left = padX + idx * (tileW + gap)
                    c.drawRoundRect(RectF(left, topY, left + tileW, h - 32f), 26f, 26f, subPaint)
                    c.drawText(value, left + tileW / 2f, topY + 62f, textPaint(tfBold, 24f, TEXT_PRIMARY, Paint.Align.CENTER))
                    c.drawText(lbl, left + tileW / 2f, topY + 96f, textPaint(tfMed, 19f, TEXT_MUTED, Paint.Align.CENTER))
                }
            }
            WidgetKind.TEMPERATURE -> drawSingleStat(c, w, h, "TEMP", BatteryFormatters.formatTemp(snapshot.tempC, useFahrenheit), "Temperature", tfBold, tfMed)
            WidgetKind.VOLTAGE -> drawSingleStat(c, w, h, "VOLT", BatteryFormatters.formatVoltageVCompact(snapshot.displayVoltageMv), "Voltage", tfBold, tfMed)
            WidgetKind.CURRENT -> drawSingleStat(c, w, h, "AMP", "${abs(snapshot.currentMa).roundToInt()} mA", "Current", tfBold, tfMed)
            WidgetKind.POWER -> drawSingleStat(c, w, h, "WATT", BatteryFormatters.formatWattageCompact(snapshot.wattageW), "Wattage", tfBold, tfMed)
            WidgetKind.HEALTH -> {
                val hv = healthPercent?.let { "$it%" } ?: PermissionHelpers.systemHealthLabel(snapshot.systemHealthCode)
                drawSingleStat(c, w, h, "HLTH", hv, "Health", tfBold, tfMed)
            }
            WidgetKind.CURRENT_GRAPH -> {
                val vals = ordered.map { abs(it.currentMa).toFloat() }
                drawSingleLineGraph(
                    c, w, h,
                    header = "CURRENT",
                    liveText = "${abs(snapshot.currentMa).roundToInt()} mA",
                    values = vals,
                    timestamps = ordered.map { it.timestampMs },
                    lineColor = 0xFFD6DAE6.toInt(),
                    unitSuffix = "mA",
                    decimals = 0,
                    tfBold = tfBold,
                    tfMed = tfMed,
                )
            }
            WidgetKind.POWER_GRAPH -> {
                val vals = ordered.map { abs(it.displayWattageW(isDualCell)).toFloat() }
                drawSingleLineGraph(
                    c, w, h,
                    header = "WATTAGE",
                    liveText = BatteryFormatters.formatWattageCompact(snapshot.wattageW),
                    values = vals,
                    timestamps = ordered.map { it.timestampMs },
                    lineColor = 0xFFD6DAE6.toInt(),
                    unitSuffix = "W",
                    decimals = 0,
                    tfBold = tfBold,
                    tfMed = tfMed,
                )
            }
            WidgetKind.TEMP_GRAPH -> {
                val vals = ordered.map {
                    if (useFahrenheit) (it.tempC * 9.0 / 5.0 + 32.0).toFloat() else it.tempC.toFloat()
                }
                drawSingleLineGraph(
                    c, w, h,
                    header = "TEMPERATURE",
                    liveText = BatteryFormatters.formatTemp(snapshot.tempC, useFahrenheit),
                    values = vals,
                    timestamps = ordered.map { it.timestampMs },
                    lineColor = 0xFFD6DAE6.toInt(),
                    unitSuffix = BatteryFormatters.tempUnitSymbol(useFahrenheit),
                    decimals = 0,
                    tfBold = tfBold,
                    tfMed = tfMed,
                )
            }
            WidgetKind.CURRENT_VOLTAGE -> {
                val cVals = ordered.map { abs(it.currentMa).toFloat() }
                val vVals = ordered.map { it.displayVoltageMv(isDualCell) / 1000f }
                drawDualAxisGraph(
                    c, w, h,
                    header = "CURRENT",
                    liveText = "${abs(snapshot.currentMa).roundToInt()} mA",
                    leftValues = cVals,
                    rightValues = vVals,
                    leftLabel = "Current",
                    rightLabel = "Voltage",
                    leftUnit = "mA",
                    leftColor = LINE_GREEN,
                    rightColor = LINE_AMBER,
                    leftDecimals = 0,
                    tfBold = tfBold,
                    tfMed = tfMed,
                )
            }
            WidgetKind.WATTAGE_VOLTAGE -> {
                val wVals = ordered.map { abs(it.displayWattageW(isDualCell)).toFloat() }
                val vVals = ordered.map { it.displayVoltageMv(isDualCell) / 1000f }
                drawDualAxisGraph(
                    c, w, h,
                    header = "WATTAGE",
                    liveText = BatteryFormatters.formatWattageCompact(snapshot.wattageW),
                    leftValues = wVals,
                    rightValues = vVals,
                    leftLabel = "Wattage",
                    rightLabel = "Voltage",
                    leftUnit = "W",
                    leftColor = LINE_BLUE,
                    rightColor = LINE_AMBER,
                    leftDecimals = 1,
                    tfBold = tfBold,
                    tfMed = tfMed,
                )
            }
        }
        return bmp
    }

    private fun drawRing(
        c: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        stroke: Float,
        level: Int,
        color: Int,
        tfBold: Typeface,
        textSize: Float,
    ) {
        val rect = RectF(cx - r, cy - r, cx + r, cy + r)
        val pTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            this.color = RING_TRACK
        }
        val pFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            this.color = color
        }
        c.drawArc(rect, 0f, 360f, false, pTrack)
        c.drawArc(rect, -90f, (360f * level.coerceIn(0, 100) / 100f).coerceAtLeast(3f), false, pFill)

        val pTxt = textPaint(tfBold, textSize, TEXT_PRIMARY, Paint.Align.CENTER)
        val yOffset = (pTxt.descent() + pTxt.ascent()) / 2f
        c.drawText("$level%", cx, cy - yOffset, pTxt)
    }

    private fun drawSingleStat(
        c: Canvas,
        w: Int,
        h: Int,
        badge: String,
        value: String,
        label: String,
        tfBold: Typeface,
        tfMed: Typeface,
    ) {
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUB_BG }
        val r = 34f
        val bx = 112f
        c.drawCircle(bx, h / 2f, r, badgePaint)
        val pBadge = textPaint(tfBold, 17f, RING_CHARGING, Paint.Align.CENTER)
        val by = h / 2f - (pBadge.descent() + pBadge.ascent()) / 2f
        c.drawText(badge, bx, by, pBadge)

        c.drawText(value, 174f, h / 2f - 2f, textPaint(tfBold, 38f, TEXT_PRIMARY))
        c.drawText(label, 174f, h / 2f + 32f, textPaint(tfMed, 21f, TEXT_MUTED))
    }

    private fun drawSingleLineGraph(
        c: Canvas,
        w: Int,
        h: Int,
        header: String,
        liveText: String,
        values: List<Float>,
        timestamps: List<Long>,
        lineColor: Int,
        unitSuffix: String,
        decimals: Int,
        tfBold: Typeface,
        tfMed: Typeface,
    ) {
        c.drawText(header, 42f, 68f, textPaint(tfMed, 22f, TEXT_MUTED))
        c.drawText(liveText, w - 42f, 74f, textPaint(tfBold, 42f, TEXT_PRIMARY, Paint.Align.RIGHT))

        val left = 126f
        val right = w - 40f
        val top = 122f
        val bottom = h - 54f
        val gw = (right - left).coerceAtLeast(10f)
        val gh = (bottom - top).coerceAtLeast(10f)

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33AEB4C4; strokeWidth = 1.5f }
        val pAxis = textPaint(tfMed, 18f, TEXT_MUTED, Paint.Align.RIGHT)

        if (values.size < 2) {
            c.drawLine(left, bottom, right, bottom, gridPaint)
            c.drawText("Collecting live samples…", (left + right) / 2f, (top + bottom) / 2f, textPaint(tfMed, 21f, TEXT_MUTED, Paint.Align.CENTER))
            return
        }

        val minV = (values.min() * 0.9f).coerceAtLeast(0f)
        val maxV = (values.max() * 1.12f).coerceAtLeast(minV + 1f)
        val midV = (minV + maxV) / 2f

        listOf(0f to maxV, 0.5f to midV, 1f to minV).forEach { (frac, v) ->
            val y = top + frac * gh
            c.drawLine(left, y, right, y, gridPaint)
            val txt = String.format(Locale.US, "%.${decimals}f%s", v, unitSuffix)
            c.drawText(txt, left - 12f, y + 6f, pAxis)
        }

        val path = Path()
        val fill = Path()
        val step = gw / (values.size - 1)
        values.forEachIndexed { idx, v ->
            val x = left + idx * step
            val y = top + gh * (1f - ((v - minV) / (maxV - minV)).coerceIn(0f, 1f))
            if (idx == 0) {
                path.moveTo(x, y)
                fill.moveTo(x, bottom)
                fill.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fill.lineTo(x, y)
            }
            if (idx == values.lastIndex) {
                fill.lineTo(x, bottom)
                fill.close()
            }
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, top, 0f, bottom, (lineColor and 0x00FFFFFF) or 0x33000000, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = lineColor
        }
        c.drawPath(fill, fillPaint)
        c.drawPath(path, strokePaint)

        // Time tick labels
        val tfmt = SimpleDateFormat("H:mm", Locale.US)
        val pTime = textPaint(tfMed, 17f, TEXT_MUTED, Paint.Align.CENTER)
        val firstTs = timestamps.firstOrNull() ?: System.currentTimeMillis()
        val lastTs = timestamps.lastOrNull() ?: firstTs
        val midTs = (firstTs + lastTs) / 2L
        c.drawText(tfmt.format(Date(firstTs)), left + 20f, h - 18f, pTime)
        c.drawText(tfmt.format(Date(midTs)), (left + right) / 2f, h - 18f, pTime)
        c.drawText("Now", right - 20f, h - 18f, pTime)
    }

    private fun drawDualAxisGraph(
        c: Canvas,
        w: Int,
        h: Int,
        header: String,
        liveText: String,
        leftValues: List<Float>,
        rightValues: List<Float>,
        leftLabel: String,
        rightLabel: String,
        leftUnit: String,
        leftColor: Int,
        rightColor: Int,
        leftDecimals: Int,
        tfBold: Typeface,
        tfMed: Typeface,
    ) {
        c.drawText(header, 42f, 68f, textPaint(tfMed, 22f, TEXT_MUTED))
        c.drawText(liveText, w - 42f, 74f, textPaint(tfBold, 42f, TEXT_PRIMARY, Paint.Align.RIGHT))

        val left = 118f
        val right = w - 104f
        val top = 122f
        val bottom = h - 78f
        val gw = (right - left).coerceAtLeast(10f)
        val gh = (bottom - top).coerceAtLeast(10f)
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33AEB4C4; strokeWidth = 1.5f }

        if (leftValues.size < 2 || rightValues.size < 2) {
            c.drawLine(left, bottom, right, bottom, gridPaint)
            c.drawText("Collecting live samples…", (left + right) / 2f, (top + bottom) / 2f, textPaint(tfMed, 21f, TEXT_MUTED, Paint.Align.CENTER))
            return
        }

        val lMin = 0f
        val lMax = (leftValues.max() * 1.15f).coerceAtLeast(1f)
        val rMin = (rightValues.min() - 0.1f).coerceAtLeast(0f)
        val rMax = (rightValues.max() + 0.1f).coerceAtLeast(rMin + 0.2f)

        val pLeft = textPaint(tfMed, 17f, TEXT_MUTED, Paint.Align.RIGHT)
        val pRight = textPaint(tfMed, 17f, TEXT_MUTED, Paint.Align.LEFT)
        listOf(0f, 0.33f, 0.66f, 1f).forEach { frac ->
            val y = top + frac * gh
            c.drawLine(left, y, right, y, gridPaint)
            val lv = lMax - frac * (lMax - lMin)
            val rv = rMax - frac * (rMax - rMin)
            c.drawText(String.format(Locale.US, "%.${leftDecimals}f%s", lv, leftUnit), left - 10f, y + 6f, pLeft)
            c.drawText(String.format(Locale.US, "%.1fV", rv), right + 10f, y + 6f, pRight)
        }

        fun trace(vals: List<Float>, mn: Float, mx: Float, col: Int, width: Float) {
            val path = Path()
            val step = gw / (vals.size - 1)
            vals.forEachIndexed { idx, v ->
                val x = left + idx * step
                val y = top + gh * (1f - ((v - mn) / (mx - mn)).coerceIn(0f, 1f))
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            c.drawPath(
                path,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = width
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    color = col
                },
            )
        }
        trace(leftValues, lMin, lMax, leftColor, 4.2f)
        trace(rightValues, rMin, rMax, rightColor, 3.6f)

        // Centered legend
        val ly = h - 26f
        val dotP = Paint(Paint.ANTI_ALIAS_FLAG)
        dotP.color = leftColor
        c.drawCircle(w / 2f - 105f, ly - 6f, 7f, dotP)
        c.drawText(leftLabel, w / 2f - 90f, ly, textPaint(tfMed, 19f, TEXT_MUTED))
        dotP.color = rightColor
        c.drawCircle(w / 2f + 22f, ly - 6f, 7f, dotP)
        c.drawText(rightLabel, w / 2f + 37f, ly, textPaint(tfMed, 19f, TEXT_MUTED))
    }

    @Volatile
    private var cachedBold: Typeface? = null
    @Volatile
    private var cachedMed: Typeface? = null

    private fun loadOutfitTypefaces(context: Context): Pair<Typeface, Typeface> {
        val b = cachedBold
        val m = cachedMed
        if (b != null && m != null) return b to m
        val pair = if (android.os.Build.VERSION.SDK_INT >= 28) {
            val base = runCatching { ResourcesCompat.getFont(context, R.font.outfit_regular) }.getOrNull()
            if (base != null) {
                Typeface.create(base, 700, false) to Typeface.create(base, 450, false)
            } else {
                Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) to Typeface.SANS_SERIF
            }
        } else {
            Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) to Typeface.SANS_SERIF
        }
        cachedBold = pair.first
        cachedMed = pair.second
        return pair
    }

    private fun textPaint(
        tf: Typeface,
        size: Float,
        color: Int,
        align: Paint.Align = Paint.Align.LEFT,
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = tf
        textSize = size
        this.color = color
        textAlign = align
    }
}
