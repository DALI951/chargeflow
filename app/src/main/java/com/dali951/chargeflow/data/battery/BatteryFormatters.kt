package com.dali951.chargeflow.data.battery

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Formats all battery telemetry numbers with Western 0-9 digits (Locale.US)
 * so tabular readouts and decorative OFL clock faces render crisply across all locales including Arabic.
 */
object BatteryFormatters {

    fun formatTemp(tempC: Double, useFahrenheit: Boolean, decimals: Int = 1): String {
        val value = if (useFahrenheit) tempC * 9.0 / 5.0 + 32.0 else tempC
        val unit = if (useFahrenheit) "°F" else "°C"
        return String.format(Locale.US, "%.${decimals}f%s", value, unit)
    }

    fun formatTempValueOnly(tempC: Double, useFahrenheit: Boolean): String {
        val value = if (useFahrenheit) tempC * 9.0 / 5.0 + 32.0 else tempC
        return String.format(Locale.US, "%.1f", value)
    }

    fun tempUnitSymbol(useFahrenheit: Boolean): String = if (useFahrenheit) "°F" else "°C"

    fun formatVoltageMv(voltageMv: Int): String =
        String.format(Locale.US, "%d mV", voltageMv)

    fun formatVoltageV(voltageMv: Int, decimals: Int = 3): String =
        String.format(Locale.US, "%.${decimals}f V", voltageMv / 1000.0)

    fun formatVoltageVCompact(voltageMv: Int): String =
        String.format(Locale.US, "%.2fV", voltageMv / 1000.0)

    fun formatCurrentMa(currentMa: Double, signed: Boolean = true): String {
        val rounded = currentMa.roundToInt()
        return if (signed) {
            if (rounded > 0) String.format(Locale.US, "+%d mA", rounded)
            else String.format(Locale.US, "%d mA", rounded)
        } else {
            String.format(Locale.US, "%d mA", abs(rounded))
        }
    }

    fun formatWattage(wattageW: Double, decimals: Int = 1, signed: Boolean = true): String {
        val absW = abs(wattageW)
        return when {
            !signed -> String.format(Locale.US, "%.${decimals}f W", absW)
            wattageW > 0.05 -> String.format(Locale.US, "+%.${decimals}f W", absW)
            wattageW < -0.05 -> String.format(Locale.US, "-%.${decimals}f W", absW)
            else -> String.format(Locale.US, "%.${decimals}f W", 0.0)
        }
    }

    fun formatWattageCompact(wattageW: Double): String =
        String.format(Locale.US, "%.1fW", abs(wattageW))

    fun formatMilliwatts(wattageW: Double): String {
        val mw = (wattageW * 1000.0).roundToInt()
        return if (mw > 0) String.format(Locale.US, "+%d mW", mw)
        else String.format(Locale.US, "%d mW", mw)
    }

    fun formatMah(mah: Int): String {
        val nf = NumberFormat.getIntegerInstance(Locale.US)
        return "${nf.format(mah)} mAh"
    }

    fun formatPercentPrecise(precise: Double): String =
        String.format(Locale.US, "%.2f%%", precise.coerceIn(0.0, 100.0))

    fun formatDurationShort(durationMs: Long): String {
        if (durationMs < 0L) return "-"
        val totalSec = durationMs / 1000L
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        return when {
            hours > 0L -> String.format(Locale.US, "%dh %dm", hours, mins)
            mins > 0L -> String.format(Locale.US, "%dm", mins)
            else -> String.format(Locale.US, "%ds", totalSec.coerceAtLeast(0L))
        }
    }

    fun formatDurationLong(durationMs: Long): String {
        if (durationMs <= 0L) return "0 sec"
        val totalSec = durationMs / 1000L
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return when {
            hours > 0L -> String.format(Locale.US, "%d hr %d min", hours, mins)
            mins > 0L -> String.format(Locale.US, "%d min %d sec", mins, secs)
            else -> String.format(Locale.US, "%d sec", secs)
        }
    }

    fun formatDurationColon(durationMs: Long): String {
        if (durationMs <= 0L) return "--:--"
        val totalMin = (durationMs / 60_000L).coerceAtLeast(0L)
        val hours = totalMin / 60L
        val mins = totalMin % 60L
        return String.format(Locale.US, "%02d:%02d", hours, mins)
    }

    fun estimateRemainingMs(
        snapshot: BatterySnapshot,
        capacityMah: Int?,
        avgCurrentMa: Double? = null,
    ): Long? {
        if (snapshot.status == ChargeStatus.FULL) return null
        if (snapshot.isCharging && snapshot.systemChargeTimeRemainingMs != null && snapshot.systemChargeTimeRemainingMs > 0L) {
            return snapshot.systemChargeTimeRemainingMs
        }
        val cap = capacityMah?.takeIf { it > 0 } ?: return null
        val cur = (avgCurrentMa?.takeIf { abs(it) >= 30.0 } ?: snapshot.currentMa)
        val absCur = abs(cur)
        if (absCur < 30.0) return null

        val hours = if (snapshot.isCharging) {
            val remainingMah = cap * ((100.0 - snapshot.levelPrecise).coerceAtLeast(0.0) / 100.0)
            // Account mildly for CV taper near 100%
            val taperFactor = if (snapshot.level < 80) 1.15 else 1.25
            (remainingMah / absCur) * taperFactor
        } else {
            val remainingMah = cap * (snapshot.levelPrecise.coerceAtLeast(0.0) / 100.0)
            remainingMah / absCur
        }
        if (hours <= 0.0 || hours > 240.0) return null
        return (hours * 3_600_000.0).toLong()
    }
}
