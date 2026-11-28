package com.harugon.manalog

import android.app.Application
import com.harugon.manalog.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ManaLogApp : Application() {
    lateinit var container: AppContainer
        private set

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationHelper.createChannels()
        container.liveNotifier.createChannel()
        appScope.launch {
            // 初期設定済みなら定期Workを（一意名・KEEPで）登録し直す。強制停止後の起動時にも再開される。
            if (container.settingsRepository.current().onboardingCompleted) {
                container.workScheduler.schedulePeriodic()
            }
            // ウィジェット選択画面の生成プレビュー（Android 15+ のAPI）
            WidgetUpdater.publishPreview(this@ManaLogApp)
        }
    }
}
