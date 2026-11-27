package com.harugon.manalog.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TrackedAppEntity::class,
        UsageSessionEntity::class,
        ManualSessionEntity::class,
        GoalSettingEntity::class,
        CoverageIntervalEntity::class,
        NotificationLogEntity::class,
        CollectionStateEntity::class,
        RestDayEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class ManaLogDatabase : RoomDatabase() {
    abstract fun trackedAppDao(): TrackedAppDao
    abstract fun usageSessionDao(): UsageSessionDao
    abstract fun manualSessionDao(): ManualSessionDao
    abstract fun goalSettingDao(): GoalSettingDao
    abstract fun coverageDao(): CoverageDao
    abstract fun notificationLogDao(): NotificationLogDao
    abstract fun collectionStateDao(): CollectionStateDao
    abstract fun restDayDao(): RestDayDao

    companion object {
        const val NAME = "manalog.db"

        fun create(context: Context): ManaLogDatabase =
            Room.databaseBuilder(context, ManaLogDatabase::class.java, NAME).build()
    }
}
