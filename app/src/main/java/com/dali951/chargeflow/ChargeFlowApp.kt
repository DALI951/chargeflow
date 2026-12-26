package com.dali951.chargeflow

import android.app.Application
import android.content.Intent
import com.dali951.chargeflow.data.battery.BatteryHealthEstimator
import com.dali951.chargeflow.data.battery.BatteryReader
import com.dali951.chargeflow.data.battery.BatterySnapshot
import com.dali951.chargeflow.data.battery.DesignCapacityResolver
import com.dali951.chargeflow.data.battery.DesignCapacityResult
import com.dali951.chargeflow.data.battery.WeightedHealthSample
import com.dali951.chargeflow.data.db.ChargeFlowDatabase
import com.dali951.chargeflow.data.prefs.UserPreferencesRepository
import com.dali951.chargeflow.data.update.GitHubUpdateRepository
import com.dali951.chargeflow.data.usage.UsageStatsRepository
import com.dali951.chargeflow.service.BatteryTelemetryRecorder
import com.dali951.chargeflow.service.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ChargeFlowApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: ChargeFlowDatabase
        private set
    lateinit var prefsRepo: UserPreferencesRepository
        private set
    lateinit var batteryReader: BatteryReader
        private set
    lateinit var capacityResolver: DesignCapacityResolver
        private set
    lateinit var usageRepo: UsageStatsRepository
        private set
    lateinit var updateRepo: GitHubUpdateRepository
        private set
    lateinit var telemetryRecorder: BatteryTelemetryRecorder
        private set

    private val _liveSnapshot = MutableStateFlow(BatterySnapshot())
    val liveSnapshot: StateFlow<BatterySnapshot> = _liveSnapshot.asStateFlow()

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    lateinit var designCapacity: StateFlow<DesignCapacityResult>
        private set
    lateinit var estimatedCapacityMah: StateFlow<Int?>
        private set
    lateinit var effectiveCapacityMah: StateFlow<Int?>
        private set
    lateinit var healthPercent: StateFlow<Int?>
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        database = ChargeFlowDatabase.getInstance(this)
        prefsRepo = UserPreferencesRepository(this)
        batteryReader = BatteryReader(this)
        capacityResolver = DesignCapacityResolver.fromContext(this)
        usageRepo = UsageStatsRepository(this, database.dao())
        updateRepo = GitHubUpdateRepository(this)
        telemetryRecorder = BatteryTelemetryRecorder(this)

        val model = DesignCapacityResolver.currentModel()
        designCapacity = prefsRepo.preferences
            .map { prefs -> capacityResolver.resolve(prefs.manualDesignCapacityMah, model) }
            .stateIn(
                appScope,
                SharingStarted.Eagerly,
                capacityResolver.resolve(prefsRepo.preferences.value.manualDesignCapacityMah, model),
            )

        estimatedCapacityMah = database.dao().observeHealthMeasurements()
            .map { list ->
                BatteryHealthEstimator.weightedCapacity(
                    list.map { WeightedHealthSample(it.estimatedFullMah, it.deltaPercent, it.timestampMs) },
                )
            }
            .stateIn(appScope, SharingStarted.Eagerly, null)

        effectiveCapacityMah = combine(estimatedCapacityMah, designCapacity) { est, design ->
            est ?: design.mahOrNull
        }.stateIn(appScope, SharingStarted.Eagerly, designCapacity.value.mahOrNull)

        healthPercent = combine(estimatedCapacityMah, designCapacity) { est, design ->
            BatteryHealthEstimator.healthPercent(est, design.mahOrNull)
        }.stateIn(appScope, SharingStarted.Eagerly, null)

        // Populate immediate real reading on app start
        readCurrentSnapshot()
    }

    fun isDualCellActive(rawVoltageMv: Int = _liveSnapshot.value.rawVoltageMv): Boolean {
        val override = prefsRepo.preferences.value.dualCellOverride
        return override ?: capacityResolver.isLikelyDualCell(DesignCapacityResolver.currentModel(), rawVoltageMv)
    }

    fun readCurrentSnapshot(overrideIntent: Intent? = null): BatterySnapshot {
        val snap = batteryReader.read(
            dualCellResolver = { rawMv -> isDualCellActive(rawMv) },
            knownCapacityMah = effectiveCapacityMah.value,
            overrideIntent = overrideIntent,
        )
        _liveSnapshot.value = snap
        return snap
    }

    fun setServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
    }
}
