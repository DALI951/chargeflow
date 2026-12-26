package com.dali951.chargeflow.data.prefs

data class UserPreferences(
    // Monitoring (24/7 foreground service is opt-in so there is never a stuck notification by default)
    val monitoringEnabled: Boolean = false,

    // AOD Design
    val aodActivation: AodActivationMode = AodActivationMode.ALWAYS_WHEN_CHARGING,
    val clockStyle: ClockStyle = ClockStyle.HEAVY_SLAB,
    val speedometerStyle: SpeedometerStyle = SpeedometerStyle.THICK_ARC_OPEN,
    val batteryDetailsStyle: BatteryDetailsStyle = BatteryDetailsStyle.OUTLINED_CARDS,
    val speedometerColor: SpeedometerColor = SpeedometerColor.PINK,
    val speedometerBrightness: Float = 0.80f,

    // What appears on AOD screen
    val aodMetrics: List<AodMetric> = listOf(AodMetric.TEMP, AodMetric.VOLTAGE, AodMetric.ESTIMATE),
    val showWattsInsteadOfMa: Boolean = true,
    val percentAsPrimary: Boolean = true,
    val showMoreInfoButton: Boolean = true,
    val showMediaControls: Boolean = false,
    val showAodNotifications: Boolean = false,
    val showTorchButton: Boolean = true,
    val showCameraButton: Boolean = true,

    // Behavior
    val powerSavingSeconds: Int = 0, // 0 = Never (keep AOD animations running continuously)
    val dimAfterSeconds: Int = 0, // 0 = Never
    val hideAfterSeconds: Int = 0, // 0 = Never
    val hideOnSchedule: Boolean = false,
    val hideFromMinute: Int = 22 * 60, // 22:00
    val hideUntilMinute: Int = 6 * 60, // 06:00
    val doubleTapToExit: Boolean = true,
    val burnInProtection: Boolean = true,

    // Format
    val dateFormat: DateFormatOption = DateFormatOption.EEE_MMM_D,
    val use24HourTime: Boolean = true,

    // General & Units
    val themeMode: ThemeMode = ThemeMode.DARK,
    val languageTag: String = "", // "" = system default
    val tempUnit: TempUnit = TempUnit.CELSIUS,
    val dualCellOverride: Boolean? = null, // null = auto-detect
    val manualDesignCapacityMah: Int? = null,

    // Alerts
    val chargeLimitEnabled: Boolean = false,
    val chargeLimitPercent: Int = 80,
    val lowBatteryEnabled: Boolean = false,
    val lowBatteryPercent: Int = 20,
    val tempLimitEnabled: Boolean = false,
    val tempLimitCelsius: Int = 42,
    val alarmSoundEnabled: Boolean = false,
    val alarmToneUri: String? = null,
    val alarmToneTitle: String? = null,
    val notifMetrics: List<NotifMetric> = listOf(
        NotifMetric.PERCENT,
        NotifMetric.STATUS,
        NotifMetric.WATTAGE,
        NotifMetric.TEMPERATURE,
        NotifMetric.VOLTAGE,
    ),
    val showNotifOnLockScreen: Boolean = false,

    // Updater
    val autoCheckUpdates: Boolean = true,
    val lastUpdateCheckMs: Long = 0L,
) {
    val useFahrenheit: Boolean get() = tempUnit == TempUnit.FAHRENHEIT
}
