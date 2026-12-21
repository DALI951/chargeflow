package com.dali951.chargeflow.data.battery

import java.io.File

/**
 * Safely probes Linux/Android power_supply sysfs nodes once and caches only the
 * paths that are readable on the current device (respecting SELinux — blocked paths are
 * never retried). When accessible, kernel sysfs nodes provide instant, uncached hardware
 * voltage, temperature, current, and Coulomb counter readings rather than the 30-60s
 * throttled sticky ACTION_BATTERY_CHANGED broadcast cache.
 */
internal class SysfsBatteryProbe(
    private val baseDirs: List<String> = DEFAULT_BASE_DIRS,
) {
    @Volatile
    private var probed = false

    private var voltageFile: File? = null
    private var tempFile: File? = null
    private var currentFile: File? = null
    private var chargeCounterFile: File? = null
    private var chargeFullFile: File? = null

    private fun ensureProbed() {
        if (probed) return
        synchronized(this) {
            if (probed) return
            voltageFile = findReadableFile(listOf("voltage_now", "batt_vol"))
            tempFile = findReadableFile(listOf("temp", "batt_temp"))
            currentFile = findReadableFile(listOf("current_now", "batt_current_now"))
            chargeCounterFile = findReadableFile(listOf("charge_counter"))
            chargeFullFile = findReadableFile(listOf("charge_full", "charge_full_design"))
            probed = true
        }
    }

    fun readVoltageMv(): Int? {
        ensureProbed()
        val raw = readLong(voltageFile) ?: return null
        return normalizeVoltageToMv(raw)
    }

    fun readTempC(): Double? {
        ensureProbed()
        val raw = readLong(tempFile) ?: return null
        return normalizeTempToC(raw)
    }

    fun readCurrentNowRaw(): Int? {
        ensureProbed()
        val raw = readLong(currentFile) ?: return null
        if (raw < Int.MIN_VALUE + 1L || raw > Int.MAX_VALUE - 1L) return null
        return raw.toInt()
    }

    fun readChargeCounterUah(): Long? {
        ensureProbed()
        val raw = readLong(chargeCounterFile) ?: return null
        return normalizeChargeCounterToUah(raw)
    }

    fun readChargeFullMah(): Int? {
        ensureProbed()
        val raw = readLong(chargeFullFile) ?: return null
        return normalizeChargeFullToMah(raw)
    }

    private fun findReadableFile(nodeNames: List<String>): File? {
        for (dir in baseDirs) {
            for (name in nodeNames) {
                val f = File(dir, name)
                if (readLong(f) != null) return f
            }
        }
        return null
    }

    private fun readLong(file: File?): Long? {
        if (file == null) return null
        return runCatching {
            file.bufferedReader().use { it.readLine()?.trim()?.toLongOrNull() }
        }.getOrNull()
    }

    companion object {
        private val DEFAULT_BASE_DIRS = listOf(
            "/sys/class/power_supply/battery",
            "/sys/class/power_supply/bms",
            "/sys/class/power_supply/Battery",
            "/sys/class/power_supply/max170xx_battery",
            "/sys/class/power_supply/qcom-battery",
        )

        internal fun normalizeVoltageToMv(raw: Long): Int? {
            if (raw <= 0L) return null
            val mv = when {
                raw > 100_000L -> (raw / 1000L).toInt()
                raw in 1L..20L -> (raw * 1000L).toInt()
                else -> raw.toInt()
            }
            return mv.takeIf { it in 2_000..20_000 }
        }

        internal fun normalizeTempToC(raw: Long): Double? {
            // Standard Linux power_supply reports tenths of °C (e.g. 324 -> 32.4°C).
            // Some kernels report millidegrees (32400 -> 32.4°C) or whole °C (32 -> 32.0°C).
            val tempC = when {
                raw in -200_000L..120_000L && (raw >= 1000L || raw <= -1000L) -> raw / 1000.0
                raw in -200L..1200L && (raw >= 100L || raw <= -100L) -> raw / 10.0
                raw in -20L..95L -> raw.toDouble()
                else -> return null
            }
            return tempC.takeIf { it in -20.0..95.0 }
        }

        internal fun normalizeChargeCounterToUah(raw: Long): Long? {
            if (raw <= 0L) return null
            // Standard is uAh (e.g. 3_200_000 uAh). Guard against mAh-only kernels (< 30_000).
            val uah = if (raw in 50L..30_000L) raw * 1000L else raw
            return uah.takeIf { it in 10_000L..30_000_000L }
        }

        internal fun normalizeChargeFullToMah(raw: Long): Int? {
            if (raw <= 0L) return null
            val mah = when {
                raw > 100_000L -> (raw / 1000L).toInt()
                else -> raw.toInt()
            }
            return mah.takeIf { it in DesignCapacityResolver.MIN_VALID_MAH..DesignCapacityResolver.MAX_VALID_MAH }
        }
    }
}
