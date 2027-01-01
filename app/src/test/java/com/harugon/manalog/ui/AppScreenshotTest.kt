package com.harugon.manalog.ui

import android.graphics.Bitmap
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.core.view.drawToBitmap
import androidx.test.core.app.ActivityScenario
import com.harugon.manalog.MainActivity
import com.harugon.manalog.ManaLogApp
import com.harugon.manalog.data.local.UsageSessionEntity
import com.harugon.manalog.domain.logic.TimeInterval
import com.harugon.manalog.ui.mascot.TomoshibiPose
import com.harugon.manalog.ui.mascot.still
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
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi", application = ManaLogApp::class)
class AppScreenshotTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val zone = ZoneId.of("Asia/Tokyo")
    private val outDir = File(System.getProperty("manalog.screenshotDir") ?: "build/screenshots").apply { mkdirs() }

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(
            RuntimeEnvironment.getApplication(),
            androidx.work.Configuration.Builder().setExecutor(androidx.work.testing.SynchronousExecutor()).build(),
        )
    }

    @Test
    fun onboardingAndMainScreens() {
        val app = RuntimeEnvironment.getApplication() as ManaLogApp
        // DataStore は同じプロセス内で共有されるため、先に動いたテストの設定を消してから始める
        runBlocking(kotlinx.coroutines.Dispatchers.IO) { app.container.repository.resetAll() }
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
        // 「今日やること」のボタンは1つ。手動の記録は、その下の小さなボタンから
        compose.onNodeWithText("AnkiDroidでつづける").performScrollTo()
        compose.onNodeWithText("手動で記録").performScrollTo().performClick()
        compose.waitUntilText("キャンセル")
        compose.onNodeWithText("キャンセル").performClick()
        compose.waitForIdle()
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
        compose.waitUntilText("今週のふりかえり")
        capture("06_analytics")
        compose.onNodeWithText("＝目標達成").performScrollTo()
        capture("52_analytics_heatmap")
        // 7日間のグラフを1週間さかのぼる
        compose.onNode(hasContentDescription("前の7日間")).performScrollTo().performClick()
        compose.waitUntilText("1週前の7日間")

        compose.onNodeWithText("設定").performClick()
        compose.waitUntilText("計測状態")
        capture("07_settings")

        // アプリアイコンの選択（最長8日なので「サンライズ（7日）」まで解放）
        compose.onNodeWithText("アプリアイコン").performScrollTo().performClick()
        compose.waitUntilText("アプリを閉じたときに切り替わります")
        captureWithDialog("17_icon_picker")
        compose.onNode(hasContentDescription("ゴールドのアイコン", substring = true)).performClick() // 未解放なので選べない
        assertEquals(null, runBlocking { app.container.settingsRepository.current().pendingIcon })
        compose.onNode(hasContentDescription("サンライズのアイコン", substring = true)).performClick()
        compose.waitForIdle()
        assertEquals("SUNRISE", runBlocking { app.container.settingsRepository.current().pendingIcon })
        // アプリが裏に回ったときの切り替え
        runBlocking { app.applyPendingIcon() }
        assertEquals(com.harugon.manalog.launcher.AppIconVariant.SUNRISE, app.container.appIconManager.current())
        val pm = app.packageManager
        assertEquals(
            android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            pm.getComponentEnabledSetting(android.content.ComponentName(app, "com.harugon.manalog.launcher.IconDefault")),
        )
        // 標準に戻す
        runBlocking {
            app.container.settingsRepository.setPendingIcon("DEFAULT")
            app.applyPendingIcon()
        }
        assertEquals(com.harugon.manalog.launcher.AppIconVariant.DEFAULT, app.container.appIconManager.current())

        // 学習グループ
        compose.onNodeWithText("学習グループ").performScrollTo().performClick()
        compose.waitUntilText("1日の達成条件")
        capture("18_groups")
        compose.onNodeWithText("英語").performClick()
        compose.waitUntilText("グループを編集")
        capture("19_group_edit")
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntilText("1日の達成条件")
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntilText("計測状態")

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

        // 学習セッション（Live Update：ProgressStyle の昇格通知）
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        runBlocking { assertTrue("学習セッションを開始できること", app.container.liveSession.start("com.ichi2.anki")) }
        val nm = app.getSystemService(android.app.NotificationManager::class.java)
        val live = org.robolectric.Shadows.shadowOf(nm).getNotification(com.harugon.manalog.notification.LiveSessionNotifier.ID_LIVE)
        assertTrue("Live Update が投稿されること", live != null)
        assertEquals("android.app.Notification\$ProgressStyle", live.extras.getString(android.app.Notification.EXTRA_TEMPLATE))
        assertTrue(live.isRequestPromotedOngoing)
        assertTrue(live.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0)
        assertTrue(live.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString().startsWith("学習中"))
        renderNotification(app, live, "11_live_update")
        runBlocking { app.container.liveSession.stop() }
        assertTrue(org.robolectric.Shadows.shadowOf(nm).getNotification(com.harugon.manalog.notification.LiveSessionNotifier.ID_LIVE) == null)

        // ホーム画面ウィジェット
        renderWidgets(app)

        // ダークモード
        RuntimeEnvironment.setQualifiers("+night")
        scenario.recreate()
        compose.onNodeWithText("ホーム").performClick()
        compose.waitUntilText("連続達成")
        compose.onNode(hasContentDescription("ともしび：", substring = true)).performScrollTo()
        capture("09_home_dark")
        compose.onNodeWithText("カレンダー").performClick()
        compose.waitUntilText("凡例")
        capture("10_calendar_dark")

        // 目標達成 → ともしびのお祝い（ジャンプ＋紙吹雪）
        RuntimeEnvironment.setQualifiers("+notnight")
        scenario.recreate()
        compose.onNodeWithText("ホーム").performClick()
        compose.waitUntilText("連続達成")
        runBlocking {
            val now = System.currentTimeMillis()
            app.container.repository.saveManual(null, now - 5 * 60_000L, now - 60_000L, "単語", now)
        }
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasContentDescription("今日の目標達成", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasContentDescription("ともしび：", substring = true)).performScrollTo()
        compose.waitForIdle()
        capture("15_home_done")

        // 勉強タイマー（教科ごと）
        compose.onNodeWithText("タイマー").performClick()
        compose.waitUntilText("今日の教科別")
        capture("40_timer")
        val englishId = runBlocking { app.container.repository.loadGroups().first { it.name == "英語" }.id }
        runBlocking {
            // 12分前に「英語」でポモドーロを始めた状態
            app.container.studyTimer.start(com.harugon.manalog.domain.logic.TimerMode.POMODORO, englishId, System.currentTimeMillis() - 12 * 60_000L)
        }
        compose.waitUntilDesc("集中 1回目")
        capture("41_timer_running")
        val timerNotification = org.robolectric.Shadows.shadowOf(nm).getNotification(com.harugon.manalog.notification.StudyTimerNotifier.ID_RUNNING)
        assertTrue("タイマーの Live Update が投稿されること", timerNotification != null)
        assertEquals("android.app.Notification\$MetricStyle", timerNotification.extras.getString(android.app.Notification.EXTRA_TEMPLATE))
        assertTrue(timerNotification.isRequestPromotedOngoing)
        assertEquals("集中中", timerNotification.extras.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT).toString())
        val alarms = org.robolectric.Shadows.shadowOf(app.getSystemService(android.app.AlarmManager::class.java))
        assertTrue("集中の終わりにアラームを予約すること", alarms.scheduledAlarms.isNotEmpty())
        renderNotification(app, timerNotification, "42_timer_live_update")
        // ホームにも動いているタイマーを表示
        compose.onNodeWithText("ホーム").performClick()
        compose.waitUntilDesc("勉強タイマー、英語、集中中")
        compose.onNode(hasContentDescription("勉強タイマー、英語、集中中", substring = true)).performScrollTo()
        capture("43_home_timer")
        compose.onNodeWithText("タイマー").performClick()
        compose.waitUntilDesc("集中 1回目")
        // 終了 → 教科と内容を確認して記録
        compose.onNodeWithText("終了").performClick()
        compose.waitUntilText("おつかれさまでした")
        captureWithDialog("44_timer_finish")
        compose.onNodeWithText("記録する").performClick()
        // 記録できたら「できた！」画面（今日の目標はもう達成しているので、連続日数はそのまま）
        compose.waitUntil(15_000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            compose.onAllNodes(hasContentDescription("できた！", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitUntilDesc("日連続達成")
        capture("54_record_done")
        compose.onNodeWithText("とじる").performClick()
        compose.waitUntilText("今日の教科別")
        assertEquals("閉じたら「できた！」画面が残らないこと", 0, compose.onAllNodes(hasContentDescription("できた！", substring = true)).fetchSemanticsNodes().size)
        compose.waitUntil(15_000) { runBlocking { app.container.settingsRepository.currentTimer() == null } }
        compose.waitForIdle()
        runBlocking {
            assertEquals("記録後はタイマーが終わっていること", null, app.container.settingsRepository.currentTimer())
            val recorded = app.container.repository.loadSnapshot().manual.filter { it.fromTimer }
            assertEquals(1, recorded.size)
            assertEquals(englishId, recorded[0].groupId)
            assertTrue("集中した約12分が記録されること", (recorded[0].end - recorded[0].start) in 11 * 60_000L..15 * 60_000L)
        }
        // 動作中の通知が消えること（処理は非同期なので、消えるまで待つ）
        compose.waitUntil(15_000) {
            org.robolectric.Shadows.shadowOf(nm).getNotification(com.harugon.manalog.notification.StudyTimerNotifier.ID_RUNNING) == null
        }
        capture("45_timer_after")

        // キャラクターの表情一覧
        scenario.onActivity { activity ->
            activity.setContent {
                com.harugon.manalog.ui.theme.ManaLogTheme {
                    androidx.compose.material3.Surface {
                        androidx.compose.foundation.layout.Column {
                        androidx.compose.foundation.layout.Row(
                            androidx.compose.ui.Modifier.padding(16.dp),
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                        ) {
                            listOf(
                                com.harugon.manalog.domain.logic.MascotMood.IDLE to "ふだん",
                                com.harugon.manalog.domain.logic.MascotMood.CHEER to "応援",
                                com.harugon.manalog.domain.logic.MascotMood.CELEBRATE to "お祝い",
                                com.harugon.manalog.domain.logic.MascotMood.SLEEPY to "おやすみ",
                            ).forEach { (mood, label) ->
                                androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                                    com.harugon.manalog.ui.mascot.Tomoshibi(mood, celebrateKey = 0, size = 84.dp)
                                    androidx.compose.material3.Text(label)
                                }
                            }
                        }
                        // お祝い（ジャンプ＋紙吹雪）
                        androidx.compose.foundation.layout.Box(
                            androidx.compose.ui.Modifier.fillMaxWidth().height(220.dp),
                            contentAlignment = androidx.compose.ui.Alignment.Center,
                        ) {
                            com.harugon.manalog.ui.mascot.ConfettiOverlay(trigger = 7, previewElapsedMillis = 520)
                            com.harugon.manalog.ui.mascot.Tomoshibi(
                                com.harugon.manalog.domain.logic.MascotMood.CELEBRATE, celebrateKey = 0, size = 120.dp,
                                previewPose = TomoshibiPose.still(com.harugon.manalog.domain.logic.MascotMood.CELEBRATE)
                                    .copy(lift = 44f, stretch = 1.06f, reach = 0.35f, armLeft = 60f, armRight = 60f),
                            )
                        }
                        }
                    }
                }
            }
        }
        compose.waitUntilText("おやすみ")
        captureRegion("16_mascot_moods", heightDp = 380)

        // タブレット（横向き）：ナビゲーションレールに切り替わる
        RuntimeEnvironment.setQualifiers("+w1280dp-h800dp-land-notnight")
        scenario.recreate()
        compose.onNodeWithText("ホーム").performClick()
        compose.waitUntilText("連続達成")
        capture("14_tablet_home")
        scenario.close()
    }

    /** ダイアログ（別ウィンドウ）を画面に重ねて保存 */
    private fun captureWithDialog(name: String) {
        compose.waitForIdle()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300))
        scenario.onActivity { activity ->
            val base = activity.window.decorView.rootView.drawToBitmap()
            val global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)
            val views = global.javaClass.getDeclaredField("mViews").apply { isAccessible = true }.get(global) as List<*>
            val canvas = android.graphics.Canvas(base)
            views.filterIsInstance<android.view.View>().filter { it !== activity.window.decorView && it.width > 0 }.forEach { v ->
                canvas.drawColor(android.graphics.Color.argb(110, 0, 0, 0))
                val loc = IntArray(2).also { v.getLocationOnScreen(it) }
                val bmp = v.drawToBitmap()
                val left = if (loc[0] > 0) loc[0] else (base.width - bmp.width) / 2
                val top = if (loc[1] > 0) loc[1] else (base.height - bmp.height) / 2
                canvas.drawBitmap(bmp, left.toFloat(), top.toFloat(), null)
            }
            save(base, name)
        }
    }

    private fun captureRegion(name: String, heightDp: Int) {
        compose.waitForIdle()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300))
        scenario.onActivity { activity ->
            val full = activity.window.decorView.rootView.drawToBitmap()
            val top = activity.window.decorView.rootWindowInsets?.getInsets(android.view.WindowInsets.Type.statusBars())?.top ?: 0
            val h = (heightDp * activity.resources.displayMetrics.density).toInt()
            save(Bitmap.createBitmap(full, 0, top, full.width, minOf(h, full.height - top)), name)
        }
    }

    private fun drawView(view: android.view.View, wPx: Int, hPx: Int): Bitmap {
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(wPx, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(hPx, android.view.View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, wPx, hPx)
        val bmp = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.rgb(205, 222, 214))
        view.draw(android.graphics.Canvas(bmp))
        return bmp
    }

    private fun save(bmp: Bitmap, name: String) {
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** 通知の展開表示を描画（フレームワークのテンプレートを使用） */
    private fun renderNotification(app: ManaLogApp, n: android.app.Notification, name: String) {
        runCatching {
            val rv = android.app.Notification.Builder.recoverBuilder(app, n).createBigContentView()
                ?: android.app.Notification.Builder.recoverBuilder(app, n).createContentView()
            val parent = android.widget.FrameLayout(app)
            val view = rv.apply(app, parent)
            val d = app.resources.displayMetrics.density
            val width = (380 * d).toInt()
            view.measure(android.view.View.MeasureSpec.makeMeasureSpec(width, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.UNSPECIFIED)
            save(drawView(view, width, view.measuredHeight), name)
        }.onFailure { println("通知の描画をスキップ: $it") }
    }

    private fun renderWidgets(app: ManaLogApp) {
        val snapshot = runBlocking { app.container.repository.loadSnapshot() }
        val data = com.harugon.manalog.widget.WidgetData.from(snapshot, System.currentTimeMillis())
        val d = app.resources.displayMetrics.density
        val parent = android.widget.FrameLayout(app)
        val mascot = com.harugon.manalog.widget.WidgetMascot.render(data.level, data.look)
        val tall = com.harugon.manalog.widget.WidgetUpdater.tall(app, data, mascot).apply(app, parent)
        val medium = com.harugon.manalog.widget.WidgetUpdater.medium(app, data, mascot).apply(app, parent)
        val small = com.harugon.manalog.widget.WidgetUpdater.small(app, data, mascot).apply(app, parent)
        val m = drawView(medium, (300 * d).toInt(), (130 * d).toInt())
        val sm = drawView(small, (180 * d).toInt(), (64 * d).toInt())
        val tl = drawView(tall, (160 * d).toInt(), (160 * d).toInt())
        val out = Bitmap.createBitmap(m.width + sm.width + tl.width + (48 * d).toInt(), tl.height, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        c.drawColor(android.graphics.Color.rgb(205, 222, 214))
        c.drawBitmap(m, 0f, 0f, null)
        c.drawBitmap(sm, m.width + 24 * d, 0f, null)
        c.drawBitmap(tl, m.width + sm.width + 48 * d, 0f, null)
        save(out, "12_widget")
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

        // 代替アイコン（円形マスク）
        val variants = listOf(
            com.harugon.manalog.R.mipmap.ic_launcher, com.harugon.manalog.R.mipmap.ic_launcher_night,
            com.harugon.manalog.R.mipmap.ic_launcher_sunrise, com.harugon.manalog.R.mipmap.ic_launcher_gold,
            com.harugon.manalog.R.mipmap.ic_launcher_legend,
        )
        val sheet = Bitmap.createBitmap(size * variants.size, size, Bitmap.Config.ARGB_8888)
        val c2 = android.graphics.Canvas(sheet)
        c2.drawColor(android.graphics.Color.rgb(230, 230, 230))
        variants.forEachIndexed { i, res ->
            val d = app.getDrawable(res) as android.graphics.drawable.AdaptiveIconDrawable
            c2.save()
            c2.translate((i * size).toFloat(), 0f)
            c2.clipPath(circle)
            val extra = size / 4
            d.background.setBounds(-extra, -extra, size + extra, size + extra); d.background.draw(c2)
            d.foreground.setBounds(-extra, -extra, size + extra, size + extra); d.foreground.draw(c2)
            c2.restore()
        }
        File(outDir, "00_icon_variants.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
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
        c.repository.saveGroup(null, "英語", "blue", 8, setOf("com.duolingo", "com.ichi2.anki"), setupDate, setupAt)
        c.repository.saveGroup(null, "読書", "purple", 15, setOf("jp.example.reader"), setupDate, setupAt)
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

    private fun ComposeTestRule.waitUntilDesc(text: String) {
        waitUntil(timeoutMillis = 15_000) {
            onAllNodes(hasContentDescription(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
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
