package com.harugon.manalog

import android.content.Context
import com.harugon.manalog.data.local.ManaLogDatabase
import com.harugon.manalog.data.prefs.SettingsRepository
import com.harugon.manalog.data.repository.ManaLogRepository
import com.harugon.manalog.data.usage.InstalledApps
import com.harugon.manalog.data.usage.UsageAccess
import com.harugon.manalog.data.usage.UsageCollector
import com.harugon.manalog.data.ai.NanoCheerGenerator
import com.harugon.manalog.launcher.AppIconManager
import com.harugon.manalog.launcher.AppIconVariant
import com.harugon.manalog.domain.usecase.CheerService
import com.harugon.manalog.domain.usecase.LiveSessionManager
import com.harugon.manalog.domain.usecase.StudyTimerManager
import com.harugon.manalog.notification.StudyTimerNotifier
import com.harugon.manalog.domain.usecase.SyncUseCase
import com.harugon.manalog.notification.LiveSessionNotifier
import com.harugon.manalog.widget.WidgetUpdater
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
    val appIconManager by lazy { AppIconManager(appContext) }
    val nanoGenerator by lazy { NanoCheerGenerator(appContext) }
    val cheerService by lazy { CheerService(settingsRepository, nanoGenerator) }
    val liveNotifier by lazy { LiveSessionNotifier(appContext) }
    val liveSession by lazy {
        LiveSessionManager(settingsRepository, repository, liveNotifier, notificationHelper, installedApps, workScheduler)
    }
    val studyTimerNotifier by lazy { StudyTimerNotifier(appContext) }
    val studyTimer by lazy { StudyTimerManager(settingsRepository, repository, studyTimerNotifier, liveSession) }
    val syncUseCase by lazy {
        SyncUseCase(
            appContext, database, repository, collector, notificationHelper, installedApps, liveSession, cheerService,
            settingsRepository, studyTimer, workScheduler,
        )
    }

    /** 全データ初期化：Worker停止・通知取消・DB/設定消去（仕様 11） */
    suspend fun resetAll() {
        workScheduler.cancelAll()
        notificationHelper.cancelAll()
        studyTimerNotifier.cancelAll()
        repository.resetAll()
        // 初期化後は標準アイコンに戻す（アプリが裏に回ったときに切り替え）
        settingsRepository.setPendingIcon(AppIconVariant.DEFAULT.name)
        val snapshot = repository.loadSnapshot()
        WidgetUpdater.updateAll(appContext, snapshot)
        com.harugon.manalog.widget.TomoshibiWidgetUpdater.updateAll(appContext, snapshot)
    }
}
