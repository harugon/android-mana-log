package com.harugon.manalog.worker

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.os.Looper
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.harugon.manalog.ManaLogApp
import com.harugon.manalog.domain.logic.NotificationType
import com.harugon.manalog.notification.LiveSessionNotifier
import com.harugon.manalog.notification.NotificationHelper
import com.harugon.manalog.ui.daytimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone
import java.util.concurrent.Executors

/** 学習ロードを進める Work が、自分自身の予約や取り消しで途中で止まらないこと */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], application = ManaLogApp::class)
class LiveCheckWorkerTest {

    @Test
    fun reachingTheGoalInTheWorkerIsToldOnlyOnce() {
        val zone = daytimeZone()
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        val app = RuntimeEnvironment.getApplication() as ManaLogApp
        WorkManagerTestInitHelper.initializeTestWorkManager(
            app,
            Configuration.Builder().setExecutor(Executors.newFixedThreadPool(2)).setTaskExecutor(Executors.newSingleThreadExecutor()).build(),
            WorkManagerTestInitHelper.ExecutorsMode.PRESERVE_EXECUTORS,
        )
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val c = app.container
        val now = System.currentTimeMillis()
        val minute = 60_000L
        val nm = shadowOf(app.getSystemService(NotificationManager::class.java))
        val zoneId = ZoneId.of(zone.toString())
        io {
            c.repository.resetAll()
            c.settingsRepository.completeOnboarding(now - 60 * minute)
            c.repository.setGoal(10, LocalDate.now(zoneId), now)
            assertTrue(c.liveSession.start(null))
        }
        assertNotNull(nm.getNotification(LiveSessionNotifier.ID_LIVE))

        // 学習が進んで、目標を超えたところで Work が動く
        io { c.repository.saveManual(null, now - 20 * minute, now - 5 * minute, null, now) }
        val work = WorkManager.getInstance(app).getWorkInfosForUniqueWork(WorkScheduler.LIVE_WORK).get().single()
        WorkManagerTestInitHelper.getTestDriver(app)!!.setInitialDelayMet(work.id)

        // 途中で止まると、達成を伝えたことが記録に残らない
        val today = LocalDate.now(zoneId).toString()
        fun logged() = io { c.database.notificationLogDao().forDate(today) }.count { it.type == NotificationType.ACHIEVEMENT.name }
        val deadline = System.nanoTime() + 8_000_000_000
        while (logged() == 0 && System.nanoTime() < deadline) Thread.sleep(50)
        assertEquals("今日の目標達成！", nm.getNotification(LiveSessionNotifier.ID_LIVE).extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("達成を伝えた記録が残ること", 1, logged())

        // 次の定期取得で、同じ達成をもう一度知らせない
        io { c.syncUseCase.sync() }
        assertNull(nm.getNotification(NotificationHelper.ID_ACHIEVEMENT))
    }

    /** 裏で実行し、そのあいだメインスレッドの仕事も進める（途中でメインスレッドを使う処理があるため） */
    private fun <T> io(block: suspend () -> T): T {
        val result = CoroutineScope(Dispatchers.IO).async { block() }
        val deadline = System.nanoTime() + 15_000_000_000
        while (!result.isCompleted) {
            check(System.nanoTime() < deadline) { "終わらない" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        return runBlocking { result.await() }
    }
}
