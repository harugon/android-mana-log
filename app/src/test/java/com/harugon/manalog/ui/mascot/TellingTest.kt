package com.harugon.manalog.ui.mascot

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.harugon.manalog.domain.logic.Bond
import com.harugon.manalog.domain.logic.Manner
import com.harugon.manalog.domain.logic.MascotHabit
import com.harugon.manalog.domain.logic.MascotMood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 吹き出しと身振りの間合い：気づく → 考える → 話す → 待つ → 戻る */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], application = android.app.Application::class)
class TellingTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val controller = TomoshibiController(MascotMood.IDLE, level = 4)
    private val motion get() = controller.motion
    private var line by mutableStateOf("おはよう！")
    private var asks by mutableStateOf(false)
    private var quick by mutableStateOf(false)
    private lateinit var telling: Telling

    private fun show(still: Boolean = false) {
        compose.mainClock.autoAdvance = false
        compose.setContent { telling = rememberTelling(controller, line, still, asks, quick) }
    }

    private fun run(millis: Int) = compose.mainClock.advanceTimeBy(millis.toLong())

    private fun change(block: () -> Unit) {
        compose.runOnUiThread(block)
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
    }

    @Test
    fun speaksAfterArriving() {
        show()
        run(300)
        assertEquals("着くまでは、吹き出しを出さない", 0f, telling.voice(), 0f)
        run(Manner.ARRIVE_MILLIS + 600)
        assertEquals("おはよう！", telling.text)
        assertEquals(1f, telling.voice(), 0.02f)
        assertFalse(motion.waiting)
    }

    @Test
    fun thinksBeforeAnsweringAndWaitsForTheReply() {
        show()
        run(2_000)
        change { line = "少しだけ、一緒にやってみる？"; asks = true }
        run(Manner.NOTICE_MILLIS / 2)
        assertEquals("気づいたところでは、まだ前の話", "おはよう！", telling.text)
        run(Manner.NOTICE_MILLIS)
        assertEquals("考えている", Manner.THINKING, telling.text)
        assertFalse(motion.waiting)
        run(Manner.THINK_TO_ASK_MILLIS + 1_000)
        assertEquals("少しだけ、一緒にやってみる？", telling.text)
        assertTrue("返事を待つ", motion.waiting)
        // 断られたら、待つのをやめて答える
        change { line = "いつでも待ってるよ。"; asks = false }
        run(100)
        assertFalse(motion.waiting)
        run(2_500)
        assertEquals("いつでも待ってるよ。", telling.text)
    }

    @Test
    fun givesUpWaitingWithoutAReply() {
        show()
        run(2_000)
        change { asks = true }
        run(500)
        assertTrue(motion.waiting)
        assertEquals("同じ話は、言いなおさない", "おはよう！", telling.text)
        run(Manner.PATIENCE_MILLIS.toInt())
        assertFalse("返事がなければ、していたことに戻る", motion.waiting)
    }

    @Test
    fun touchReactionsAreImmediate() {
        show()
        run(2_000)
        change { line = "わっ、くすぐったいよ！"; quick = true }
        run(100)
        assertEquals("わっ、くすぐったいよ！", telling.text)
        run(1_000)
        change { line = "おはよう！"; quick = false }
        run(100)
        assertEquals("さっきの話に戻るだけなら、考えなおさない", "おはよう！", telling.text)
    }

    @Test
    fun noDelayWithoutAnimation() {
        show(still = true)
        run(32)
        assertEquals(1f, telling.voice(), 0f)
        change { line = "その調子！"; asks = true }
        run(64)
        assertEquals("その調子！", telling.text)
        assertFalse(motion.waiting)
    }

    /** 「…」と考えているあいだに吹き出しが縮むと、下のカードが動いてしまう */
    @Test
    fun thinkingDoesNotMoveTheCardsBelow() {
        val long = "今日もここまで、ひとつずつ積み重ねてきたね。続きはまた、気が向いたときに一緒にやってみよう。"
        line = long
        val heights = HashSet<Int>()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MascotCard(line, MascotMood.IDLE, aiGenerated = true, celebrateKey = 0, onTap = {}, modifier = Modifier.width(300.dp).onSizeChanged { heights += it.height })
        }
        run(2_500)
        assertEquals(1, heights.size)
        change { line = long.replace("今日", "昨日") }
        repeat(150) { run(16) }
        assertEquals("高さが変わらないこと: $heights", 1, heights.size)
    }

    /** 動きを目で確かめるためのコマ撮り：app/build/screenshots/80_conversation.png、81_quirks.png */
    @Test
    fun storyboard() {
        val film = TomoshibiMotion(MascotMood.CHEER, seed = 2)
        film.habit = MascotHabit.READ
        film.answerAt(0.6f, -0.8f)
        val frames = ArrayList<TomoshibiPose>()
        fun shoot(seconds: Float, count: Int) = repeat(count) {
            repeat((seconds / count * 60).toInt()) { film.advance(1f / 60f) }
            frames += film.pose
        }
        repeat(180) { film.advance(1f / 60f) }
        shoot(0.1f, 1)
        film.poke()
        shoot(0.4f, 4)
        film.ponder()
        shoot(0.7f, 5)
        film.tell(14, Manner.Gesture.ASK)
        film.waiting = true
        shoot(1.2f, 6)
        shoot(6f, 8)
        film.waiting = false
        shoot(3f, 8)
        save("80_conversation", frames)

        frames.clear()
        val acts = Bond.entries.flatMap { Manners.quirks(it) + Manners.greeting(it) }.distinct() + Manners.PONDER_HOLDING + Manners.CHEER + Manners.TELL + Manners.WAITING.first()
        for (act in acts) {
            val m = TomoshibiMotion(MascotMood.IDLE, seed = 1).apply { calm = true }
            repeat(60) { m.advance(1f / 60f) }
            m.play(act)
            repeat(8) {
                repeat((act.seconds / 8 * 60).toInt()) { m.advance(1f / 60f) }
                frames += m.pose
            }
        }
        save("81_quirks", frames)
    }

    private fun save(name: String, frames: List<TomoshibiPose>, columns: Int = 8) {
        val side = 220
        val rows = (frames.size + columns - 1) / columns
        val sheet = Bitmap.createBitmap(side * columns, side * rows, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFFFF8EE.toInt()) }
        val canvas = AndroidCanvas(sheet)
        frames.forEachIndexed { i, pose ->
            canvas.save()
            canvas.translate((i % columns * side).toFloat(), (i / columns * side).toFloat())
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(canvas), Size(side.toFloat(), side.toFloat())) { drawTomoshibi(pose) }
            canvas.restore()
        }
        val dir = File(System.getProperty("manalog.screenshotDir") ?: "build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
