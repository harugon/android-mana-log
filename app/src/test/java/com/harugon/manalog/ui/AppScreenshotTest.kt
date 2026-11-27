package com.harugon.manalog.ui

import android.graphics.Bitmap
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.view.drawToBitmap
import androidx.test.core.app.ActivityScenario
import com.harugon.manalog.MainActivity
import com.harugon.manalog.ManaLogApp
import com.harugon.manalog.data.local.UsageSessionEntity
import com.harugon.manalog.domain.logic.TimeInterval
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

/**
 * 実アプリ（Room・DataStore・画面遷移を含む）をRobolectricで起動し、主要画面の描画結果を保存する。
 * 出力先: app/build/screenshots
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = ManaLogApp::class)
class AppScreenshotTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val zone = ZoneId.of("Asia/Tokyo")
    private val outDir = File(System.getProperty("manalog.screenshotDir") ?: "build/screenshots").apply { mkdirs() }

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
    }

    @Test
    fun onboardingAndMainScreens() {
        val app = RuntimeEnvironment.getApplication() as ManaLogApp
        scenario = ActivityScenario.launch(MainActivity::class.java)

        renderIcons(app)

        // 初期設定
        compose.waitUntilText("学習の習慣化をサポートします")
        capture("01_onboarding")

        // 20日分のデータを用意して初期設定完了にする
        val now = System.currentTimeMillis()
        runBlocking { seed(app, now) }
        compose.waitUntilText("連続達成")
        compose.waitForIdle()
        capture("02_home")
        compose.onNodeWithText("今週の記録").performScrollTo()
        capture("03_home_scrolled")

        compose.onNodeWithText("カレンダー").performClick()
        compose.waitUntilText("凡例")
        capture("04_calendar")

        compose.onNode(hasContentDescription("今日", substring = true)).performClick()
        compose.waitUntilText("アプリ別")
        capture("05_day_detail")
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

        compose.onNodeWithText("分析").performClick()
        compose.waitUntilText("過去7日間")
        capture("06_analytics")

        compose.onNodeWithText("設定").performClick()
        compose.waitUntilText("計測状態")
        capture("07_settings")

        compose.onNodeWithText("応援通知").performClick()
        compose.waitUntilText("静音時間")
        capture("08_notification_settings")
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

        // 集計結果の検証（Room経由の結合確認）
        runBlocking {
            val snap = app.container.repository.loadSnapshot()
            val calc = com.harugon.manalog.domain.logic.StatsCalculator(snap.toStatsInput(System.currentTimeMillis()))
            val streak = calc.streak()
            assertTrue("連続記録が計算されていること", streak.longest >= 5)
            assertEquals(360L, calc.day(calc.today).totalSeconds)
        }

        // ダークモード
        RuntimeEnvironment.setQualifiers("+night")
        scenario.recreate()
        compose.onNodeWithText("ホーム").performClick()
        compose.waitUntilText("連続達成")
        capture("09_home_dark")
        compose.onNodeWithText("カレンダー").performClick()
        compose.waitUntilText("凡例")
        capture("10_calendar_dark")
        scenario.close()
    }

    /** ランチャーアイコン（円形・角丸マスク）、テーマアイコン、通知アイコンを描画して保存 */
    private fun renderIcons(app: ManaLogApp) {
        val size = 432
        val out = Bitmap.createBitmap(size * 4, size, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        canvas.drawColor(android.graphics.Color.rgb(230, 230, 230))
        val adaptive = app.getDrawable(com.harugon.manalog.R.mipmap.ic_launcher) as android.graphics.drawable.AdaptiveIconDrawable
        fun drawMasked(x: Int, clip: android.graphics.Path, layer: android.graphics.drawable.Drawable, bg: Int?) {
            canvas.save()
            canvas.translate(x.toFloat(), 0f)
            canvas.clipPath(clip)
            if (bg != null) canvas.drawColor(bg)
            // 108dp中72dpが可視領域：レイヤーを1.5倍に拡大して中央に配置
            val extra = size / 4
            layer.setBounds(-extra, -extra, size + extra, size + extra)
            layer.draw(canvas)
            canvas.restore()
        }
        val circle = android.graphics.Path().apply { addCircle(size / 2f, size / 2f, size / 2f - 8, android.graphics.Path.Direction.CW) }
        val squircle = android.graphics.Path().apply {
            addRoundRect(8f, 8f, size - 8f, size - 8f, size * 0.22f, size * 0.22f, android.graphics.Path.Direction.CW)
        }
        drawMasked(0, circle, adaptive.background, null)
        drawMasked(0, circle, adaptive.foreground, null)
        drawMasked(size, squircle, adaptive.background, null)
        drawMasked(size, squircle, adaptive.foreground, null)
        adaptive.monochrome?.let { mono ->
            mono.setTint(android.graphics.Color.rgb(20, 60, 40))
            drawMasked(size * 2, circle, mono, android.graphics.Color.rgb(200, 235, 215))
        }
        app.getDrawable(com.harugon.manalog.R.drawable.ic_stat_manalog)!!.apply {
            setTint(android.graphics.Color.rgb(39, 134, 93))
            setBounds(size * 3 + 96, 96, size * 4 - 96, size - 96)
            draw(canvas)
        }
        File(outDir, "00_icons.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private suspend fun seed(app: ManaLogApp, now: Long) {
        val c = app.container
        val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val setupDate = today.minusDays(20)
        val setupAt = setupDate.atStartOfDay(zone).toInstant().toEpochMilli()
        c.settingsRepository.setConsent(setupAt)
        c.repository.setTrackedApps(
            mapOf("com.ichi2.anki" to "AnkiDroid", "com.duolingo" to "Duolingo", "jp.example.reader" to "電子書籍リーダー"),
            setupAt,
        )
        c.repository.setGoal(10, setupDate, setupAt)
        c.settingsRepository.completeOnboarding(setupAt)

        val dao = c.database.usageSessionDao()
        fun at(d: LocalDate, h: Int, m: Int) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
        // 学習パターン：minutes[i] = 何日前か → (アプリ, 開始時, 分)
        val plan = mapOf(
            20 to listOf(Triple("com.ichi2.anki", 20, 12)),
            19 to listOf(Triple("com.duolingo", 7, 5), Triple("com.ichi2.anki", 21, 8)),
            18 to listOf(Triple("com.ichi2.anki", 20, 15)),
            17 to listOf(Triple("com.duolingo", 12, 4)),
            15 to listOf(Triple("jp.example.reader", 22, 30)),
            14 to listOf(Triple("com.ichi2.anki", 20, 11)),
            13 to listOf(Triple("com.duolingo", 8, 6), Triple("com.ichi2.anki", 20, 9)),
            12 to listOf(Triple("com.ichi2.anki", 19, 14)),
            11 to listOf(Triple("jp.example.reader", 21, 25)),
            9 to listOf(Triple("com.ichi2.anki", 20, 3)),
            8 to listOf(Triple("com.ichi2.anki", 20, 18)),
            7 to listOf(Triple("com.duolingo", 7, 12)),
            6 to listOf(Triple("com.ichi2.anki", 21, 10), Triple("jp.example.reader", 22, 20)),
            5 to listOf(Triple("com.ichi2.anki", 20, 16)),
            4 to listOf(Triple("com.duolingo", 12, 11)),
            3 to listOf(Triple("com.ichi2.anki", 20, 13)),
            2 to listOf(Triple("com.ichi2.anki", 19, 22)),
            1 to listOf(Triple("com.duolingo", 7, 9), Triple("com.ichi2.anki", 20, 4)),
        )
        plan.forEach { (ago, list) ->
            val d = today.minusDays(ago.toLong())
            list.forEach { (pkg, h, m) ->
                val s = at(d, h, 0)
                dao.insert(UsageSessionEntity(packageName = pkg, startAt = s, endAt = s + m * 60_000L, quality = "CLOSED", sourceEventKey = "$pkg@$s", updatedAt = now))
            }
        }
        // 今日：計測済み6分
        val todayStart = (now - 30 * 60_000L).coerceAtLeast(today.atStartOfDay(zone).toInstant().toEpochMilli())
        dao.insert(
            UsageSessionEntity(packageName = "com.ichi2.anki", startAt = todayStart, endAt = todayStart + 6 * 60_000L, quality = "CLOSED", sourceEventKey = "today@$todayStart", updatedAt = now)
        )
        // 16日前の手動記録
        val d16 = today.minusDays(16)
        c.repository.saveManual(null, at(d16, 21, 0), at(d16, 21, 20), "単語帳 50語", now)
        // 10日前は権限が外れて未計測
        val gapStart = today.minusDays(10).atStartOfDay(zone).toInstant().toEpochMilli()
        val gapEnd = today.minusDays(9).atStartOfDay(zone).toInstant().toEpochMilli()
        c.repository.addCoverage(TimeInterval(setupAt, gapStart), clipEnd = now)
        c.repository.addCoverage(TimeInterval(gapEnd, now), clipEnd = now)
    }

    private fun ComposeTestRule.waitUntilText(text: String) {
        waitUntil(timeoutMillis = 15_000) {
            onAllNodes(androidx.compose.ui.test.hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        waitForIdle()
    }

    private lateinit var scenario: ActivityScenario<MainActivity>

    private fun capture(name: String) {
        compose.waitForIdle()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500))
        compose.waitForIdle()
        scenario.onActivity { activity ->
            val bmp = activity.window.decorView.rootView.drawToBitmap()
            File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
