package com.dali951.chargeflow.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class AggregatedProfilePoint(
    val levelPercent: Int,
    val avgRawWattageW: Double,
    val avgTempC: Double,
    val avgRawVoltageMv: Double,
    val avgCurrentMa: Double,
    val totalSamples: Int,
)

@Dao
interface ChargeFlowDao {

    // --- Samples ---
    @Insert
    suspend fun insertSample(sample: BatterySampleEntity)

    @Query("SELECT * FROM battery_samples WHERE timestampMs >= :sinceMs ORDER BY timestampMs ASC")
    fun observeSamplesSince(sinceMs: Long): Flow<List<BatterySampleEntity>>

    @Query("SELECT * FROM battery_samples ORDER BY timestampMs DESC LIMIT :limit")
    fun observeRecentSamples(limit: Int): Flow<List<BatterySampleEntity>>

    @Query("SELECT * FROM battery_samples ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun getRecentSamples(limit: Int): List<BatterySampleEntity>

    @Query("DELETE FROM battery_samples WHERE timestampMs < :beforeMs")
    suspend fun pruneSamplesBefore(beforeMs: Long)

    // --- Sessions ---
    @Insert
    suspend fun insertSession(session: BatterySessionEntity): Long

    @Update
    suspend fun updateSession(session: BatterySessionEntity)

    @Query("SELECT * FROM battery_sessions WHERE isComplete = 0 ORDER BY startTimeMs DESC LIMIT 1")
    suspend fun getActiveSession(): BatterySessionEntity?

    @Query("SELECT * FROM battery_sessions WHERE isComplete = 0 ORDER BY startTimeMs DESC LIMIT 1")
    fun observeActiveSession(): Flow<BatterySessionEntity?>

    @Query("SELECT * FROM battery_sessions WHERE isComplete = 1 ORDER BY startTimeMs DESC LIMIT :limit")
    fun observeCompletedSessions(limit: Int = 200): Flow<List<BatterySessionEntity>>

    @Query("SELECT * FROM battery_sessions WHERE isComplete = 1 ORDER BY startTimeMs DESC")
    suspend fun getAllCompletedSessions(): List<BatterySessionEntity>

    @Query("SELECT * FROM battery_sessions WHERE isComplete = 1 AND startTimeMs >= :sinceMs ORDER BY startTimeMs DESC")
    fun observeCompletedSessionsSince(sinceMs: Long): Flow<List<BatterySessionEntity>>

    @Query("SELECT * FROM battery_sessions WHERE type = 'CHARGE' ORDER BY startTimeMs DESC LIMIT 20")
    fun observeRecentChargeSessions(): Flow<List<BatterySessionEntity>>

    @Query("DELETE FROM battery_sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    // --- Power Level Buckets ---
    @Query("SELECT * FROM power_level_buckets WHERE pluggedType = :pluggedType AND bucketIndex = :bucketIndex LIMIT 1")
    suspend fun getBucket(pluggedType: String, bucketIndex: Int): PowerLevelBucketEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBucket(bucket: PowerLevelBucketEntity)

    @Query("SELECT * FROM power_level_buckets ORDER BY pluggedType ASC, bucketIndex ASC")
    fun observeAllBuckets(): Flow<List<PowerLevelBucketEntity>>

    @Query("DELETE FROM power_level_buckets")
    suspend fun clearBuckets()

    // --- Charging Profile Points ---
    @Query("SELECT * FROM charging_profile_points WHERE sessionId = :sessionId AND levelPercent = :levelPercent LIMIT 1")
    suspend fun getProfilePoint(sessionId: Long, levelPercent: Int): ChargingProfilePointEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfilePoint(point: ChargingProfilePointEntity)

    @Query(
        """
        SELECT levelPercent,
               SUM(sumRawWattageW) / SUM(sampleCount) AS avgRawWattageW,
               SUM(sumTempC) / SUM(sampleCount) AS avgTempC,
               CAST(SUM(sumRawVoltageMv) AS REAL) / SUM(sampleCount) AS avgRawVoltageMv,
               SUM(sumCurrentMa) / SUM(sampleCount) AS avgCurrentMa,
               SUM(sampleCount) AS totalSamples
        FROM charging_profile_points
        WHERE sampleCount > 0
        GROUP BY levelPercent
        ORDER BY levelPercent ASC
        """
    )
    fun observeAllTimeChargingProfile(): Flow<List<AggregatedProfilePoint>>

    @Query(
        """
        SELECT levelPercent,
               sumRawWattageW / sampleCount AS avgRawWattageW,
               sumTempC / sampleCount AS avgTempC,
               CAST(sumRawVoltageMv AS REAL) / sampleCount AS avgRawVoltageMv,
               sumCurrentMa / sampleCount AS avgCurrentMa,
               sampleCount AS totalSamples
        FROM charging_profile_points
        WHERE sessionId = :sessionId AND sampleCount > 0
        ORDER BY levelPercent ASC
        """
    )
    fun observeSessionChargingProfile(sessionId: Long): Flow<List<AggregatedProfilePoint>>

    // --- Health Measurements ---
    @Insert
    suspend fun insertHealthMeasurement(measurement: HealthMeasurementEntity)

    @Query("SELECT * FROM health_measurements ORDER BY timestampMs DESC LIMIT 50")
    fun observeHealthMeasurements(): Flow<List<HealthMeasurementEntity>>

    // --- Daily App Drain Correlation ---
    @Query("SELECT * FROM app_drain_daily WHERE dateEpochDay = :epochDay AND packageName = :pkg LIMIT 1")
    suspend fun getAppDrain(epochDay: Long, pkg: String): AppDrainDailyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppDrain(entity: AppDrainDailyEntity)

    @Query("SELECT * FROM app_drain_daily WHERE dateEpochDay = :epochDay")
    suspend fun getAppDrainForDay(epochDay: Long): List<AppDrainDailyEntity>

    @Query("DELETE FROM app_drain_daily WHERE dateEpochDay < :beforeEpochDay")
    suspend fun pruneAppDrainBefore(beforeEpochDay: Long)

    // --- Bulk Clear ---
    @Query("DELETE FROM battery_sessions WHERE isComplete = 1")
    suspend fun clearCompletedSessions()

    @Query("DELETE FROM charging_profile_points")
    suspend fun clearChargingProfiles()

    @Query("DELETE FROM health_measurements")
    suspend fun clearHealthMeasurements()
}
