package com.dali951.chargeflow.data.prefs

import android.content.Context
import android.text.format.DateFormat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private val Context.chargeFlowDataStore: DataStore<Preferences> by preferencesDataStore(name = "chargeflow_prefs")

class UserPreferencesRepository(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val default24Hour = DateFormat.is24HourFormat(context)

    private val mappedFlow = context.chargeFlowDataStore.data.map { p -> mapPreferences(p) }

    val preferences: StateFlow<UserPreferences> = mappedFlow
        .stateIn(scope, SharingStarted.Eagerly, UserPreferences(use24HourTime = default24Hour, themeMode = ThemeMode.SYSTEM))

    suspend fun awaitPreferences(): UserPreferences = mappedFlow.first()

    private fun mapPreferences(p: Preferences): UserPreferences = UserPreferences(
                monitoringEnabled = p[Keys.PERSISTENT_BG_MONITORING] ?: false,
                aodActivation = enumOrDefault(p[Keys.AOD_ACTIVATION], AodActivationMode.ALWAYS_WHEN_CHARGING),
                clockStyle = enumOrDefault(p[Keys.CLOCK_STYLE], ClockStyle.HEAVY_SLAB),
                speedometerStyle = enumOrDefault(p[Keys.SPEEDOMETER_STYLE], SpeedometerStyle.THICK_ARC_OPEN),
                batteryDetailsStyle = enumOrDefault(p[Keys.DETAILS_STYLE], BatteryDetailsStyle.OUTLINED_CARDS),
                speedometerColor = enumOrDefault(p[Keys.SPEEDOMETER_COLOR], SpeedometerColor.PINK),
                speedometerBrightness = (p[Keys.SPEEDOMETER_BRIGHTNESS] ?: 0.80f).coerceIn(0.2f, 1.0f),
                aodMetrics = p[Keys.AOD_METRICS]?.let { raw ->
                    if (raw.isEmpty()) emptyList()
                    else raw.split(",").mapNotNull { name -> AodMetric.entries.firstOrNull { it.name == name } }
                } ?: listOf(AodMetric.TEMP, AodMetric.VOLTAGE, AodMetric.ESTIMATE),
                showWattsInsteadOfMa = p[Keys.SHOW_WATTS] ?: true,
                percentAsPrimary = p[Keys.PERCENT_PRIMARY] ?: true,
                showMoreInfoButton = p[Keys.SHOW_MORE_INFO] ?: true,
                showMediaControls = p[Keys.SHOW_MEDIA_CONTROLS] ?: false,
                showAodNotifications = p[Keys.SHOW_AOD_NOTIFS] ?: false,
                showTorchButton = p[Keys.SHOW_TORCH] ?: true,
                showCameraButton = p[Keys.SHOW_CAMERA] ?: true,
                powerSavingSeconds = p[Keys.POWER_SAVING_SEC] ?: 0,
                dimAfterSeconds = p[Keys.DIM_AFTER_SEC] ?: 0,
                hideAfterSeconds = p[Keys.HIDE_AFTER_SEC] ?: 0,
                hideOnSchedule = p[Keys.HIDE_ON_SCHEDULE] ?: false,
                hideFromMinute = p[Keys.HIDE_FROM_MIN] ?: (22 * 60),
                hideUntilMinute = p[Keys.HIDE_UNTIL_MIN] ?: (6 * 60),
                doubleTapToExit = p[Keys.DOUBLE_TAP_EXIT] ?: true,
                burnInProtection = p[Keys.BURN_IN] ?: true,
                dateFormat = enumOrDefault(p[Keys.DATE_FORMAT], DateFormatOption.EEE_MMM_D),
                use24HourTime = p[Keys.USE_24H] ?: default24Hour,
                themeMode = enumOrDefault(p[Keys.THEME_MODE], ThemeMode.SYSTEM),
                languageTag = p[Keys.LANGUAGE_TAG] ?: "",
                tempUnit = enumOrDefault(p[Keys.TEMP_UNIT], TempUnit.CELSIUS),
                dualCellOverride = p[Keys.DUAL_CELL_OVERRIDE]?.let {
                    when (it) {
                        1 -> true
                        0 -> false
                        else -> null
                    }
                },
                manualDesignCapacityMah = p[Keys.MANUAL_DESIGN_MAH]?.takeIf { it > 0 },
                chargeLimitEnabled = p[Keys.CHARGE_LIMIT_ENABLED] ?: false,
                chargeLimitPercent = (p[Keys.CHARGE_LIMIT_PCT] ?: 80).coerceIn(50, 100),
                lowBatteryEnabled = p[Keys.LOW_BAT_ENABLED] ?: false,
                lowBatteryPercent = (p[Keys.LOW_BAT_PCT] ?: 20).coerceIn(5, 50),
                tempLimitEnabled = p[Keys.TEMP_LIMIT_ENABLED] ?: false,
                tempLimitCelsius = (p[Keys.TEMP_LIMIT_C] ?: 42).coerceIn(35, 55),
                alarmSoundEnabled = p[Keys.ALARM_SOUND] ?: false,
                alarmToneUri = p[Keys.ALARM_TONE_URI]?.takeIf { it.isNotBlank() },
                alarmToneTitle = p[Keys.ALARM_TONE_TITLE]?.takeIf { it.isNotBlank() },
                notifMetrics = p[Keys.NOTIF_METRICS]?.let { raw ->
                    raw.split(",").mapNotNull { name -> NotifMetric.entries.firstOrNull { it.name == name } }
                        .ifEmpty { listOf(NotifMetric.PERCENT) }
                } ?: listOf(
                    NotifMetric.PERCENT,
                    NotifMetric.STATUS,
                    NotifMetric.WATTAGE,
                    NotifMetric.TEMPERATURE,
                    NotifMetric.VOLTAGE,
                ),
                showNotifOnLockScreen = p[Keys.SHOW_NOTIF_LOCK] ?: false,
                autoCheckUpdates = p[Keys.AUTO_UPDATE] ?: true,
                lastUpdateCheckMs = p[Keys.LAST_UPDATE_CHECK] ?: 0L,
            )

    suspend fun setMonitoringEnabled(enabled: Boolean) = edit { it[Keys.PERSISTENT_BG_MONITORING] = enabled }
    suspend fun setAodActivation(mode: AodActivationMode) = edit { it[Keys.AOD_ACTIVATION] = mode.name }
    suspend fun setClockStyle(style: ClockStyle) = edit { it[Keys.CLOCK_STYLE] = style.name }
    suspend fun setSpeedometerStyle(style: SpeedometerStyle) = edit { it[Keys.SPEEDOMETER_STYLE] = style.name }
    suspend fun setBatteryDetailsStyle(style: BatteryDetailsStyle) = edit { it[Keys.DETAILS_STYLE] = style.name }
    suspend fun setSpeedometerColor(color: SpeedometerColor) = edit { it[Keys.SPEEDOMETER_COLOR] = color.name }
    suspend fun setSpeedometerBrightness(value: Float) = edit { it[Keys.SPEEDOMETER_BRIGHTNESS] = value.coerceIn(0.2f, 1.0f) }
    suspend fun setAodMetrics(metrics: List<AodMetric>) = edit { it[Keys.AOD_METRICS] = metrics.joinToString(",") { m -> m.name } }
    suspend fun setShowWatts(v: Boolean) = edit { it[Keys.SHOW_WATTS] = v }
    suspend fun setPercentPrimary(v: Boolean) = edit { it[Keys.PERCENT_PRIMARY] = v }
    suspend fun setShowMoreInfo(v: Boolean) = edit { it[Keys.SHOW_MORE_INFO] = v }
    suspend fun setShowMediaControls(v: Boolean) = edit { it[Keys.SHOW_MEDIA_CONTROLS] = v }
    suspend fun setShowAodNotifications(v: Boolean) = edit { it[Keys.SHOW_AOD_NOTIFS] = v }
    suspend fun setShowTorch(v: Boolean) = edit { it[Keys.SHOW_TORCH] = v }
    suspend fun setShowCamera(v: Boolean) = edit { it[Keys.SHOW_CAMERA] = v }
    suspend fun setPowerSavingSeconds(sec: Int) = edit { it[Keys.POWER_SAVING_SEC] = sec }
    suspend fun setDimAfterSeconds(sec: Int) = edit { it[Keys.DIM_AFTER_SEC] = sec }
    suspend fun setHideAfterSeconds(sec: Int) = edit { it[Keys.HIDE_AFTER_SEC] = sec }
    suspend fun setHideOnSchedule(v: Boolean) = edit { it[Keys.HIDE_ON_SCHEDULE] = v }
    suspend fun setHideFromMinute(min: Int) = edit { it[Keys.HIDE_FROM_MIN] = min }
    suspend fun setHideUntilMinute(min: Int) = edit { it[Keys.HIDE_UNTIL_MIN] = min }
    suspend fun setDoubleTapToExit(v: Boolean) = edit { it[Keys.DOUBLE_TAP_EXIT] = v }
    suspend fun setBurnInProtection(v: Boolean) = edit { it[Keys.BURN_IN] = v }
    suspend fun setDateFormat(opt: DateFormatOption) = edit { it[Keys.DATE_FORMAT] = opt.name }
    suspend fun setUse24HourTime(v: Boolean) = edit { it[Keys.USE_24H] = v }
    suspend fun setThemeMode(mode: ThemeMode) = edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun setLanguageTag(tag: String) = edit { it[Keys.LANGUAGE_TAG] = tag }
    suspend fun setTempUnit(unit: TempUnit) = edit { it[Keys.TEMP_UNIT] = unit.name }
    suspend fun setDualCellOverride(v: Boolean?) = edit {
        if (v == null) it.remove(Keys.DUAL_CELL_OVERRIDE)
        else it[Keys.DUAL_CELL_OVERRIDE] = if (v) 1 else 0
    }
    suspend fun setManualDesignCapacity(mah: Int?) = edit {
        if (mah == null || mah <= 0) it.remove(Keys.MANUAL_DESIGN_MAH)
        else it[Keys.MANUAL_DESIGN_MAH] = mah
    }
    suspend fun setChargeLimit(enabled: Boolean, pct: Int) = edit {
        it[Keys.CHARGE_LIMIT_ENABLED] = enabled
        it[Keys.CHARGE_LIMIT_PCT] = pct.coerceIn(50, 100)
    }
    suspend fun setLowBattery(enabled: Boolean, pct: Int) = edit {
        it[Keys.LOW_BAT_ENABLED] = enabled
        it[Keys.LOW_BAT_PCT] = pct.coerceIn(5, 50)
    }
    suspend fun setTempLimit(enabled: Boolean, celsius: Int) = edit {
        it[Keys.TEMP_LIMIT_ENABLED] = enabled
        it[Keys.TEMP_LIMIT_C] = celsius.coerceIn(35, 55)
    }
    suspend fun setAlarmSoundEnabled(v: Boolean) = edit { it[Keys.ALARM_SOUND] = v }
    suspend fun setAlarmTone(uri: String?, title: String?) = edit {
        if (uri.isNullOrBlank()) it.remove(Keys.ALARM_TONE_URI) else it[Keys.ALARM_TONE_URI] = uri
        if (title.isNullOrBlank()) it.remove(Keys.ALARM_TONE_TITLE) else it[Keys.ALARM_TONE_TITLE] = title
    }
    suspend fun setNotifMetrics(metrics: List<NotifMetric>) = edit {
        it[Keys.NOTIF_METRICS] = metrics.joinToString(",") { m -> m.name }
    }
    suspend fun setShowNotifOnLockScreen(v: Boolean) = edit { it[Keys.SHOW_NOTIF_LOCK] = v }
    suspend fun setAutoCheckUpdates(v: Boolean) = edit { it[Keys.AUTO_UPDATE] = v }
    suspend fun setLastUpdateCheckMs(ms: Long) = edit { it[Keys.LAST_UPDATE_CHECK] = ms }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.chargeFlowDataStore.edit(block)
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T =
        raw?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default

    private object Keys {
        val PERSISTENT_BG_MONITORING = booleanPreferencesKey("persistent_bg_monitoring")
        val AOD_ACTIVATION = stringPreferencesKey("aod_activation")
        val CLOCK_STYLE = stringPreferencesKey("clock_style")
        val SPEEDOMETER_STYLE = stringPreferencesKey("speedometer_style")
        val DETAILS_STYLE = stringPreferencesKey("details_style")
        val SPEEDOMETER_COLOR = stringPreferencesKey("speedometer_color")
        val SPEEDOMETER_BRIGHTNESS = floatPreferencesKey("speedometer_brightness")
        val AOD_METRICS = stringPreferencesKey("aod_metrics")
        val SHOW_WATTS = booleanPreferencesKey("show_watts")
        val PERCENT_PRIMARY = booleanPreferencesKey("percent_primary")
        val SHOW_MORE_INFO = booleanPreferencesKey("show_more_info")
        val SHOW_MEDIA_CONTROLS = booleanPreferencesKey("show_media_controls")
        val SHOW_AOD_NOTIFS = booleanPreferencesKey("show_aod_notifs")
        val SHOW_TORCH = booleanPreferencesKey("show_torch")
        val SHOW_CAMERA = booleanPreferencesKey("show_camera")
        val POWER_SAVING_SEC = intPreferencesKey("power_saving_sec")
        val DIM_AFTER_SEC = intPreferencesKey("dim_after_sec")
        val HIDE_AFTER_SEC = intPreferencesKey("hide_after_sec")
        val HIDE_ON_SCHEDULE = booleanPreferencesKey("hide_on_schedule")
        val HIDE_FROM_MIN = intPreferencesKey("hide_from_min")
        val HIDE_UNTIL_MIN = intPreferencesKey("hide_until_min")
        val DOUBLE_TAP_EXIT = booleanPreferencesKey("double_tap_exit")
        val BURN_IN = booleanPreferencesKey("burn_in")
        val DATE_FORMAT = stringPreferencesKey("date_format")
        val USE_24H = booleanPreferencesKey("use_24h")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val TEMP_UNIT = stringPreferencesKey("temp_unit")
        val DUAL_CELL_OVERRIDE = intPreferencesKey("dual_cell_override")
        val MANUAL_DESIGN_MAH = intPreferencesKey("manual_design_mah")
        val CHARGE_LIMIT_ENABLED = booleanPreferencesKey("charge_limit_enabled")
        val CHARGE_LIMIT_PCT = intPreferencesKey("charge_limit_pct")
        val LOW_BAT_ENABLED = booleanPreferencesKey("low_bat_enabled")
        val LOW_BAT_PCT = intPreferencesKey("low_bat_pct")
        val TEMP_LIMIT_ENABLED = booleanPreferencesKey("temp_limit_enabled")
        val TEMP_LIMIT_C = intPreferencesKey("temp_limit_c")
        val ALARM_SOUND = booleanPreferencesKey("alarm_sound")
        val ALARM_TONE_URI = stringPreferencesKey("alarm_tone_uri")
        val ALARM_TONE_TITLE = stringPreferencesKey("alarm_tone_title")
        val NOTIF_METRICS = stringPreferencesKey("notif_metrics")
        val SHOW_NOTIF_LOCK = booleanPreferencesKey("show_notif_lock")
        val AUTO_UPDATE = booleanPreferencesKey("auto_update")
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")
    }
}
