package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.logic.GettingStarted.Step
import com.harugon.manalog.ui.common.Format
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GettingStartedTest {

    private val day = 24 * 60 * 60_000L
    private val none = GettingStarted.Input(hasAppsOrGroups = false, hasRecord = false, achievedDays = 0, forestVisited = false)

    @Test
    fun progressFollowsRecords() {
        val empty = GettingStarted.progress(none)
        assertEquals(0, empty.count)
        assertEquals(Step.REGISTER, empty.next)
        assertFalse(empty.allDone)

        // 教科だけ作ってタイマーで記録した（アプリ未登録でも1つ目は完了）
        val p = GettingStarted.progress(none.copy(hasAppsOrGroups = true, hasRecord = true))
        assertEquals(setOf(Step.REGISTER, Step.FIRST_RECORD), p.done)
        assertEquals(Step.GOAL, p.next)
        assertEquals(0.5f, p.ratio, 0.001f)

        // 順番どおりでなくても、上から順に残りを案内する
        val skipped = GettingStarted.progress(none.copy(forestVisited = true))
        assertEquals(Step.REGISTER, skipped.next)

        val all = GettingStarted.progress(GettingStarted.Input(true, true, achievedDays = 1, forestVisited = true))
        assertTrue(all.allDone)
        assertNull(all.next)
    }

    @Test
    fun shownOnlyForNewUsersUntilDismissed() {
        val setup = 1_000_000_000L
        assertTrue(GettingStarted.isVisible(setup, setup, dismissed = false))
        assertTrue(GettingStarted.isVisible(setup, setup + 13 * day, dismissed = false))
        // 使い始めて2週間たった人（アップデートした既存ユーザーを含む）には出さない
        assertFalse(GettingStarted.isVisible(setup, setup + GettingStarted.SHOW_DAYS * day, dismissed = false))
        assertFalse(GettingStarted.isVisible(setup, setup + 1, dismissed = true))
        assertFalse(GettingStarted.isVisible(null, setup, dismissed = false))
    }

    @Test
    fun clockFormat() {
        assertEquals("25:00", Format.clock(25 * 60_000L, roundUp = true))
        // 残り時間は切り上げ、経過時間は切り捨て
        assertEquals("25:00", Format.clock(24 * 60_000L + 59_001, roundUp = true))
        assertEquals("24:59", Format.clock(24 * 60_000L + 59_999))
        assertEquals("1:05:09", Format.clock((3600 + 5 * 60 + 9) * 1000L))
        assertEquals("00:00", Format.clock(-5))
    }
}
