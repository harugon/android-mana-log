package com.harugon.manalog.domain.logic

import com.harugon.manalog.data.prefs.LiveSessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveSessionPlannerTest {
    private val min = 60_000L
    private val start = 1_000_000_000L
    private fun state(lastTotal: Long = 0, lastProgressAt: Long = start) = LiveSessionState(start, "a", lastTotal, lastProgressAt)

    @Test
    fun justStartedIsRunningAndChecksNearGoal() {
        val p = LiveSessionPlanner.plan(state(), start + min, todaySeconds = 360, goalSeconds = 600, hasOpenSession = false)
        assertNull(p.end)
        assertTrue(p.running)
        assertEquals(240L, p.remainingSeconds)
        // 残り4分 + 1分後に再判定
        assertEquals(5 * min, p.nextCheckDelayMillis)
    }

    @Test
    fun achievedEndsSession() {
        val p = LiveSessionPlanner.plan(state(), start + 10 * min, todaySeconds = 600, goalSeconds = 600, hasOpenSession = true)
        assertEquals(LiveSessionPlanner.End.ACHIEVED, p.end)
        assertNull(p.nextState)
    }

    @Test
    fun noProgressBecomesPausedThenEnds() {
        val paused = LiveSessionPlanner.plan(state(lastTotal = 120), start + 30 * min, todaySeconds = 120, goalSeconds = 600, hasOpenSession = false)
        assertNull(paused.end)
        assertFalse(paused.running)
        assertEquals(15 * min, paused.nextCheckDelayMillis)

        val idle = LiveSessionPlanner.plan(state(lastTotal = 120), start + 61 * min, todaySeconds = 120, goalSeconds = 600, hasOpenSession = false)
        assertEquals(LiveSessionPlanner.End.IDLE, idle.end)
    }

    @Test
    fun progressKeepsRunningAndUpdatesState() {
        val p = LiveSessionPlanner.plan(state(lastTotal = 120), start + 40 * min, todaySeconds = 300, goalSeconds = 600, hasOpenSession = false)
        assertTrue(p.running)
        assertEquals(300L, p.nextState!!.lastTotalSeconds)
        assertEquals(start + 40 * min, p.nextState!!.lastProgressAt)
    }

    @Test
    fun openSessionCountsAsProgress() {
        val p = LiveSessionPlanner.plan(state(lastTotal = 120), start + 50 * min, todaySeconds = 120, goalSeconds = 600, hasOpenSession = true)
        assertTrue(p.running)
    }

    @Test
    fun expiresAfterMaxDuration() {
        val p = LiveSessionPlanner.plan(state(), start + 4 * 60 * min + 1, todaySeconds = 100, goalSeconds = 600, hasOpenSession = true)
        assertEquals(LiveSessionPlanner.End.EXPIRED, p.end)
    }
}
