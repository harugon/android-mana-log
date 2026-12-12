package com.harugon.manalog

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.harugon.manalog.launcher.AppIconVariant
import com.harugon.manalog.widget.WidgetUpdater
import com.harugon.updater.Updater
import com.harugon.updater.UpdaterConfig
import io.sentry.android.core.SentryAndroid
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
        // DSN を渡した release ビルドだけで初期化する。失敗してもアプリの起動を続ける
        if (BuildConfig.SENTRY_DSN.isNotBlank()) {
            runCatching {
                SentryAndroid.init(this) { options ->
                    options.dsn = BuildConfig.SENTRY_DSN
                    options.environment = if (BuildConfig.DEBUG) "debug" else "release"
                    options.release = "${BuildConfig.APPLICATION_ID}@${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}"
                    options.isEnableNdk = true
                    options.isSendDefaultPii = false
                    options.tracesSampleRate = 0.0
                }
            }
        }
        container = AppContainer(this)
        container.notificationHelper.createChannels()
        container.liveNotifier.createChannel()
        container.studyTimerNotifier.createChannels()
        // 自動アップデート。配信コントローラーの URL を渡したビルドだけで動く（debug ビルドでは何もしない）。
        // 通信できるのは設定された配信コントローラーと Sentry のホストだけ（network_security_config）
        if (BuildConfig.UPDATE_BASE_URL.isNotBlank()) {
            Updater.initialize(
                this,
                UpdaterConfig(
                    baseUrl = BuildConfig.UPDATE_BASE_URL,
                    appId = BuildConfig.UPDATE_APP_ID,
                    isDebugBuild = BuildConfig.DEBUG,
                    notificationIcon = R.drawable.ic_stat_update,
                ),
            ).onAppStart()
        }
        // アプリが裏に回ったら、選ばれたアイコンに切り替える（使用中に入口を変えると画面が閉じるため）
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                appScope.launch { applyPendingIcon() }
            }
        })
        appScope.launch {
            // 初期設定済みなら定期Workを（一意名・KEEPで）登録し直す。強制停止後の起動時にも再開される。
            if (container.settingsRepository.current().onboardingCompleted) {
                container.workScheduler.schedulePeriodic()
            }
            // ウィジェット選択画面の生成プレビュー（Android 15+ のAPI）
            WidgetUpdater.publishPreview(this@ManaLogApp)
            com.harugon.manalog.widget.TomoshibiWidgetUpdater.publishPreview(this@ManaLogApp)
        }
    }

    suspend fun applyPendingIcon() {
        val pending = container.settingsRepository.current().pendingIcon ?: return
        val variant = runCatching { AppIconVariant.valueOf(pending) }.getOrNull()
        if (variant != null) runCatching { container.appIconManager.apply(variant) }
        container.settingsRepository.setPendingIcon(null)
    }
}
