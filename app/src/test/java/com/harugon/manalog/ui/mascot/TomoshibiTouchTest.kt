package com.harugon.manalog.ui.mascot

import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.logic.MascotTouch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** ともしびにさわる操作の見分け。画面に指の動きを流して確かめる */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class TomoshibiTouchTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val controller = TomoshibiController(MascotMood.IDLE, level = 4)
    private val scroll = ScrollState(0)
    private val touches = mutableListOf<MascotTouch>()
    private var taps = 0

    private fun show(lively: Boolean = true) {
        compose.setContent {
            Column(Modifier.verticalScroll(scroll)) {
                Spacer(Modifier.height(200.dp))
                Tomoshibi(
                    MascotMood.IDLE, celebrateKey = 0, size = 200.dp, level = 4, controller = controller,
                    modifier = Modifier.testTag("mascot").tomoshibiTouch(controller, lively, onTap = { taps++ }, onTouch = { touches += it }),
                )
                Spacer(Modifier.height(2000.dp))
            }
        }
        compose.waitForIdle()
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithTag("mascot").performTouchInput(block)
        compose.waitForIdle()
    }

    /** ともしびの座標（足もとが原点、右・上が正）を、部品の中の位置にする */
    private fun at(x: Float, h: Float): Offset {
        val u = controller.side / TOMOSHIBI_SPAN * tomoshibiScale(4)
        return Offset(controller.side / 2 + x * u, controller.side * TOMOSHIBI_GROUND - h * u)
    }

    /** ひとつの操作が終わったら、次のタップがすぐに効くこと */
    private fun tapStillWorks() {
        val before = taps
        val x = controller.motion.pose.shift
        touch { down(at(x, 60f)); advanceEventTime(60); up() }
        assertEquals("直後のタップが効くこと", before + 1, taps)
    }

    @Test
    fun tapOnTheBodyTalks() {
        show()
        touch { down(at(0f, 60f)); advanceEventTime(60); up() }
        assertEquals(1, taps)
        assertEquals(emptyList<MascotTouch>(), touches)
    }

    @Test
    fun tapOnAHandIsAHighFive() {
        show()
        for (x in listOf(-70f, 70f)) touch { down(at(x, 50f)); advanceEventTime(60); up() }
        assertEquals(listOf(MascotTouch.HIGH_FIVE, MascotTouch.HIGH_FIVE), touches)
        assertEquals(0, taps)
    }

    @Test
    fun holdSquishesAndMovingLifts() {
        show()
        touch { down(at(0f, 60f)); advanceEventTime(700); move() }
        assertEquals(listOf(MascotTouch.SQUISH), touches)
        touch { repeat(8) { moveBy(Offset(0f, -20f)) } }
        assertEquals("動かすと持ち上がる", listOf(MascotTouch.SQUISH, MascotTouch.LIFT), touches)
        assertEquals("持ち上げているあいだ、画面は動かない", 0, scroll.value)
        touch { up() }
        repeat(120) { controller.motion.advance(1f / 60f) }
        assertEquals("離すと地面に戻る", 0f, controller.motion.pose.lift, 0.5f)
    }

    @Test
    fun cancelledHoldAlwaysLetsGo() {
        show()
        touch { down(at(0f, 60f)); advanceEventTime(700); move(); repeat(8) { moveBy(Offset(0f, -20f)) }; cancel() }
        repeat(120) { controller.motion.advance(1f / 60f) }
        assertEquals("途中で取り消されても、宙に浮いたままにならない", 0f, controller.motion.pose.lift, 0.5f)
        tapStillWorks()
    }

    @Test
    fun slowSidewaysRubPets() {
        show()
        touch {
            down(at(-20f, 90f))
            repeat(60) { i -> moveBy(Offset(if (i / 10 % 2 == 0) 12f else -12f, 0f), delayMillis = 20) }
            up()
        }
        assertEquals(listOf(MascotTouch.PET), touches)
        assertEquals(0, taps)
        tapStillWorks()
    }

    @Test
    fun quickSidewaysFlickRolls() {
        show()
        touch { down(at(-30f, 60f)); repeat(6) { moveBy(Offset(50f, 0f), delayMillis = 16) }; up() }
        assertEquals(listOf(MascotTouch.ROLL), touches)
        assertEquals(0, scroll.value)
        tapStillWorks()
    }

    @Test
    fun verticalDragScrollsThePage() {
        show()
        touch { down(at(0f, 60f)); repeat(12) { moveBy(Offset(2f, -40f), delayMillis = 16) }; up() }
        assertTrue("画面がスクロールすること", scroll.value > 100)
        assertEquals("ふれあいにはならない", emptyList<MascotTouch>(), touches)
        assertEquals(0, taps)
    }

    @Test
    fun onlyTapsWhenAnimationIsOff() {
        show(lively = false)
        touch { down(at(70f, 50f)); advanceEventTime(60); up() }
        touch { down(at(0f, 60f)); advanceEventTime(700); move(); up() }
        assertEquals("動きのいらない人には、いつものタップだけ", 1, taps)
        assertEquals(emptyList<MascotTouch>(), touches)
    }
}
