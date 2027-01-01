package com.harugon.manalog.ui.mascot

import android.os.SystemClock
import androidx.compose.ui.geometry.Offset
import com.harugon.manalog.domain.logic.MascotMood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 画面を切り替えたとき、ともしびがどこからどう移ってくるか */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class TomoshibiTravelTest {

    private val width = 1000f

    private fun seat(screen: String, x: Float, y: Float, side: Float = 200f, inView: Boolean = true): Seat {
        val controller = TomoshibiController(MascotMood.IDLE, level = 4)
        controller.origin = Offset(x, y)
        controller.side = side
        controller.motion.advance(1f / 60f)
        controller.pose = controller.motion.pose
        return Seat(controller, screen).also {
            it.inView = inView
            it.placed = true
        }
    }

    @Test
    fun firstScreenHasNoTrip() {
        val traveler = TomoshibiTraveler()
        val home = seat("home", 400f, 300f)
        traveler.settle(home, width)
        assertNull(traveler.trip)
        assertFalse(home.empty)
    }

    @Test
    fun leapsFromSeatToSeatAndOnlyOneIsDrawn() {
        val traveler = TomoshibiTraveler()
        val home = seat("home", 400f, 300f)
        val timer = seat("timer", 50f, 1500f, side = 150f)
        traveler.settle(home, width)
        traveler.settle(timer, width)
        val trip = traveler.trip!!
        assertFalse("跳んでいく", trip.walking)
        assertEquals(home.at, trip.from)
        assertTrue("移動中は、どちらの居場所にも描かない", home.empty && timer.empty)
        assertEquals(0f, trip.progress, 0f)

        // 前の画面が片づいても、移動は続く
        traveler.leave(home)
        assertNotNull(traveler.trip)

        trip.elapsed = trip.seconds
        assertEquals("足がついたときには着いている", 1f, trip.progress, 0f)
        traveler.arrived(trip)
        assertNull(traveler.trip)
        assertFalse(timer.empty)
    }

    @Test
    fun walksInFromTheNearestEdgeWhenThePreviousSeatWasScrolledAway() {
        for ((x, direction) in listOf(50f to 1f, 750f to -1f)) {
            val traveler = TomoshibiTraveler()
            traveler.settle(seat("home", 400f, -900f, inView = false), width)
            val timer = seat("timer", x, 1500f)
            traveler.settle(timer, width)
            val trip = traveler.trip!!
            assertTrue("歩いてくる", trip.walking)
            assertTrue("画面の外から", trip.from.x <= -200f || trip.from.x >= width)
            assertEquals("進む向き", direction, trip.direction, 0f)
            assertEquals(direction, traveler.walkOf(timer), 0f)
            trip.elapsed = trip.seconds
            assertEquals("着いたら足を止める", 0f, traveler.walkOf(timer), 0f)
        }
    }

    @Test
    fun followsWhenThePreviousScreenIsAlreadyGone() {
        val traveler = TomoshibiTraveler()
        val home = seat("home", 400f, 300f)
        traveler.settle(home, width)
        traveler.leave(home)
        traveler.settle(seat("timer", 50f, 1500f), width)
        assertNotNull("いなくなった直後なら、そこから来る", traveler.trip)

        val later = TomoshibiTraveler()
        later.settle(home.also { it.empty = false }, width)
        later.leave(home)
        SystemClock.setCurrentTimeMillis(SystemClock.uptimeMillis() + 5_000)
        later.settle(seat("timer", 50f, 1500f), width)
        assertNull("時間がたっていれば、はじめからそこにいる", later.trip)
    }

    @Test
    fun staysWhenGoingBackIsCancelled() {
        val traveler = TomoshibiTraveler()
        val timer = seat("timer", 50f, 1500f)
        val home = seat("home", 400f, 300f)
        traveler.settle(timer, width)
        traveler.settle(home, width)
        traveler.leave(home)
        assertNull(traveler.trip)
        assertFalse("元の画面のともしびが見えること", timer.empty)
    }

    @Test
    fun switchingCardsInTheSameScreenIsNotATrip() {
        val traveler = TomoshibiTraveler()
        traveler.settle(seat("home", 400f, 300f), width)
        val compact = seat("home", 40f, 300f, side = 120f)
        traveler.settle(compact, width)
        assertNull("折りたたんだだけでは跳ばない", traveler.trip)
        assertFalse(compact.empty)
    }

    @Test
    fun changesDirectionInTheAirWithoutJumping() {
        val traveler = TomoshibiTraveler()
        val home = seat("home", 400f, 300f)
        val timer = seat("timer", 50f, 1500f, side = 150f)
        val calendar = seat("calendar", 700f, 100f)
        traveler.settle(home, width)
        traveler.settle(timer, width)
        val first = traveler.trip!!
        first.elapsed = TouchActs.LEAP_AT + TouchActs.LEAP_FLIGHT * 0.5f
        val at = first.at
        val side = first.side
        val speed = first.velocity
        assertTrue("途中にいること", at.y in 600f..1300f && speed.y > 1000f)

        traveler.settle(calendar, width)
        val second = traveler.trip!!
        assertEquals("いまいるところから向かう", 0f, (second.at - at).getDistance(), 1f)
        assertEquals(side, second.side, 0.5f)
        second.elapsed = 0.002f
        assertEquals("勢いが続くこと", 0f, (second.velocity - speed).getDistance(), speed.getDistance() * 0.1f)
        second.elapsed = second.seconds
        assertEquals("次の居場所に着くこと", 0f, (second.at - calendar.at).getDistance(), 0.5f)
    }

    @Test
    fun followsFromHalfwayEvenIfTheScreenIsAlreadyGone() {
        val traveler = TomoshibiTraveler()
        val home = seat("home", 400f, 300f)
        val timer = seat("timer", 50f, 1500f)
        traveler.settle(home, width)
        traveler.settle(timer, width)
        traveler.leave(home)
        val first = traveler.trip!!
        first.elapsed = TouchActs.LEAP_AT + TouchActs.LEAP_FLIGHT * 0.4f
        val at = first.at
        traveler.leave(timer)
        traveler.settle(seat("calendar", 700f, 100f), width)
        assertEquals(0f, (traveler.trip!!.at - at).getDistance(), 1f)
    }

    @Test
    fun looksTheSameWhereItArrives() {
        val before = seat("home", 400f, 300f)
        repeat(45) { before.controller.motion.advance(1f / 60f) }
        val after = seat("timer", 50f, 1500f)
        val old = before.controller.motion.pose
        after.controller.motion.adopt(before.controller.motion)
        val new = after.controller.motion.pose
        assertEquals("炎の先", old.tip, new.tip, 1f)
        assertEquals("のび", old.stretch, new.stretch, 0.02f)
        assertEquals("腕", old.armLeft, new.armLeft, 3f)
        assertEquals("向き", old.turn, new.turn, 0.05f)
    }
}
