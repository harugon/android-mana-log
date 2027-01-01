package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.logic.HomeLife.Entrance
import com.harugon.manalog.domain.logic.HomeLife.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLifeTest {

    @Test
    fun livesWithTheTimeOfDay() {
        assertEquals(Scene.MORNING, HomeLife.scene(7, MascotMood.IDLE))
        assertEquals(Scene.READING, HomeLife.scene(12, MascotMood.CHEER))
        assertEquals(Scene.STROLL, HomeLife.scene(17, MascotMood.IDLE))
        assertEquals(Scene.TEA, HomeLife.scene(20, MascotMood.IDLE))
        assertEquals(Scene.SLEEP, HomeLife.scene(23, MascotMood.SLEEPY))
        assertEquals(MascotHabit.READ, HomeLife.habit(Scene.READING))
        assertNull("散歩のときは、手ぶらで歩く", HomeLife.habit(Scene.STROLL))
    }

    @Test
    fun celebratesAtAnyHourWhenAchieved() {
        for (hour in 0..23) assertEquals(Scene.PARTY, HomeLife.scene(hour, MascotMood.CELEBRATE))
    }

    @Test
    fun studiesTogetherWhileTheTimerRuns() {
        for (timer in listOf(TimerCheer.Scene.FOCUS, TimerCheer.Scene.BREAK, TimerCheer.Scene.PAUSED)) {
            assertEquals(Scene.TOGETHER, HomeLife.scene(23, MascotMood.SLEEPY, timer))
        }
        assertEquals(Scene.READING, HomeLife.scene(12, MascotMood.IDLE, TimerCheer.Scene.IDLE))
    }

    @Test
    fun keepsDoingTheSameThingOnOtherScreens() {
        assertEquals(MascotHabit.READ, HomeLife.along(Scene.READING))
        assertEquals(MascotHabit.TEA, HomeLife.along(Scene.TEA))
        assertEquals("夜は、うとうとしながら付き合う", MascotHabit.DOZE, HomeLife.along(Scene.SLEEP))
        assertEquals("勉強中は、その続きをする", MascotHabit.WRITE, HomeLife.along(Scene.TOGETHER, MascotHabit.WRITE))
        assertNull(HomeLife.along(Scene.PARTY))
    }

    @Test
    fun getsBoredThenNapsWhenLeftAlone() {
        assertEquals(Idleness.AWAKE, Idleness.of(Idleness.BORED_MILLIS - 1))
        assertEquals(Idleness.BORED, Idleness.of(Idleness.BORED_MILLIS))
        assertEquals(Idleness.NAPPING, Idleness.of(Idleness.NAP_MILLIS))
        Scene.entries.forEach { assertEquals("いっしょに勉強しているあいだだけは眠らない", it != Scene.TOGETHER, HomeLife.mayNap(it)) }
    }

    @Test
    fun lanternIsLitAtNight() {
        assertTrue(HomeLife.lantern(Scene.TEA, 20))
        assertTrue(HomeLife.lantern(Scene.SLEEP, 5))
        assertTrue(HomeLife.lantern(Scene.PARTY, 1))
        assertFalse(HomeLife.lantern(Scene.READING, 12))
    }

    @Test
    fun entranceDependsOnHowLongAway() {
        val hour = 60 * 60 * 1000L
        val now = 100 * hour
        assertEquals("初めて会う", Entrance.RUN_UP, HomeLife.entrance(Scene.READING, null, now, sameDay = false))
        assertEquals("しばらくぶり", Entrance.RUN_UP, HomeLife.entrance(Scene.TEA, now - 5 * hour, now, sameDay = true))
        assertEquals("さっきまでいた", Entrance.NONE, HomeLife.entrance(Scene.TEA, now - hour, now, sameDay = true))
        assertEquals("朝いちばん", Entrance.WAKE, HomeLife.entrance(Scene.MORNING, now - 9 * hour, now, sameDay = false))
        assertEquals("朝の2回目", Entrance.NONE, HomeLife.entrance(Scene.MORNING, now - hour, now, sameDay = true))
        assertEquals("夜は起こさない", Entrance.NONE, HomeLife.entrance(Scene.SLEEP, null, now, sameDay = false))
    }
}
