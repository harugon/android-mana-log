package com.harugon.manalog

import android.content.Context
import com.harugon.manalog.data.local.ManaLogDatabase
import com.harugon.manalog.data.prefs.SettingsRepository
import com.harugon.manalog.data.repository.ManaLogRepository
import com.harugon.manalog.data.usage.InstalledApps
import com.harugon.manalog.data.usage.UsageAccess
import com.harugon.manalog.data.usage.UsageCollector
import com.harugon.manalog.domain.usecase.SyncUseCase
import com.harugon.manalog.notification.NotificationHelper
import com.harugon.manalog.worker.WorkScheduler

/** 手動DI。アプリ全体で共有する依存を保持する。 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val database: ManaLogDatabase by lazy { ManaLogDatabase.create(appContext) }
    val settingsRepository by lazy { SettingsRepository(appContext) }
    val repository by lazy { ManaLogRepository(database, settingsRepository) }
    val usageAccess by lazy { UsageAccess(appContext) }
    val installedApps by lazy { InstalledApps(appContext) }
    val collector by lazy { UsageCollector(database, repository, settingsRepository, usageAccess) }
    val notificationHelper by lazy { NotificationHelper(appContext) }
    val workScheduler by lazy { WorkScheduler(appContext) }
    val syncUseCase by lazy { SyncUseCase(database, repository, collector, notificationHelper, installedApps) }

    /** 全データ初期化：Worker停止・通知取消・DB/設定消去（仕様 11） */
    suspend fun resetAll() {
        workScheduler.cancelAll()
        notificationHelper.cancelAll()
        repository.resetAll()
    }
}
