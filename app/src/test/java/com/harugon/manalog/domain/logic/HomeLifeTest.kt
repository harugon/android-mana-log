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
        for (pace in Idleness.Pace.entries - Idleness.Pace.NEVER) {
            assertEquals(Idleness.AWAKE, Idleness.of(pace.boredMillis - 1, pace))
            assertEquals(Idleness.BORED, Idleness.of(pace.boredMillis, pace))
            assertEquals(Idleness.NAPPING, Idleness.of(pace.napMillis, pace))
        }
        assertEquals("いっしょに勉強しているあいだは眠らない", Idleness.AWAKE, Idleness.of(10 * 60_000L, HomeLife.pace(Scene.TOGETHER)))
    }

    @Test
    fun doesNotFallAsleepWhileYouAreReading() {
        val minute = 60_000L
        assertEquals("ホームでは眠っている", Idleness.NAPPING, Idleness.of(minute, HomeLife.pace(Scene.READING)))
        assertEquals("グラフを読んでいるあいだは起きている", Idleness.BORED, Idleness.of(minute, HomeLife.pace(Scene.READING, reading = true)))
        assertEquals("ホームでも、スクロールして読んでいるあいだは起きている", Idleness.BORED, Idleness.of(minute, HomeLife.pace(Scene.READING), scrolled = true))
        assertEquals(Idleness.AWAKE, Idleness.of(10 * minute, Idleness.Pace.NEVER, scrolled = true))
        assertTrue("夜は、すこし早く眠くなる", HomeLife.pace(Scene.TEA).napMillis < HomeLife.pace(Scene.READING).napMillis)
        // 何がわからなくても、読む画面では読む間合いにする
        assertEquals(Idleness.Pace.READING, HomeLife.pace(null, reading = true))
    }

    @Test
    fun gestureFollowsTheLine() {
        assertEquals(Manner.Gesture.ASK, Manner.gesture("5分だけ、一緒にやってみる？", asks = false))
        assertEquals("返事を待つときは、聞く身振り", Manner.Gesture.ASK, Manner.gesture("気づいたことがあるんだ！", asks = true))
        assertEquals(Manner.Gesture.CHEER, Manner.gesture("その調子！", asks = false))
        assertEquals(Manner.Gesture.TELL, Manner.gesture("いつでも待ってるよ。", asks = false))
        // 待たされたと感じない長さ：話しかけてから1.1秒以内に話し始める
        assertTrue(Manner.NOTICE_MILLIS + Manner.thinkMillis(asks = true) <= 1_100)
    }

    @Test
    fun bondOnlyGrowsWithTime() {
        assertEquals(listOf(Bond.NEW, Bond.FRIEND, Bond.PARTNER), (0..400).map(Bond::of).distinct())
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
