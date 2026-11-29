package com.harugon.manalog.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyTimerTest {
    private val min = 60_000L
    private val t0 = 1_800_000_000_000L
    private val config = TimerConfig(focusMinutes = 25, shortBreakMinutes = 5, longBreakMinutes = 15, longBreakEvery = 2, countdownMinutes = 30)

    @Test
    fun stopwatchRecordsRunningSegmentsOnly() {
        var s = StudyTimer.start(TimerMode.STOPWATCH, groupId = 3, config = config, now = t0)
        assertNull(s.phaseTargetMs)
        s = StudyTimer.pause(s, t0 + 10 * min)
        assertFalse(s.isRunning)
        assertEquals(10 * min, s.focusMillis(t0 + 60 * min))
        s = StudyTimer.resume(s, t0 + 15 * min)
        assertEquals(12 * min, s.focusMillis(t0 + 17 * min))
        s = StudyTimer.finish(s, t0 + 20 * min)
        // 一時停止していた5分は記録しない
        assertEquals(listOf(TimeInterval(t0, t0 + 10 * min), TimeInterval(t0 + 15 * min, t0 + 20 * min)), s.segments)
        assertEquals(3L, s.groupId)
    }

    @Test
    fun countdownStopsExactlyAtTargetEvenIfCheckedLate() {
        val s = StudyTimer.start(TimerMode.COUNTDOWN, null, config, t0)
        assertEquals(t0 + 30 * min, StudyTimer.nextDeadline(s))
        val (n, events) = StudyTimer.normalize(s, t0 + 3 * 60 * min) // 3時間後に確認
        assertEquals(listOf(TimerEvent.CountdownDone), events)
        assertTrue(n.completed)
        assertFalse(n.isRunning)
        assertEquals(listOf(TimeInterval(t0, t0 + 30 * min)), n.segments)
        assertEquals(0L, n.remaining(t0 + 3 * 60 * min))
        // 終了後は再開できない
        assertFalse(StudyTimer.resume(n, t0 + 4 * 60 * min).isRunning)
        assertNull(StudyTimer.nextDeadline(n))
    }

    @Test
    fun countdownWithPauseEndsAfterRemainingTime() {
        var s = StudyTimer.start(TimerMode.COUNTDOWN, null, config, t0)
        s = StudyTimer.pause(s, t0 + 10 * min)
        assertEquals(20 * min, s.remaining(t0 + 50 * min))
        s = StudyTimer.resume(s, t0 + 40 * min)
        assertEquals(t0 + 60 * min, StudyTimer.nextDeadline(s))
        val (n, events) = StudyTimer.normalize(s, t0 + 61 * min)
        assertEquals(listOf(TimerEvent.CountdownDone), events)
        assertEquals(30 * min, n.focusMillis(t0 + 61 * min))
    }

    @Test
    fun pomodoroGoesThroughFocusAndBreakAndWaits() {
        val s = StudyTimer.start(TimerMode.POMODORO, 1, config, t0)
        // 25分集中 → 5分休憩
        val (a, e1) = StudyTimer.normalize(s, t0 + 26 * min)
        assertEquals(listOf(TimerEvent.FocusDone(1, 5 * min)), e1)
        assertTrue(a.isBreak)
        assertEquals(t0 + 30 * min, StudyTimer.nextDeadline(a))
        assertEquals(25 * min, a.focusMillis(t0 + 26 * min)) // 休憩中は増えない
        // 休憩が終わったら、次の集中は開始待ち
        val (b, e2) = StudyTimer.normalize(a, t0 + 31 * min)
        assertEquals(listOf(TimerEvent.BreakDone), e2)
        assertTrue(b.isWaitingFocus)
        assertEquals(25 * min, b.remaining(t0 + 40 * min))
        // 1度にまとめて反映しても同じ（集中→休憩→待機）
        val (c, e3) = StudyTimer.normalize(s, t0 + 5 * 60 * min)
        assertEquals(listOf(TimerEvent.FocusDone(1, 5 * min), TimerEvent.BreakDone), e3)
        assertEquals(b, c)
        // 2回目のあとは長い休憩（2回ごと）
        val d = StudyTimer.resume(b, t0 + 40 * min)
        val (e, e4) = StudyTimer.normalize(d, t0 + 66 * min)
        assertEquals(listOf(TimerEvent.FocusDone(2, 15 * min)), e4)
        assertEquals(2, e.round)
        assertEquals(listOf(TimeInterval(t0, t0 + 25 * min), TimeInterval(t0 + 40 * min, t0 + 65 * min)), e.segments)
    }

    @Test
    fun skipBreakStartsNextFocusNow() {
        val s = StudyTimer.start(TimerMode.POMODORO, null, config, t0)
        val inBreak = StudyTimer.normalize(s, t0 + 27 * min).first
        val next = StudyTimer.skipBreak(inBreak, t0 + 27 * min)
        assertFalse(next.isBreak)
        assertTrue(next.isRunning)
        assertEquals(25 * min, next.remaining(t0 + 27 * min))
        assertEquals(t0 + 52 * min, StudyTimer.nextDeadline(next))
    }

    @Test
    fun forgottenStopwatchStopsAtLimit() {
        val s = StudyTimer.start(TimerMode.STOPWATCH, null, config, t0)
        assertEquals(t0 + StudyTimer.MAX_FOCUS_MILLIS, StudyTimer.nextDeadline(s))
        val (n, events) = StudyTimer.normalize(s, t0 + 30 * 60 * min)
        assertEquals(listOf(TimerEvent.LimitReached), events)
        assertTrue(n.completed)
        assertEquals(StudyTimer.MAX_FOCUS_MILLIS, n.focusMillis(t0 + 30 * 60 * min))
    }

    @Test
    fun resumedSegmentsJoinOnlyWhenContiguous() {
        var s = StudyTimer.start(TimerMode.STOPWATCH, null, config, t0)
        s = StudyTimer.pause(s, t0 + 5 * min)
        s = StudyTimer.resume(s, t0 + 5 * min) // すぐ再開
        s = StudyTimer.finish(s, t0 + 9 * min)
        assertEquals(listOf(TimeInterval(t0, t0 + 9 * min)), s.segments)
    }

    @Test
    fun shortSessionsAreNotRecorded() {
        assertTrue(StudyTimer.recordable(listOf(TimeInterval(t0, t0 + 30_000), TimeInterval(t0 + min, t0 + min + 20_000))).isEmpty())
        val ok = StudyTimer.recordable(listOf(TimeInterval(t0 + min, t0 + 2 * min), TimeInterval(t0, t0 + 500)))
        assertEquals(listOf(TimeInterval(t0 + min, t0 + 2 * min)), ok)
    }

    @Test
    fun encodeAndDecode() {
        var s = StudyTimer.start(TimerMode.POMODORO, 42, config, t0)
        s = StudyTimer.normalize(s, t0 + 27 * min).first
        val decoded = StudyTimer.decode(StudyTimer.encode(s))
        assertEquals(s, decoded)
        val sw = StudyTimer.pause(StudyTimer.start(TimerMode.STOPWATCH, null, config, t0), t0 + min)
        assertEquals(sw, StudyTimer.decode(StudyTimer.encode(sw)))
        assertNull(StudyTimer.decode("broken"))
        assertNull(StudyTimer.decode(null))
    }

    @Test
    fun configIsClamped() {
        val c = TimerConfig(focusMinutes = 0, shortBreakMinutes = 999, longBreakMinutes = 5, longBreakEvery = 1, countdownMinutes = 500).normalized()
        assertEquals(1, c.focusMinutes)
        assertEquals(60, c.shortBreakMinutes)
        assertEquals(2, c.longBreakEvery)
        assertEquals(180, c.countdownMinutes)
    }
}
