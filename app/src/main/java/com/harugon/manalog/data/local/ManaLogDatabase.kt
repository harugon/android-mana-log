package com.harugon.manalog.data.local

import android.content.Context
import androidx.room.AutoMigration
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
        StudyGroupEntity::class,
        StudyGroupAppEntity::class,
        GroupGoalEntity::class,
    ],
    version = 3,
    exportSchema = true,
    autoMigrations = [
        // v2：学習グループ（テーブル追加と manual_session.group_id の追加のみ）
        AutoMigration(from = 1, to = 2),
        // v3：勉強タイマー（manual_session.source の追加のみ。既存の記録は MANUAL）
        AutoMigration(from = 2, to = 3),
    ],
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
    abstract fun studyGroupDao(): StudyGroupDao

    companion object {
        const val NAME = "manalog.db"

        fun create(context: Context): ManaLogDatabase =
            Room.databaseBuilder(context, ManaLogDatabase::class.java, NAME).build()
    }
}
