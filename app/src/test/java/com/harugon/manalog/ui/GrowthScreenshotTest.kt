package com.harugon.manalog.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.drawToBitmap
import androidx.test.core.app.ActivityScenario
import com.harugon.manalog.MainActivity
import com.harugon.manalog.ManaLogApp
import com.harugon.manalog.data.local.UsageSessionEntity
import com.harugon.manalog.domain.logic.GrowthCalculator
import com.harugon.manalog.domain.logic.GrowthTable
import com.harugon.manalog.domain.logic.MascotHabit
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.logic.TimeInterval
import com.harugon.manalog.domain.model.GrowthReward
import com.harugon.manalog.ui.forest.ForestRenderer
import com.harugon.manalog.ui.forest.ForestScene
import com.harugon.manalog.ui.forest.Season
import com.harugon.manalog.ui.forest.TimeOfDay
import com.harugon.manalog.ui.forest.drawItemIcon
import com.harugon.manalog.ui.mascot.TomoshibiMotion
import com.harugon.manalog.ui.mascot.TouchActs
import com.harugon.manalog.ui.mascot.drawTomoshibi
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.util.TimeZone

/**
 * ともしび育成・学習の森（F20）の描画確認と結合確認。出力先: app/build/screenshots
 * - 10段階のともしび、10段階の森、時間帯・季節の演出、アイテムのアイコン
 * - 既存ユーザーの初回案内、学習の森、図鑑、成長演出、設定、ウィジェット
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi", application = ManaLogApp::class)
class GrowthScreenshotTest {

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

    // ---------- 絵の一覧 ----------

    /** ともしびの動きのコマ送り。上から、タップ・くすぐり・お祝い・歩く */
    @Test
    fun motionSheet() {
        val step = 160
        val columns = 10
        val rows = listOf<Triple<MascotMood, Float, (TomoshibiMotion) -> Unit>>(
            Triple(MascotMood.IDLE, 0.06f) { it.poke() },
            Triple(MascotMood.CHEER, 0.08f) { it.tickle() },
            Triple(MascotMood.CELEBRATE, 0.11f) { it.celebrate() },
            Triple(MascotMood.IDLE, 0.09f) { it.walk = 1f },
        )
        motionSheet("53_tomoshibi_motion", step, columns, rows)
    }

    /** 過ごし方（本・ノート・お茶・うとうと・ハイタッチ待ち）と、さわられたときのコマ送り */
    @Test
    fun habitAndTouchSheets() {
        fun living(habit: MascotHabit): (TomoshibiMotion) -> Unit = { it.habit = habit }
        motionSheet(
            "54_tomoshibi_habits", 200, 9,
            listOf(
                Triple(MascotMood.IDLE, 1.2f, living(MascotHabit.READ)),
                Triple(MascotMood.IDLE, 1.0f, living(MascotHabit.WRITE)),
                Triple(MascotMood.IDLE, 0.9f, living(MascotHabit.TEA)),
                Triple(MascotMood.IDLE, 0.85f, living(MascotHabit.DOZE)),
                Triple(MascotMood.IDLE, 0.2f, living(MascotHabit.OFFER)),
                Triple(MascotMood.IDLE, 0.5f) { it.wake() },
            ),
        )
        motionSheet(
            "55_tomoshibi_touch", 200, 9,
            listOf(
                Triple(MascotMood.IDLE, 0.3f) { m -> repeat(4) { m.pet(1f); m.advance(0.1f) } },
                Triple(MascotMood.IDLE, 0.05f) { it.press() },
                Triple(MascotMood.IDLE, 0.09f) { it.grab(0f, 80f); it.drag(30f, 130f) },
                Triple(MascotMood.IDLE, 0.09f) { m -> m.grab(0f, 80f); m.drag(30f, 140f); repeat(6) { m.advance(0.1f) }; m.drop() },
                Triple(MascotMood.IDLE, 0.13f) { it.flick(1f) },
                Triple(MascotMood.IDLE, 0.09f) { it.highFive(1f) },
                Triple(MascotMood.IDLE, 0.14f) { it.play(TouchActs.TICKLE_BELLY) },
                Triple(MascotMood.IDLE, 0.16f) { it.arrive() },
                Triple(MascotMood.IDLE, 0.2f) { it.calm = false; it.radiance = 1f; it.watch(1f, 1f) },
            ),
            // 描画範囲の外へ出る動きが見えるように、小さめに描く
            margin = 0.17f,
        )
    }

    private fun motionSheet(name: String, step: Int, columns: Int, rows: List<Triple<MascotMood, Float, (TomoshibiMotion) -> Unit>>, margin: Float = 0f) {
        val motions = Bitmap.createBitmap(step * columns, (step + 40) * rows.size, Bitmap.Config.ARGB_8888)
        val motionCanvas = androidx.compose.ui.graphics.Canvas(motions.asImageBitmap())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, motionCanvas, Size(motions.width.toFloat(), motions.height.toFloat())) {
            drawRect(androidx.compose.ui.graphics.Color(0xFFFFFBF2))
            rows.forEachIndexed { row, (mood, interval, start) ->
                val motion = TomoshibiMotion(mood, seed = 3).apply { calm = true }
                repeat(60) { motion.advance(1f / 60f) }
                start(motion)
                repeat(columns) { col ->
                    val left = (col + margin) * step
                    val top = (row * (step + 40) + 40).toFloat() + 2 * margin * step
                    val side = step * (1 - 2 * margin)
                    inset(left, top, size.width - left - side, size.height - top - side) { drawTomoshibi(motion.pose) }
                    // 1回に進められるのは0.1秒まで
                    var rest = interval
                    while (rest > 0f) {
                        motion.advance(rest.coerceAtMost(0.05f))
                        rest -= 0.05f
                    }
                }
            }
        }
        save(motions, name)
    }

    @Test
    fun artSheets() {
        // ともしび Lv.1〜10
        val cell = 300
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 34f; color = 0xFF3A2410.toInt(); textAlign = Paint.Align.CENTER }
        val levels = Bitmap.createBitmap(cell * 5, (cell + 60) * 2, Bitmap.Config.ARGB_8888)
        Canvas(levels).apply {
            drawColor(0xFFFFFBF2.toInt())
            GrowthTable.LEVELS.forEachIndexed { i, l ->
                val x = (i % 5) * cell
                val y = (i / 5) * (cell + 60)
                drawBitmap(ForestRenderer.renderMascot(l.level, MascotMood.CHEER, cell), x.toFloat(), y.toFloat(), null)
                drawText("Lv.${l.level} ${l.title}", x + cell / 2f, y + cell + 40f, label)
            }
        }
        save(levels, "20_tomoshibi_levels")

        // 森 Lv.1〜10（昼）
        val w = 480
        val h = 300
        fun sheet(name: String, scenes: List<Pair<String, ForestScene>>, cols: Int) {
            val rows = (scenes.size + cols - 1) / cols
            val out = Bitmap.createBitmap(w * cols, (h + 56) * rows, Bitmap.Config.ARGB_8888)
            Canvas(out).apply {
                drawColor(0xFFFFFBF2.toInt())
                scenes.forEachIndexed { i, (title, scene) ->
                    val x = (i % cols) * w
                    val y = (i / cols) * (h + 56)
                    drawBitmap(ForestRenderer.render(scene, level = scene.stage, width = w - 8, height = h - 8, mascotX = 0.5f), x + 4f, y + 4f, null)
                    drawText(title, x + w / 2f, y + h + 38f, label)
                }
            }
            save(out, name)
        }
        val all = GrowthTable.ALL_ITEMS.map { it.id }.toSet()
        sheet(
            "21_forest_stages",
            GrowthTable.STAGES.map { st ->
                val items = GrowthCalculator.stateOf(GrowthTable.level(st.level).requiredExp * 60_000L, longestStreak = 0).unlockedIds
                "Lv.${st.level} ${st.name}" to ForestScene(stage = st.level, items = items)
            },
            cols = 2,
        )
        sheet("22_forest_time_of_day", TimeOfDay.entries.map { t -> t.label to ForestScene(stage = 10, items = all, timeOfDay = t) }, cols = 2)
        sheet("23_forest_seasons", Season.entries.map { s -> s.label to ForestScene(stage = 8, items = all, season = s) }, cols = 2)

        // アイテムのアイコン（解放済み／未解放のシルエット）
        val icon = 200
        val items = GrowthTable.ALL_ITEMS
        val cols = 7
        val rows = (items.size + cols - 1) / cols
        val iconSheet = androidx.compose.ui.graphics.ImageBitmap(icon * cols, (icon + 50) * rows * 2)
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
            androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr,
            androidx.compose.ui.graphics.Canvas(iconSheet), androidx.compose.ui.geometry.Size(iconSheet.width.toFloat(), iconSheet.height.toFloat()),
        ) {
            drawRect(androidx.compose.ui.graphics.Color(0xFFFFFBF2))
            items.forEachIndexed { i, item ->
                listOf(false, true).forEachIndexed { pass, locked ->
                    val x = (i % cols) * icon.toFloat()
                    val y = ((i / cols) + pass * rows) * (icon + 50f)
                    translate(x + 20f, y + 20f) {
                        inset(0f, 0f, size.width - (icon - 40f), size.height - (icon - 40f)) {
                            drawItemIcon(item.id, if (locked) androidx.compose.ui.graphics.Color(0xFFC9C6BE) else null)
                        }
                    }
                }
            }
        }
        val iconBmp = iconSheet.asAndroidBitmapCompat()
        Canvas(iconBmp).apply {
            val small = Paint(label).apply { textSize = 24f }
            items.forEachIndexed { i, item ->
                val x = (i % cols) * icon + icon / 2f
                drawText(item.name, x, (i / cols) * (icon + 50f) + icon + 30f, small)
            }
        }
        save(iconBmp, "24_item_icons")
    }

    private fun androidx.compose.ui.graphics.ImageBitmap.asAndroidBitmapCompat(): Bitmap =
        asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, true)

    // ---------- 画面 ----------

    @Test
    fun forestScreensAndMigration() {
        val app = RuntimeEnvironment.getApplication() as ManaLogApp
        // 同じプロセスで先に動いたテストの設定が残っていても、初期状態から始める
        runBlocking(kotlinx.coroutines.Dispatchers.IO) { app.container.repository.resetAll() }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitUntilText("学習の習慣化をサポートします")

        // 既存ユーザー：40日連続で80分ずつ学習（3,200分 → Lv.7、最長40日）
        val now = System.currentTimeMillis()
        runBlocking { seed(app, now) }

        // G16：アップデート時に過去の学習時間から自動算出し、初回はまとめて案内する（通知は出さない）
        compose.waitUntilText("ともしびの森へようこそ")
        captureWithDialog("25_growth_intro")
        val snap = runBlocking { app.container.repository.loadSnapshot() }
        val growth = GrowthCalculator.compute(snap.toStatsInput(System.currentTimeMillis()))
        assertEquals(7, growth.level.level)
        assertEquals(40, growth.longestStreak)
        assertTrue("streak_lantern" in growth.unlockedIds)
        compose.onNodeWithText("とじる").performClick()
        compose.waitForIdle()
        val prefs = runBlocking { app.container.settingsRepository.current().growth }
        assertTrue(prefs.introduced)
        assertTrue(prefs.seenRewardIds.containsAll(GrowthCalculator.reachedRewards(growth).map { it.id }))
        assertEquals(0, compose.onAllNodes(hasText("ともしびの森へようこそ")).fetchSemanticsNodes().size)

        compose.waitUntilText("森を見に行く")
        capture("26_home_growth")

        // 折りたたみ
        compose.onNodeWithContentDescription("学習の森のプレビューを折りたたむ").performClick()
        compose.waitUntilText("連続達成")
        capture("27_home_growth_collapsed")
        assertTrue(runBlocking { app.container.settingsRepository.current().growth.homeCollapsed })
        compose.onNodeWithContentDescription("学習の森のプレビューを開く").performClick()

        // 学習の森
        compose.onNodeWithText("森を見に行く").performScrollTo().performClick()
        compose.waitUntilText("次に解放される風景")
        capture("28_forest")
        compose.onNodeWithText("アイテム収集").performScrollTo()
        capture("29_forest_scrolled")

        // アイテム図鑑
        compose.onNodeWithText("アイテム図鑑を見る").performScrollTo().performClick()
        compose.waitUntilText("集めたアイテム")
        capture("30_collection")
        compose.onNode(hasContentDescription("四つ葉のクローバー、解放済み")).performClick()
        compose.waitUntilText("一週間の記念")
        captureWithDialog("31_collection_item")
        compose.onNodeWithText("とじる").performClick()
        val locked = hasContentDescription("未解放のアイテム、最長 50日連続で達成で解放")
        compose.onNode(androidx.compose.ui.test.hasScrollToNodeAction()).performScrollToNode(locked)
        compose.onNode(locked).performClick()
        compose.waitUntilText("まだ見つかっていないアイテム")
        captureWithDialog("32_collection_locked")
        compose.onNodeWithText("とじる").performClick()
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntilText("次に解放される風景")

        // 成長演出：Lv.7 の報酬を未確認に戻して再現（複数の報酬をまとめて表示）
        runBlocking {
            app.container.settingsRepository.resetGrowthProgress()
            app.container.settingsRepository.markRewardsSeen((2..6).map { GrowthReward.levelRewardId(it) }.toSet() + "item:streak_flower" + "item:streak_clover")
        }
        compose.waitUntilText("レベルアップ！")
        captureWithDialog("33_level_up")
        compose.onNodeWithText("とじる").performClick()
        // 確認済みの保存（DataStore）は非同期なので、演出が閉じるまで待つ
        compose.waitUntil(15_000) { compose.onAllNodes(hasText("レベルアップ！")).fetchSemanticsNodes().isEmpty() }
        compose.waitForIdle()
        // G22：確認済みの演出は繰り返さない（閉じたあとに再び出てこない）
        assertEquals(0, compose.onAllNodes(hasText("レベルアップ！")).fetchSemanticsNodes().size)
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

        // 設定
        compose.onNodeWithText("設定").performClick()
        compose.onNodeWithText("ともしびと学習の森").performScrollTo()
        compose.onNodeWithText("季節演出").performScrollTo()
        capture("34_settings_growth")
        // 育成表示をオフにしても記録は維持
        compose.onNodeWithText("ホームに育成カードを表示").performClick()
        compose.waitForIdle()
        assertFalse(runBlocking { app.container.settingsRepository.current().growth.homeVisible })

        // 学習リズム：毎晩20時に勉強してきた記録から「いつもの時間」を割り出し、通知設定に表示する
        compose.onNodeWithText("応援通知").performScrollTo().performClick()
        compose.waitUntilText("いつもの時間に知らせる")
        compose.waitUntilText("毎日20:00ごろに勉強を始めることが多いようです")
        compose.onNodeWithText("いつもの時間に知らせる").performScrollTo()
        capture("51_notification_rhythm")
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntilText("ともしびと学習の森")

        compose.onNodeWithText("ホーム").performClick()
        compose.waitUntilText("連続達成")
        assertEquals(0, compose.onAllNodes(hasText("森を見に行く")).fetchSemanticsNodes().size)
        runBlocking { app.container.settingsRepository.setGrowthHomeVisible(true) }

        // ダークモードの学習の森
        RuntimeEnvironment.setQualifiers("+night")
        scenario.recreate()
        compose.waitUntilText("森を見に行く")
        compose.onNodeWithText("森を見に行く").performScrollTo().performClick()
        compose.waitUntilText("次に解放される風景")
        capture("35_forest_dark")

        // タブレット
        RuntimeEnvironment.setQualifiers("+w1280dp-h800dp-land-notnight")
        scenario.recreate()
        compose.waitUntilText("次に解放される風景")
        capture("36_forest_tablet")

        // ウィジェット（静止画）
        renderWidgets(app)

        // G14：履歴削除で森と育成状態を初期化
        runBlocking { app.container.repository.deleteHistory(System.currentTimeMillis()) }
        val after = runBlocking { app.container.repository.loadSnapshot() }
        val reset = GrowthCalculator.compute(after.toStatsInput(System.currentTimeMillis()))
        assertEquals(1, reset.level.level)
        assertEquals(0L, reset.exp)
        assertEquals(listOf("pebble"), reset.unlockedItems.map { it.id })
        assertTrue(after.settings.growth.seenRewardIds.isEmpty())
        scenario.close()
    }

    private suspend fun seed(app: ManaLogApp, now: Long) {
        val c = app.container
        val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val setupDate = today.minusDays(40)
        val setupAt = setupDate.atStartOfDay(zone).toInstant().toEpochMilli()
        c.settingsRepository.setConsent(setupAt)
        c.repository.setTrackedApps(mapOf("com.ichi2.anki" to "AnkiDroid", "com.duolingo" to "Duolingo"), setupAt)
        c.repository.setGoal(10, setupDate, setupAt)
        c.settingsRepository.completeOnboarding(setupAt)
        val dao = c.database.usageSessionDao()
        fun at(d: LocalDate, h: Int) = d.atTime(h, 0).atZone(zone).toInstant().toEpochMilli()
        for (ago in 40 downTo 1) {
            val d = today.minusDays(ago.toLong())
            val s = at(d, 20)
            dao.insert(UsageSessionEntity(packageName = "com.ichi2.anki", startAt = s, endAt = s + 80 * 60_000L, quality = "CLOSED", sourceEventKey = "anki@$s", updatedAt = now))
        }
        c.repository.addCoverage(TimeInterval(setupAt, now), clipEnd = now)
    }

    private fun renderWidgets(app: ManaLogApp) {
        val snapshot = runBlocking { app.container.repository.loadSnapshot() }
        val data = com.harugon.manalog.widget.TomoshibiWidgetData.from(snapshot, System.currentTimeMillis())
        val d = app.resources.displayMetrics.density
        val parent = android.widget.FrameLayout(app)
        val views = com.harugon.manalog.widget.TomoshibiWidgetUpdater
        val mascot = com.harugon.manalog.widget.WidgetMascot.render(data.growth.level.level, data.look)
        val tall = views.tall(app, data, mascot).apply(app, parent)
        val medium = views.medium(app, data, views.forest(data), mascot).apply(app, parent)
        val small = views.small(app, data, mascot).apply(app, parent)
        val m = drawView(medium, (300 * d).toInt(), (160 * d).toInt())
        val sm = drawView(small, (180 * d).toInt(), (64 * d).toInt())
        val tl = drawView(tall, (160 * d).toInt(), (160 * d).toInt())
        val out = Bitmap.createBitmap(m.width + sm.width + tl.width + (48 * d).toInt(), m.height, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(android.graphics.Color.rgb(205, 222, 214))
            drawBitmap(m, 0f, 0f, null)
            drawBitmap(sm, m.width + 24 * d, 0f, null)
            drawBitmap(tl, m.width + sm.width + 48 * d, 0f, null)
        }
        save(out, "37_widget_tomoshibi")

        // 一日の中での変わり方（朝・昼の途中・夜・達成した日）
        val looks = listOf(7 to 0L, 13 to 360L, 23 to 0L, 19 to 720L).map { (hour, seconds) ->
            hour to com.harugon.manalog.domain.logic.WidgetLook.of(hour, achieved = seconds >= 600, isRestDay = false, seconds, (600 - seconds).coerceAtLeast(0))
        }
        val day = Bitmap.createBitmap(m.width * 2, m.height * 2, Bitmap.Config.ARGB_8888)
        looks.forEachIndexed { i, (hour, look) ->
            val at = data.copy(look = look, scene = data.scene.copy(timeOfDay = com.harugon.manalog.ui.forest.TimeOfDay.of(hour)))
            Canvas(day).drawBitmap(drawView(views.medium(app, at, views.forest(at), com.harugon.manalog.widget.WidgetMascot.render(at.growth.level.level, look)).apply(app, parent), m.width, m.height), (i % 2) * m.width.toFloat(), (i / 2) * m.height.toFloat(), null)
        }
        save(day, "56_widget_day")
    }

    private fun drawView(view: android.view.View, wPx: Int, hPx: Int): Bitmap {
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(wPx, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(hPx, android.view.View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, wPx, hPx)
        val bmp = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.rgb(205, 222, 214))
        view.draw(Canvas(bmp))
        return bmp
    }

    private fun ComposeTestRule.waitUntilText(text: String) {
        waitUntil(timeoutMillis = 15_000) { onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
        waitForIdle()
    }

    private fun save(bmp: Bitmap, name: String) {
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500))
        compose.waitForIdle()
        scenario.onActivity { activity -> save(activity.window.decorView.rootView.drawToBitmap(), name) }
    }

    /** ダイアログ（別ウィンドウ）を画面に重ねて保存 */
    private fun captureWithDialog(name: String) {
        compose.waitForIdle()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300))
        scenario.onActivity { activity ->
            val base = activity.window.decorView.rootView.drawToBitmap()
            val global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)
            val views = global.javaClass.getDeclaredField("mViews").apply { isAccessible = true }.get(global) as List<*>
            val canvas = Canvas(base)
            views.filterIsInstance<android.view.View>().filter { it !== activity.window.decorView && it.width > 0 }.forEach { v ->
                val loc = IntArray(2).also { v.getLocationOnScreen(it) }
                val bmp = v.drawToBitmap()
                val left = if (loc[0] > 0) loc[0] else (base.width - bmp.width) / 2
                val top = if (loc[1] > 0) loc[1] else (base.height - bmp.height) / 2
                if (bmp.width < base.width) canvas.drawColor(android.graphics.Color.argb(110, 0, 0, 0))
                canvas.drawBitmap(bmp, left.toFloat(), top.toFloat(), null)
            }
            save(base, name)
        }
    }
}
