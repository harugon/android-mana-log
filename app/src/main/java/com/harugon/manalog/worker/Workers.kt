package com.harugon.manalog.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.harugon.manalog.ManaLogApp
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** 定期取得と通知判断（原則15分間隔。実行時刻の厳密性は保証しない） */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as ManaLogApp).container
        return runCatching { container.syncUseCase.sync() }
            .fold(onSuccess = { Result.success() }, onFailure = { Result.retry() })
    }
}

/** 「1時間後に再通知」 */
class SnoozeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as ManaLogApp).container
        return runCatching { container.syncUseCase.sync(snoozeRequestId = id.toString()) }
            .fold(onSuccess = { Result.success() }, onFailure = { Result.retry() })
    }
}

/**
 * 学習セッション（Live Update）の再判定。「あと○分」の表示が変わるころに実行する。
 * 処理の途中で次の予約（または終了時の取り消し）をすると、実行中のこの Work 自身も取り消される。
 * 達成を伝えた記録が残らず、あとで同じ達成をもう一度知らせることのないように、最後まで実行する。
 */
class LiveCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as ManaLogApp).container
        return runCatching { withContext(NonCancellable) { container.syncUseCase.sync() } }
            .fold(onSuccess = { Result.success() }, onFailure = { Result.retry() })
    }
}

class WorkScheduler(private val context: Context) {
    private val wm get() = WorkManager.getInstance(context)

    /** 最後に予約した「いつもの時間」（同じ時刻なら予約し直さない。プロセスが終わると忘れるが、そのときは1回予約し直すだけ） */
    @Volatile
    private var usualAt: Long? = null

    fun schedulePeriodic() {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).build()
        wm.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun scheduleSnooze() {
        val request = OneTimeWorkRequestBuilder<SnoozeWorker>().setInitialDelay(1, TimeUnit.HOURS).build()
        wm.enqueueUniqueWork(SNOOZE_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    fun scheduleLiveCheck(delayMillis: Long) {
        val request = OneTimeWorkRequestBuilder<LiveCheckWorker>().setInitialDelay(delayMillis, TimeUnit.MILLISECONDS).build()
        wm.enqueueUniqueWork(LIVE_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelLiveCheck() {
        wm.cancelUniqueWork(LIVE_WORK)
    }

    /**
     * 次の「いつもの時間」の判定を予約する（null なら取り消す）。15分ごとの定期取得だけだと最大15分ずれるため、
     * その時刻に1回だけ実行する。省電力中は遅れることがあるが、その場合も定期取得で補う。
     */
    fun scheduleUsualTime(at: Long?, now: Long = System.currentTimeMillis()) {
        if (at == usualAt) return
        usualAt = at
        if (at == null) {
            wm.cancelUniqueWork(USUAL_WORK)
            return
        }
        // 判定の時間帯に確実に入るよう、少しだけ遅らせる。処理は定期取得と同じ（取得 → 集計 → 通知判定）
        val delay = (at - now).coerceAtLeast(0) + USUAL_MARGIN_MILLIS
        val request = OneTimeWorkRequestBuilder<SyncWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build()
        wm.enqueueUniqueWork(USUAL_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelAll() {
        wm.cancelUniqueWork(PERIODIC_WORK)
        wm.cancelUniqueWork(SNOOZE_WORK)
        wm.cancelUniqueWork(LIVE_WORK)
        wm.cancelUniqueWork(USUAL_WORK)
        usualAt = null
    }

    companion object {
        const val PERIODIC_WORK = "manalog-periodic-sync"
        const val SNOOZE_WORK = "manalog-snooze"
        const val LIVE_WORK = "manalog-live-session"
        const val USUAL_WORK = "manalog-usual-time"
        private const val USUAL_MARGIN_MILLIS = 30_000L
    }
}
