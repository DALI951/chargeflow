package com.dali951.chargeflow.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        BatterySampleEntity::class,
        BatterySessionEntity::class,
        PowerLevelBucketEntity::class,
        ChargingProfilePointEntity::class,
        HealthMeasurementEntity::class,
        AppDrainDailyEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class ChargeFlowDatabase : RoomDatabase() {
    abstract fun dao(): ChargeFlowDao

    companion object {
        @Volatile
        private var INSTANCE: ChargeFlowDatabase? = null

        fun getInstance(context: Context): ChargeFlowDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChargeFlowDatabase::class.java,
                    "chargeflow.db",
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
    }
}
