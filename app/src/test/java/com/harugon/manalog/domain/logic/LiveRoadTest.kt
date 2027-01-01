package com.harugon.manalog.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveRoadTest {
    private val minute = 60_000L
    private fun at(today: Long, goal: Long, running: Boolean = true, since: Long = 10 * minute) = LiveRoad.of(running, today, goal - today, since)

    @Test
    fun walksTowardTheGoalButArrivesOnlyWhenAchieved() {
        val positions = (0L until 1200L step 10).map { at(it, 1200).position }
        assertEquals(0, positions.first())
        assertEquals("後戻りしない", positions.sorted(), positions)
        assertEquals("半分で真ん中の節目", LiveRoad.MILESTONES[1], at(600, 1200).position)
        assertTrue("達成するまでゴールに着かない", at(1199, 1200).position < LiveRoad.LENGTH)
    }

    @Test
    fun sceneFollowsTheStudy() {
        assertEquals(LiveRoad.Scene.DEPART, at(0, 1200, since = 0).scene)
        assertEquals(LiveRoad.Scene.WALK, at(300, 1200).scene)
        assertEquals(LiveRoad.Scene.ALMOST, at(1100, 1200).scene)
        assertEquals("途中から始めて、もうあと少しのとき", LiveRoad.Scene.ALMOST, at(1100, 1200, since = 0).scene)
        assertEquals(LiveRoad.Scene.RESTING, at(300, 1200, running = false).scene)
        assertEquals("あと12分、一緒にがんばろう！", at(480, 1200).text)
    }

    @Test
    fun neverBlamesAndNeverShowsAStaleNumberWhileResting() {
        for (running in listOf(true, false)) for (today in 0L until 3600L step 60) {
            val v = at(today, 3600, running)
            for (word in listOf("まだ", "なのに", "サボ", "遅れ", "だめ", "失敗")) assertFalse(v.text, word in v.text)
            if (!running) assertFalse("止まっているあいだは数字を出さない", v.text.any { it.isDigit() })
        }
    }

    @Test
    fun updatesExactlyWhenTheShownMinutesChange() {
        for (remaining in 16L..7200L step 7) {
            val shown = LiveRoad.shownMinutes(remaining)
            val later = remaining - LiveRoad.nextStepMillis(remaining) / 1000
            if (later <= 0) continue
            assertTrue("残り$remaining: $shown のまま", LiveRoad.shownMinutes(later) < shown)
            assertTrue("実際の残りより短く言わない", shown * 60 >= remaining)
        }
        // 60分の目標でも、更新は24回まで
        var left = 3600L
        var updates = 0
        while (left > 0) {
            left -= LiveRoad.nextStepMillis(left) / 1000
            updates++
        }
        assertTrue("$updates 回", updates <= 25)
    }
}
