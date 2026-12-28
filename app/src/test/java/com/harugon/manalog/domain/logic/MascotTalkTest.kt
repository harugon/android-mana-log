package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.DayStatus
import com.harugon.manalog.domain.logic.TimerCheer.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MascotTalkTest {

    // ---- 続けてタップしたときの反応 ----

    @Test
    fun comboCountsOnlyQuickTaps() {
        assertEquals(1, MascotReactions.nextCombo(previous = 0, lastTapAt = null, now = 1_000))
        assertEquals(2, MascotReactions.nextCombo(previous = 1, lastTapAt = 1_000, now = 1_800))
        assertEquals(3, MascotReactions.nextCombo(previous = 2, lastTapAt = 1_800, now = 1_800 + MascotReactions.COMBO_WINDOW_MILLIS))
        // 間が空いたら数え直す
        assertEquals(1, MascotReactions.nextCombo(previous = 3, lastTapAt = 1_800, now = 1_801 + MascotReactions.COMBO_WINDOW_MILLIS))
        // 時計が戻った場合も数え直す
        assertEquals(1, MascotReactions.nextCombo(previous = 3, lastTapAt = 5_000, now = 4_000))
    }

    @Test
    fun fewTapsKeepNormalCheer() {
        (1 until MascotReactions.TICKLE_FROM).forEach { assertNull(MascotReactions.line(it, MascotMood.IDLE)) }
        assertNotNull(MascotReactions.line(MascotReactions.TICKLE_FROM, MascotMood.IDLE))
    }

    @Test
    fun reactionsEscalateAndChange() {
        val tickle = MascotReactions.line(MascotReactions.TICKLE_FROM, MascotMood.CHEER)
        val giggle = MascotReactions.line(MascotReactions.GIGGLE_FROM, MascotMood.CHEER)
        val finale = MascotReactions.line(MascotReactions.SPIN_AT, MascotMood.CHEER)
        assertNotEquals(tickle, giggle)
        assertNotEquals(giggle, finale)
        // 続けてタップするたびに文が変わる
        assertNotEquals(MascotReactions.line(4, MascotMood.CHEER), MascotReactions.line(5, MascotMood.CHEER))
    }

    @Test
    fun sleepyTomoshibiDoesNotSpin() {
        assertTrue(MascotReactions.line(12, MascotMood.SLEEPY)!!.contains("…"))
        assertTrue(MascotReactions.shouldSpin(MascotReactions.SPIN_AT, MascotMood.CHEER))
        assertFalse(MascotReactions.shouldSpin(MascotReactions.SPIN_AT, MascotMood.SLEEPY))
        assertFalse(MascotReactions.shouldSpin(MascotReactions.SPIN_AT + 1, MascotMood.CHEER))
        assertTrue(MascotReactions.shouldSpin(MascotReactions.SPIN_AT + 5, MascotMood.CHEER))
    }

    @Test
    fun allLinesFollowCheerRules() {
        // 応援のひとことと同じ基準（数字・絵文字・責める言葉なし）を満たす
        (MascotReactions.allLines() + TimerCheer.Scene.entries.flatMap { scene ->
            TimerMode.entries.flatMap { mode -> (0..5).map { TimerCheer.line(scene, mode, it) } }
        } + ScreenTalk.Place.entries.flatMap { p -> (0..5).map { ScreenTalk.line(p, it) } } +
            DayStatus.entries.flatMap { s -> listOf(true, false).flatMap { l -> (0..5).map { ScreenTalk.day(s, l, it) } } } +
            listOf(TimerCheer.HIGH_FIVE_INVITE, TimerCheer.SHORT_REST) +
            listOf(1, 5, 10, 15, 30, 45, 60, 120, 180).map { GoalAdvice.comment(it) }).distinct().forEach { line ->
            assertTrue("基準を満たさない文：$line", CheerPrompt.isAcceptable(line))
        }
    }

    @Test
    fun dayTalkFollowsTheRecord() {
        assertEquals(MascotMood.CELEBRATE, ScreenTalk.dayMood(DayStatus.ACHIEVED, learned = true))
        assertEquals(MascotMood.CHEER, ScreenTalk.dayMood(DayStatus.PARTIAL, learned = true))
        assertEquals("今日はまだでも誘う", MascotMood.CHEER, ScreenTalk.dayMood(DayStatus.TODAY, learned = false))
        assertEquals("学習しなかった日は、悲しまずに休む", MascotMood.SLEEPY, ScreenTalk.dayMood(DayStatus.MISSED, learned = false))
        assertNotEquals(ScreenTalk.day(DayStatus.MISSED, false), ScreenTalk.day(DayStatus.PARTIAL, true))
        assertNotEquals("タップで変わる", ScreenTalk.day(DayStatus.TODAY, false, 0), ScreenTalk.day(DayStatus.TODAY, false, 1))
    }

    // ---- ふれられたとき ----

    @Test
    fun everyTouchHasItsOwnWords() {
        val lines = MascotTouch.entries.map { MascotReactions.touched(it, MascotMood.IDLE) }
        assertEquals("ふれ方ごとに違う", lines.size, lines.distinct().size)
        MascotTouch.entries.forEach { t ->
            assertNotEquals("くり返しても同じ文が続かない", MascotReactions.touched(t, MascotMood.IDLE, 0), MascotReactions.touched(t, MascotMood.IDLE, 1))
            assertTrue("夜は寝ぼけて応える", MascotReactions.touched(t, MascotMood.SLEEPY).contains("…"))
        }
    }

    // ---- 勉強タイマーの声かけ ----

    @Test
    fun timerHabits() {
        assertEquals(MascotHabit.READ, TimerCheer.habit(Scene.FOCUS, minutes = 0))
        assertEquals("ときどき持ち替える", MascotHabit.WRITE, TimerCheer.habit(Scene.FOCUS, minutes = 7))
        assertEquals(MascotHabit.READ, TimerCheer.habit(Scene.FOCUS, minutes = 12))
        assertEquals(MascotHabit.TEA, TimerCheer.habit(Scene.BREAK))
        assertEquals(MascotHabit.DOZE, TimerCheer.habit(Scene.PAUSED))
        assertEquals(MascotHabit.OFFER, TimerCheer.habit(Scene.DONE))
        assertNull(TimerCheer.habit(Scene.IDLE))
    }

    private val config = TimerConfig()

    @Test
    fun timerScenes() {
        val now = 1_000_000L
        assertEquals(Scene.IDLE, TimerCheer.scene(null))
        val running = StudyTimer.start(TimerMode.POMODORO, null, config, now)
        assertEquals(Scene.FOCUS, TimerCheer.scene(running))
        assertEquals(Scene.PAUSED, TimerCheer.scene(StudyTimer.pause(running, now + 60_000)))
        // 集中が終わると休憩、休憩が終わると次の集中を待つ
        val (inBreak, _) = StudyTimer.normalize(running, now + config.focusMinutes * 60_000L + 1_000)
        assertEquals(Scene.BREAK, TimerCheer.scene(inBreak))
        val (waiting, _) = StudyTimer.normalize(running, now + (config.focusMinutes + config.shortBreakMinutes) * 60_000L + 2_000)
        assertEquals(Scene.WAITING, TimerCheer.scene(waiting))
        // カウントダウンの終了
        val countdown = StudyTimer.start(TimerMode.COUNTDOWN, null, config.copy(countdownMinutes = 5), now)
        val (done, _) = StudyTimer.normalize(countdown, now + 5 * 60_000L + 1)
        assertEquals(Scene.DONE, TimerCheer.scene(done))
    }

    @Test
    fun timerMoodIsCalmWhileFocusing() {
        assertEquals(MascotMood.CHEER, TimerCheer.mood(Scene.IDLE))
        assertEquals(MascotMood.IDLE, TimerCheer.mood(Scene.FOCUS))
        assertEquals(MascotMood.CELEBRATE, TimerCheer.mood(Scene.DONE))
    }

    @Test
    fun timerLinesDependOnModeAndSeed() {
        assertNotEquals(TimerCheer.line(Scene.IDLE, TimerMode.POMODORO), TimerCheer.line(Scene.IDLE, TimerMode.STOPWATCH))
        assertNotEquals(TimerCheer.line(Scene.FOCUS, TimerMode.POMODORO, 0), TimerCheer.line(Scene.FOCUS, TimerMode.POMODORO, 1))
        // 負の seed でも落ちない
        assertNotNull(TimerCheer.line(Scene.BREAK, TimerMode.POMODORO, -7))
    }

    // ---- 目標のアドバイス ----

    @Test
    fun goalAdviceChangesWithGoal() {
        val short = GoalAdvice.comment(5)
        val normal = GoalAdvice.comment(10)
        val long = GoalAdvice.comment(90)
        assertNotEquals(short, normal)
        assertNotEquals(normal, long)
        assertEquals(GoalAdvice.comment(11), GoalAdvice.comment(15))
        assertTrue(GoalAdvice.PRESETS.all { it in 1..180 })
    }
}
