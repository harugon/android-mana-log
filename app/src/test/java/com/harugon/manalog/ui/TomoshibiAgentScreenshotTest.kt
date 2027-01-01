package com.harugon.manalog.ui

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.view.drawToBitmap
import androidx.test.core.app.ActivityScenario
import com.harugon.manalog.MainActivity
import com.harugon.manalog.ManaLogApp
import com.harugon.manalog.domain.logic.ChartInsights
import com.harugon.manalog.domain.logic.CheerBank
import com.harugon.manalog.domain.logic.CheerSituation
import com.harugon.manalog.domain.logic.TimerMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
import java.time.Instant
import java.time.LocalDate
import java.util.TimeZone

/**
 * ともしびが自分で考えて話しかけ、案内し、思い出を語るまでの結合確認。出力先: app/build/screenshots
 * - いつもの時間になると少しだけ誘い、断るとその日はもう誘わない。「やってみる」で5分のタイマーが始まる
 * - 分析画面でグラフの横へ来て、順に指さして説明する
 * - 学習の森で、一緒に過ごした日々を振り返る
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi", application = ManaLogApp::class)
class TomoshibiAgentScreenshotTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    // 今が昼の12時台になる時差で動かす
    private val zone = daytimeZone()
    private val outDir = File(System.getProperty("manalog.screenshotDir") ?: "build/screenshots").apply { mkdirs() }
    private lateinit var scenario: ActivityScenario<MainActivity>
    private val app get() = RuntimeEnvironment.getApplication() as ManaLogApp

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(
            RuntimeEnvironment.getApplication(),
            androidx.work.Configuration.Builder().setExecutor(androidx.work.testing.SynchronousExecutor()).build(),
        )
        runBlocking(Dispatchers.IO) {
            app.container.repository.resetAll()
            seed()
        }
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        if (::scenario.isInitialized) runCatching { scenario.close() }
    }

    /** 24日前から、毎日11時に学習している（今日はまだ）。「いつもの時間」は11時になる */
    private suspend fun seed() {
        val now = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val setup = today.minusDays(24)
        fun at(d: LocalDate, h: Int) = d.atTime(h, 0).atZone(zone).toInstant().toEpochMilli()
        val c = app.container
        c.settingsRepository.setConsent(at(setup, 0))
        c.repository.setGoal(10, setup, at(setup, 0))
        c.settingsRepository.completeOnboarding(at(setup, 0))
        c.settingsRepository.setGrowthIntroduced()
        c.settingsRepository.markRewardsSeen((1..10).map { "level:$it" }.toSet() + setOf("item:x"))
        for (ago in 1L..24L) c.repository.saveManual(null, at(today.minusDays(ago), 11), at(today.minusDays(ago), 11) + (10 + ago * 7 % 23) * 60_000L, null, now)
    }

    private fun isOffer(desc: String) =
        (CheerBank.all(CheerSituation.OFFER) + CheerBank.all(CheerSituation.OFFER_USUAL)).any { it in desc }

    private fun mascotSays(): String = compose.onAllNodes(hasContentDescription("ともしび：", substring = true)).fetchSemanticsNodes()
        .joinToString { it.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { emptyList() }.joinToString() }

    @Test
    fun invitesOnceAndStartsTheTimer() {
        // 12時台。いつもの11時を過ぎて、まだ学習していないので、自分から誘う
        compose.waitUntilText("5分だけやってみる")
        dismissDialogs()
        assertTrue(mascotSays(), isOffer(mascotSays()))
        capture("70_agent_offer")

        // 断ると、やさしく返事をして、その日はもう誘わない
        compose.onNodeWithText("またあとで").performClick()
        waitUntilIdle { compose.onAllNodes(hasText("5分だけやってみる")).fetchSemanticsNodes().isEmpty() }
        assertTrue(mascotSays(), CheerBank.all(CheerSituation.OFFER_DECLINED).any { it in mascotSays() })
        val mascot = hasContentDescription("ともしび：", substring = true)
        // 続けてタップしても、誘いは出てこない（思い出の話などはする）
        var remembered = false
        repeat(6) {
            compose.onNode(mascot).performScrollTo().performClick()
            pause(1_500)
            assertEquals(0, compose.onAllNodes(hasText("5分だけやってみる")).fetchSemanticsNodes().size)
            remembered = remembered || compose.onAllNodes(hasText("思い出を見る")).fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue("思い出も話すこと", remembered)

        // 翌日になったことにすると、また誘う。「やってみる」で、いつもの設定を変えずに5分のタイマーが始まる
        runBlocking { app.container.settingsRepository.setOfferDeclined("2000-01-01") }
        scenario.recreate()
        for (i in 0 until 50) {
            if (compose.onAllNodes(hasText("5分だけやってみる")).fetchSemanticsNodes().isNotEmpty()) break
            compose.onNode(mascot).performScrollTo().performClick()
            pause(1_500)
        }
        compose.onNodeWithText("5分だけやってみる").performScrollTo().performClick()
        waitUntilIdle { runBlocking { app.container.settingsRepository.currentTimer() != null } }
        runBlocking {
            val t = app.container.settingsRepository.currentTimer()!!
            assertEquals(TimerMode.COUNTDOWN, t.mode)
            assertEquals(5 * 60_000L, t.phaseTargetMs)
        }
        compose.waitUntilDesc("残り")
    }

    @Test
    fun forgetsTheRefusalOnceYouStudy() {
        compose.waitUntilText("5分だけやってみる")
        dismissDialogs()
        fun saysLater() = CheerBank.all(CheerSituation.OFFER_DECLINED).any { it in mascotSays() }
        compose.onNodeWithText("またあとで").performClick()
        waitUntilIdle { saysLater() }
        // 気が変わって学習したら、「またあとで」への返事は引っこめる
        runBlocking(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val start = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atTime(11, 0).atZone(zone).toInstant().toEpochMilli()
            app.container.repository.saveManual(null, start, start + 5 * 60_000L, null, now)
        }
        waitUntilIdle { !saysLater() }
    }

    @Test
    fun explainsTheChartsByPointing() {
        compose.waitUntilText("5分だけやってみる")
        dismissDialogs()
        compose.onNodeWithText("分析").performClick()
        compose.waitUntilDesc(ChartInsights.INVITE)
        capture("71_analytics_invite")
        compose.onNodeWithText("見せて").performClick()
        compose.waitUntilDesc("長かったよ")
        pause(1_500)
        compose.onNodeWithText("次へ").assertIsDisplayed()
        capture("72_analytics_point_day")
        compose.onNodeWithText("次へ").performClick()
        compose.waitUntilDesc("はかどってるみたい")
        pause(1_500)
        compose.onNodeWithText("次へ").assertIsDisplayed()
        capture("73_analytics_point_weekday")
        compose.onNodeWithText("次へ").performClick()
        compose.waitUntilDesc("11時台に学ぶことが多いね")
        pause(1_500)
        capture("74_analytics_point_hour")
        compose.onNodeWithText("ありがとう").performClick()
        waitUntilIdle { compose.onAllNodes(hasText("ありがとう")).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("見せて").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun looksBackOnTheDaysTogether() {
        compose.waitUntilText("5分だけやってみる")
        dismissDialogs()
        compose.onNodeWithText("森を見に行く").performScrollTo().performClick()
        compose.waitUntilText("出会って25日目")
        compose.onNodeWithText("すべて見る", substring = true).performScrollTo()
        capture("75_memories")
        compose.onNodeWithText("すべて見る", substring = true).performClick()
        compose.waitUntilText("はじめて会った日")
        // 思い出から、その日の記録をひらく
        compose.onNodeWithText("はじめて会った日").performScrollTo().performClick()
        waitUntilIdle { compose.onAllNodes(hasText("出会って25日目")).fetchSemanticsNodes().isEmpty() }
    }

    /** 成長のお祝いなどの窓が出ていたら閉じる */
    private fun dismissDialogs() {
        listOf("とじる", "閉じる").forEach { label ->
            if (compose.onAllNodes(hasText(label)).fetchSemanticsNodes().isNotEmpty()) compose.onNodeWithText(label).performClick()
        }
        compose.waitForIdle()
    }

    private fun pause(millis: Long) {
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(millis))
        compose.waitForIdle()
    }

    private fun waitUntilIdle(condition: () -> Boolean) {
        compose.waitUntil(15_000) {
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
        pause(500)
        scenario.onActivity { activity ->
            val bmp = activity.window.decorView.rootView.drawToBitmap()
            File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
