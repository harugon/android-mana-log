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

class WorkScheduler(private val context: Context) {
    private val wm get() = WorkManager.getInstance(context)

    fun schedulePeriodic() {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).build()
        wm.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun scheduleSnooze() {
        val request = OneTimeWorkRequestBuilder<SnoozeWorker>().setInitialDelay(1, TimeUnit.HOURS).build()
        wm.enqueueUniqueWork(SNOOZE_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelAll() {
        wm.cancelUniqueWork(PERIODIC_WORK)
        wm.cancelUniqueWork(SNOOZE_WORK)
    }

    companion object {
        const val PERIODIC_WORK = "manalog-periodic-sync"
        const val SNOOZE_WORK = "manalog-snooze"
    }
}
