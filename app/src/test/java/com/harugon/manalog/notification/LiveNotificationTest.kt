package com.harugon.manalog.notification

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import com.harugon.manalog.R
import com.harugon.manalog.domain.logic.StudyTimer
import com.harugon.manalog.domain.logic.StudyTimerState
import com.harugon.manalog.domain.logic.TimerConfig
import com.harugon.manalog.domain.logic.TimerMode
import com.harugon.manalog.ui.forest.ForestScene
import com.harugon.manalog.ui.forest.TimeOfDay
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
import java.io.File

/** Live Updates の中身と、Android 17 の標準テンプレートでの見た目（app/build/screenshots/9x） */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class LiveNotificationTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val nm = app.getSystemService(NotificationManager::class.java)
    private val live = LiveSessionNotifier(app).apply { createChannel() }
    private val timer = StudyTimerNotifier(app).apply { createChannels() }
    private val minute = 60_000L

    private fun road(today: Long, goal: Long = 1200, running: Boolean = true, since: Long = 10 * minute, level: Int = 4): Notification {
        val now = System.currentTimeMillis()
        live.showRunning("英語", running, goal - today, today, now - since, now, Intent(Intent.ACTION_MAIN), level)
        return shadowOf(nm).getNotification(LiveSessionNotifier.ID_LIVE)
    }

    private fun timer(state: StudyTimerState, now: Long): Notification {
        timer.showRunning(state, "数学", now)
        return shadowOf(nm).getNotification(StudyTimerNotifier.ID_RUNNING)
    }

    private fun Notification.text(key: String) = extras.getCharSequence(key)?.toString()

    @Test
    fun roadIsPromotableAndCountsDown() {
        val n = road(480)
        assertTrue("昇格の条件を満たすこと", n.hasPromotableCharacteristics())
        assertEquals("学習中", n.text(Notification.EXTRA_TITLE))
        assertEquals("あと12分、一緒にがんばろう！", n.text(Notification.EXTRA_TEXT))
        assertEquals("英語", n.text(Notification.EXTRA_SUB_TEXT))
        assertEquals(listOf("学習に戻る", "終了"), n.actions.map { it.title.toString() })
        assertTrue("チップの残り時間が自分で減る", n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) && n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertNull(n.shortCriticalText)
        assertEquals(R.drawable.ic_stat_focus, n.smallIcon.resId)

        val style = Notification.Builder.recoverBuilder(app, n).style as Notification.ProgressStyle
        assertEquals(400, style.progress)
        assertEquals(1000, style.progressMax)
        assertEquals(listOf(250, 500, 750), style.progressPoints.map { it.position })
        assertNotNull(style.progressTrackerIcon)
        assertNotNull(style.progressEndIcon)
    }

    @Test
    fun restingRoadStopsTheClock() {
        val n = road(480, running = false)
        assertTrue(n.hasPromotableCharacteristics())
        assertEquals("ひと休み", n.shortCriticalText)
        assertTrue(!n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals(R.drawable.ic_stat_pause, n.smallIcon.resId)
    }

    @Test
    fun pomodoroShowsWhatMattersInEachPhase() {
        val start = System.currentTimeMillis() - 120 * minute
        val config = TimerConfig()
        fun labels(n: Notification) = (Notification.Builder.recoverBuilder(app, n).style as Notification.MetricStyle).metrics.map { it.label.toString() }
        var s = StudyTimer.start(TimerMode.POMODORO, 1, config, start)

        val focus = timer(s, start + 6 * minute)
        assertTrue(focus.hasPromotableCharacteristics())
        assertEquals(listOf("残り時間", "教科", "集中"), labels(focus))
        assertEquals("集中しよう", focus.text(Notification.EXTRA_TITLE))
        assertEquals("集中中", focus.text(Notification.EXTRA_SUB_TEXT))
        assertEquals(R.drawable.ic_stat_focus, focus.smallIcon.resId)
        assertNull("表示されない大きな絵は付けない", focus.getLargeIcon())

        s = StudyTimer.normalize(s, start + 26 * minute).first
        val rest = timer(s, start + 26 * minute)
        assertEquals(listOf("休憩終了まで", "集中済み", "次の集中"), labels(rest))
        assertEquals(R.drawable.ic_stat_break, rest.smallIcon.resId)
        assertEquals("休憩をスキップ", rest.actions.first().title.toString())

        val paused = timer(StudyTimer.pause(StudyTimer.start(TimerMode.COUNTDOWN, 1, config, start), start + minute), start + 2 * minute)
        assertEquals("一時停止中", paused.text(Notification.EXTRA_SUB_TEXT))
        assertEquals(R.drawable.ic_stat_pause, paused.smallIcon.resId)
        for (n in listOf(focus, rest, paused)) {
            assertTrue(n.actions.size <= 3)
            assertTrue("見出しの行で切れない長さ", n.text(Notification.EXTRA_TITLE)!!.length <= 7)
        }
    }

    @Test
    fun goalIsCelebratedWithAPicture() {
        live.showAchieved(1200, 6, null, 4, MascotIcon.celebration(scene, 4))
        val n = shadowOf(nm).getNotification(LiveSessionNotifier.ID_LIVE)
        assertEquals("android.app.Notification\$BigPictureStyle", n.text(Notification.EXTRA_TEMPLATE))
        assertEquals("終わったことは Live Update にしない", 0, n.flags and Notification.FLAG_ONGOING_EVENT)
        assertTrue(!n.isRequestPromotedOngoing)
        // 絵が描けなくても、達成は伝える
        live.showAchieved(1200, 6, null, 4, null)
        assertEquals("今日の目標達成！", shadowOf(nm).getNotification(LiveSessionNotifier.ID_LIVE).text(Notification.EXTRA_TITLE))
    }

    private val scene = ForestScene(stage = 3, items = emptySet(), timeOfDay = TimeOfDay.DAY, season = null)

    @Test
    fun renderInTheRealTemplate() {
        val now = System.currentTimeMillis()
        // 見出しの時計が正しく出るように、端末の時刻を合わせる
        SystemClock.setCurrentTimeMillis(now)
        val s = StudyTimer.start(TimerMode.POMODORO, 1, TimerConfig(), now - 6 * minute)
        val rest = StudyTimer.normalize(StudyTimer.start(TimerMode.POMODORO, 1, TimerConfig(), now - 26 * minute), now).first
        live.showAchieved(1200, 6, null, 4, MascotIcon.celebration(scene, 4))
        val goal = shadowOf(nm).getNotification(LiveSessionNotifier.ID_LIVE)
        val cards = listOf(
            road(0, since = 0), road(480), road(1080), road(480, running = false), road(700, level = 1), road(700, level = 10),
            timer(s, now), timer(rest, now), timer(StudyTimer.pause(s, now), now), goal,
        )
        sheet(cards, night = false, "90_live_updates")
        RuntimeEnvironment.setQualifiers("+night")
        sheet(cards, night = true, "91_live_updates_dark")
        icons()
    }

    private fun sheet(cards: List<Notification>, night: Boolean, name: String) {
        val context = ContextThemeWrapper(app, android.R.style.Theme_DeviceDefault_DayNight)
        val d = app.resources.displayMetrics.density
        val width = (380 * d).toInt()
        val views = cards.map { n ->
            val b = Notification.Builder.recoverBuilder(context, n)
            val view = (b.createBigContentView() ?: b.createContentView()).apply(context, FrameLayout(context))
            view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((400 * d).toInt(), View.MeasureSpec.AT_MOST))
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            view
        }
        val gap = (10 * d).toInt()
        val half = (views.size + 1) / 2
        val columns = listOf(views.take(half), views.drop(half))
        val out = Bitmap.createBitmap((width + gap) * 2, columns.maxOf { c -> c.sumOf { it.height + gap } }, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out).apply { drawColor(if (night) Color.BLACK else Color.rgb(200, 205, 215)) }
        columns.forEachIndexed { i, column ->
            var y = 0
            for (v in column) {
                canvas.save()
                canvas.translate((i * (width + gap)).toFloat(), y.toFloat())
                canvas.clipRect(0, 0, v.width, v.height)
                canvas.drawColor(if (night) Color.rgb(30, 31, 34) else Color.WHITE)
                v.draw(canvas)
                canvas.restore()
                y += v.height + gap
            }
        }
        save(out, name)
    }

    /** ステータスバーの大きさ（左）と、拡大（右） */
    private fun icons() {
        val out = Bitmap.createBitmap(900, 220, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out).apply { drawColor(Color.rgb(40, 42, 46)) }
        listOf(R.drawable.ic_stat_focus, R.drawable.ic_stat_break, R.drawable.ic_stat_pause, R.drawable.ic_stat_manalog).forEachIndexed { i, id ->
            val icon = app.getDrawable(id)!!
            icon.setBounds(i * 225 + 5, 80, i * 225 + 53, 128)
            icon.draw(canvas)
            icon.setBounds(i * 225 + 65, 30, i * 225 + 215, 180)
            icon.draw(canvas)
        }
        save(out, "92_status_icons")
    }

    private fun save(bitmap: Bitmap, name: String) {
        val dir = File(System.getProperty("manalog.screenshotDir") ?: "build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
