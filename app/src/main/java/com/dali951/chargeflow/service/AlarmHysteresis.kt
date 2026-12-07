package com.dali951.chargeflow.service

data class AlertConfig(
    val chargeLimitEnabled: Boolean,
    val chargeLimitPercent: Int,
    val lowBatteryEnabled: Boolean,
    val lowBatteryPercent: Int,
    val tempLimitEnabled: Boolean,
    val tempLimitCelsius: Int,
)

enum class AlertEvent {
    CHARGE_LIMIT_REACHED,
    LOW_BATTERY_REACHED,
    HIGH_TEMPERATURE_REACHED,
}

class AlarmHysteresis {
    private var chargeFired = false
    private var lowBatteryFired = false
    private var tempFired = false

    fun evaluate(
        level: Int,
        isPluggedChargingOrFull: Boolean,
        tempC: Double,
        config: AlertConfig,
    ): List<AlertEvent> {
        val events = mutableListOf<AlertEvent>()

        // Charge limit (reset on unplug or drop <= limit - 3)
        if (!config.chargeLimitEnabled || !isPluggedChargingOrFull || level <= config.chargeLimitPercent - 3) {
            chargeFired = false
        } else if (!chargeFired && level >= config.chargeLimitPercent) {
            chargeFired = true
            events += AlertEvent.CHARGE_LIMIT_REACHED
        }

        // Low battery (reset when plugged/charging or rise >= limit + 3)
        if (!config.lowBatteryEnabled || isPluggedChargingOrFull || level >= config.lowBatteryPercent + 3) {
            lowBatteryFired = false
        } else if (!lowBatteryFired && level <= config.lowBatteryPercent) {
            lowBatteryFired = true
            events += AlertEvent.LOW_BATTERY_REACHED
        }

        // High temperature (reset when temp <= limit - 2.0 C)
        if (!config.tempLimitEnabled || tempC <= config.tempLimitCelsius - 2.0) {
            tempFired = false
        } else if (!tempFired && tempC >= config.tempLimitCelsius) {
            tempFired = true
            events += AlertEvent.HIGH_TEMPERATURE_REACHED
        }

        return events
    }

    fun reset() {
        chargeFired = false
        lowBatteryFired = false
        tempFired = false
    }
}
