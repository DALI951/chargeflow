package com.dali951.chargeflow.data.battery

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import com.dali951.chargeflow.R
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

@Serializable
data class DeviceCapacityCatalog(
    val exact: Map<String, Int> = emptyMap(),
    val prefixes: Map<String, Int> = emptyMap(),
    val dualCellPrefixes: List<String> = emptyList(),
)

/**
 * API 35-safe 4-tier factory design capacity resolver:
 * 1. User manual override
 * 2. Guarded PowerProfile reflection
 * 3. Bundled popular-device model table
 * 4. NeedsManualEntry (never fakes ~100% from degraded CHARGE_COUNTER / level)
 */
class DesignCapacityResolver(
    private val catalog: DeviceCapacityCatalog,
    private val powerProfileProvider: () -> Int? = { null },
) {
    fun resolve(manualOverrideMah: Int?, model: String): DesignCapacityResult {
        if (manualOverrideMah != null && manualOverrideMah in MIN_VALID_MAH..MAX_VALID_MAH) {
            return DesignCapacityResult.Known(manualOverrideMah, DesignCapacityResult.Source.MANUAL)
        }

        val reflected = runCatching { powerProfileProvider() }.getOrNull()
        if (reflected != null && reflected in MIN_VALID_MAH..MAX_VALID_MAH) {
            return DesignCapacityResult.Known(reflected, DesignCapacityResult.Source.POWER_PROFILE)
        }

        val normalizedModel = model.trim()
        if (normalizedModel.isNotEmpty()) {
            catalog.exact[normalizedModel]?.takeIf { it in MIN_VALID_MAH..MAX_VALID_MAH }?.let {
                return DesignCapacityResult.Known(it, DesignCapacityResult.Source.DEVICE_TABLE)
            }
            val matchedPrefix = catalog.prefixes.entries
                .sortedByDescending { it.key.length }
                .firstOrNull { normalizedModel.startsWith(it.key, ignoreCase = true) }
                ?.value
            if (matchedPrefix != null && matchedPrefix in MIN_VALID_MAH..MAX_VALID_MAH) {
                return DesignCapacityResult.Known(matchedPrefix, DesignCapacityResult.Source.DEVICE_TABLE)
            }
        }

        return DesignCapacityResult.NeedsManualEntry
    }

    fun isLikelyDualCell(model: String, rawVoltageMv: Int): Boolean {
        if (rawVoltageMv > 6000) return true
        val trimmed = model.trim()
        if (trimmed.isEmpty()) return false
        return catalog.dualCellPrefixes.any { trimmed.startsWith(it, ignoreCase = true) }
    }

    companion object {
        const val MIN_VALID_MAH = 800
        const val MAX_VALID_MAH = 25_000

        private val json = Json { ignoreUnknownKeys = true }

        fun fromContext(context: Context): DesignCapacityResolver {
            val catalog = runCatching {
                context.resources.openRawResource(R.raw.device_capacities)
                    .bufferedReader()
                    .use { json.decodeFromString<DeviceCapacityCatalog>(it.readText()) }
            }.getOrDefault(DeviceCapacityCatalog())

            return DesignCapacityResolver(
                catalog = catalog,
                powerProfileProvider = { readPowerProfileCapacity(context) },
            )
        }

        @SuppressLint("PrivateApi")
        private fun readPowerProfileCapacity(context: Context): Int? {
            return runCatching {
                val clazz = Class.forName("com.android.internal.os.PowerProfile")
                val ctor = clazz.getConstructor(Context::class.java)
                val instance = ctor.newInstance(context)
                val method = clazz.getMethod("getBatteryCapacity")
                val value = (method.invoke(instance) as? Double) ?: return null
                value.roundToInt().takeIf { it in MIN_VALID_MAH..MAX_VALID_MAH }
            }.getOrNull()
        }

        fun currentModel(): String = Build.MODEL.orEmpty()
    }
}
