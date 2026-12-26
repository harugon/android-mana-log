package com.harugon.manalog.ui

import android.app.AppOpsManager
import android.graphics.Bitmap
import android.os.Process
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.view.drawToBitmap
import androidx.test.core.app.ActivityScenario
import com.harugon.manalog.MainActivity
import com.harugon.manalog.ManaLogApp
import com.harugon.manalog.domain.logic.GoalAdvice
import com.harugon.manalog.domain.logic.TimerMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.TimeZone

/**
 * 使い始めた日の体験（馴染みやすさ）の結合確認。出力先: app/build/screenshots
 * - 初期設定でともしびが案内し、目標の時間に合わせてアドバイスが変わる
 * - ホームの「はじめの一歩」が記録・達成・森の訪問に合わせて進み、閉じられる
 * - ともしびを続けてタップするとくすぐったがる
 * - 「5分だけ」で、いつもの設定を変えずにカウントダウンが始まる
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi", application = ManaLogApp::class)
class FirstDayScreenshotTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    // 実行した時刻によって流れが変わらないよう、今が昼になる時差で動かす
    private val zone = daytimeZone()
    private val outDir = File(System.getProperty("manalog.screenshotDir") ?: "build/screenshots").apply { mkdirs() }
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(
            RuntimeEnvironment.getApplication(),
            androidx.work.Configuration.Builder().setExecutor(androidx.work.testing.SynchronousExecutor()).build(),
        )
    }

    /** 途中で失敗しても画面を閉じる（開いたままだと、次のテストの画面と状態を取り合う） */
    @After
    fun tearDown() {
        if (::scenario.isInitialized) runCatching { scenario.close() }
    }

    @Test
    fun firstDayExperience() {
        val app = RuntimeEnvironment.getApplication() as ManaLogApp
        // 同じプロセスで先に動いたテストの設定が残っていても、初期状態から始める
        runBlocking(kotlinx.coroutines.Dispatchers.IO) { app.container.repository.resetAll() }
        setUsageAccess(app, granted = false)
        scenario = ActivityScenario.launch(MainActivity::class.java)

        // ---- 初期設定：ともしびのあいさつ（タップで自己紹介が続く） ----
        compose.waitUntilText("学習の習慣化をサポートします")
        compose.onNode(hasContentDescription("ともしび：はじめまして", substring = true)).performClick()
        compose.waitUntilDesc("ともしび：ぼくは小さな炎の妖精")

        compose.onNodeWithText("上記の内容を理解し、同意します").performScrollTo().performClick()
        compose.onNodeWithText("同意して次へ").performClick()
        compose.waitUntilText("使用状況へのアクセス")
        compose.onNodeWithText("許可せずに続ける").performClick()
        compose.waitUntilText("学習アプリを選ぶ")
        compose.onNodeWithText("あとで選ぶ").performClick()

        // 目標：選んだ時間に合わせてアドバイスが変わる
        compose.waitUntilText("1日の目標")
        compose.waitUntilDesc(GoalAdvice.comment(10))
        compose.onNodeWithText("5分").performScrollTo().performClick()
        compose.waitUntilDesc(GoalAdvice.comment(5))
        capture("46_onboarding_goal")
        compose.onNodeWithText("次へ").performClick()

        // 通知はオフにして完了（ホームを見やすくするため、ここで使用状況へのアクセスを許可済みにする）
        compose.waitUntilText("応援通知を受け取る")
        compose.onNode(isToggleable()).performClick()
        setUsageAccess(app, granted = true)
        compose.onNodeWithText("はじめる").performClick()

        // ---- はじめての日のホーム ----
        compose.waitUntilText("はじめの一歩")
        compose.waitUntilText("4つのうち 0つできました")
        // アプリ登録の案内は「はじめの一歩」にまとめる（同じ案内を二重に出さない）
        assertEquals(0, compose.onAllNodes(hasText("学習アプリを登録しましょう")).fetchSemanticsNodes().size)
        capture("47_home_first_day")

        // ともしびを続けてタップすると、くすぐったがる
        val mascot = hasContentDescription("ともしび：", substring = true)
        // 初日は「はじめの一歩」と「今日やること」の下にいるので、見えるところまで送る
        compose.onNode(mascot).performScrollTo()
        repeat(4) { compose.onNode(mascot).performClick() }
        compose.waitUntilDesc("くすぐったい")
        capture("48_mascot_tickle")

        // ---- 「5分だけ」：いつものタイマー設定は変えずに5分のカウントダウン ----
        // 学習アプリが未登録なので、「今日やること」のボタンはタイマーになる
        compose.onNodeWithText("5分だけはじめる").performScrollTo().performClick()
        compose.waitUntilDesc("残り")
        runBlocking {
            val t = app.container.settingsRepository.currentTimer()!!
            assertEquals(TimerMode.COUNTDOWN, t.mode)
            assertEquals(5 * 60_000L, t.phaseTargetMs)
            assertEquals("いつもの時間は変えない", 30, app.container.settingsRepository.current().timer.config.countdownMinutes)
        }
        compose.waitUntilDesc("ともしび：")
        capture("49_timer_quick_start")
        // 1分未満なので記録せずに終わる
        compose.onNodeWithText("終了").performClick()
        compose.waitUntilText("1分未満のため記録されません")
        compose.onNodeWithText("終了する").performClick()
        waitUntilIdle { runBlocking { app.container.settingsRepository.currentTimer() == null } }

        // ---- 記録・達成・森の訪問で「はじめの一歩」が進む ----
        // 6分のストップウォッチを記録 → はじめての達成。「できた！」画面で連続1日目を祝う
        runBlocking { app.container.studyTimer.start(TimerMode.STOPWATCH, null, System.currentTimeMillis() - 6 * 60_000L) }
        compose.waitUntilDesc("経過")
        compose.onNodeWithText("終了").performClick()
        compose.waitUntilText("おつかれさまでした")
        compose.onNodeWithText("記録する").performClick()
        waitUntilIdle { compose.onAllNodes(hasContentDescription("6分できた！", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntilDesc("1日連続達成")
        capture("55_record_done_first")
        assertTrue("お祝いはここで見せたので、ホームでは繰り返さない", runBlocking { app.container.settingsRepository.current().celebratedDate != null })
        // 戻る操作でも閉じられる
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntilText("今日の教科別")

        compose.onNodeWithText("ホーム").performClick()
        compose.waitUntilText("4つのうち 2つできました")
        compose.onNode(hasContentDescription("学習の森をのぞいてみる", substring = true)).performScrollTo().performClick()
        compose.waitUntilText("次に解放される風景")
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntilText("4つのうち 3つできました")
        assertTrue(runBlocking { app.container.settingsRepository.current().guide.forestVisited })
        compose.onNodeWithText("はじめの一歩").performScrollTo()
        capture("50_home_guide_progress")

        // 閉じると、もう表示しない
        compose.onNodeWithContentDescription("はじめの一歩を閉じる").performClick()
        waitUntilIdle { compose.onAllNodes(hasText("はじめの一歩")).fetchSemanticsNodes().isEmpty() }
        assertTrue(runBlocking { app.container.settingsRepository.current().guide.dismissed })
        assertFalse(runBlocking { app.container.repository.loadSnapshot().manual.isEmpty() })
        scenario.close()
    }

    private fun setUsageAccess(app: ManaLogApp, granted: Boolean) {
        val appOps = app.getSystemService(AppOpsManager::class.java)
        shadowOf(appOps).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName,
            if (granted) AppOpsManager.MODE_ALLOWED else AppOpsManager.MODE_IGNORED,
        )
    }

    /**
     * メインスレッドのタスクを処理しながら待つ。Robolectric の waitUntil はメインスレッドを進めないため、
     * DataStore を読んでから続きをメインスレッドで行う処理（タイマーの終了など）を待つときに使う。
     */
    private fun waitUntilIdle(timeoutMillis: Long = 15_000, condition: () -> Boolean) {
        compose.waitUntil(timeoutMillis) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            condition()
        }
    }

    private fun ComposeTestRule.waitUntilText(text: String) {
        waitUntil(timeoutMillis = 15_000) { onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
        waitForIdle()
    }

    private fun ComposeTestRule.waitUntilDesc(text: String) {
        waitUntil(timeoutMillis = 15_000) { onAllNodes(hasContentDescription(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
        waitForIdle()
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500))
        compose.waitForIdle()
        scenario.onActivity { activity ->
            val bmp = activity.window.decorView.rootView.drawToBitmap()
            File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
