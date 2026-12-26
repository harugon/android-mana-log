package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.logic.StudyRecap.Outcome
import com.harugon.manalog.domain.model.AchievementMode
import com.harugon.manalog.domain.model.DayStatus
import com.harugon.manalog.domain.model.GoalSetting
import com.harugon.manalog.domain.model.ManualSessionData
import com.harugon.manalog.domain.model.StudyGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/** 記録した直後の「できた！」画面の内容 */
class StudyRecapTest {

    private val zone = ZoneId.of("Asia/Tokyo")
    private val setupDate = LocalDate.of(2026, 11, 1)

    /** 木曜日 */
    private val today = LocalDate.of(2026, 11, 12)

    private fun at(date: LocalDate, h: Int, m: Int = 0) = date.atTime(h, m).atZone(zone).toInstant().toEpochMilli()

    private fun session(date: LocalDate, h: Int, minutes: Int, groupId: Long? = null) =
        ManualSessionData(at(date, h), at(date, h), at(date, h) + minutes * 60_000L, null, groupId)

    private fun calc(
        sessions: List<ManualSessionData>,
        now: Long = at(today, 22),
        groups: List<StudyGroup> = emptyList(),
        mode: AchievementMode = AchievementMode.TOTAL,
    ) = StatsCalculator(
        StatsInput(
            zone, now, at(setupDate, 0), emptyList(), sessions, listOf(GoalSetting(setupDate, 600)),
            listOf(TimeInterval(at(setupDate, 0), now)), groups = groups, achievementMode = mode,
        ),
    )

    /** [earlier] まで学習していて、いま [minutes] 分を記録したところ */
    private fun recap(earlier: List<ManualSessionData>, minutes: Int): StudyRecap =
        StudyRecap.of(calc(earlier), calc(earlier + session(today, 20, minutes)), minutes * 60L, "英語", level = 4)

    private fun achieved(vararg daysAgo: Long) = daysAgo.map { session(today.minusDays(it), 9, 12) }

    @Test
    fun reachingTheGoalAddsTodayToTheStreak() {
        val r = recap(achieved(1, 2, 3), 12)
        assertEquals(Outcome.GOAL, r.outcome)
        assertEquals(3, r.streakBefore)
        assertEquals(4, r.streak)
        assertEquals(0f, r.progressBefore)
        assertEquals(1f, r.progressAfter)
        assertEquals("記録する前のマスは、まだ達成になっていないこと", DayStatus.TODAY, r.before.status)
        assertEquals(DayStatus.ACHIEVED, r.week.first { it.date == today }.status)
    }

    @Test
    fun firstAchievementStartsFromZero() {
        val r = recap(emptyList(), 10)
        assertEquals(Outcome.GOAL, r.outcome)
        assertEquals(0, r.streakBefore)
        assertEquals(1, r.streak)
    }

    @Test
    fun recordingAfterTheGoalKeepsTheStreak() {
        val r = recap(achieved(0, 1), 5)
        assertEquals(Outcome.BONUS, r.outcome)
        assertEquals(2, r.streakBefore)
        assertEquals(2, r.streak)
        assertEquals(1f, r.progressBefore)
        assertEquals(17 * 60L, r.after.totalSeconds)
    }

    @Test
    fun shortOfTheGoalShowsHowMuchIsLeft() {
        val r = recap(achieved(1, 2) + session(today, 9, 2), 4)
        assertEquals(Outcome.STEP, r.outcome)
        assertEquals("昨日までの連続はそのまま", 2, r.streak)
        assertEquals(2, r.streakBefore)
        assertEquals(0.2f, r.progressBefore, 0.001f)
        assertEquals(0.6f, r.progressAfter, 0.001f)
        assertEquals(4 * 60L, r.after.remainingSeconds)
    }

    @Test
    fun weekRunsFromSundayAndIncludesToday() {
        val r = recap(emptyList(), 3)
        assertEquals(7, r.week.size)
        assertEquals(DayOfWeek.SUNDAY, r.week.first().date.dayOfWeek)
        assertTrue(r.week.any { it.date == r.today })
    }

    @Test
    fun allGroupsModeWaitsForEveryGroup() {
        val groups = listOf(
            StudyGroup(1, "英語", "blue", emptySet(), listOf(GoalSetting(setupDate, 600)), 0, setupDate),
            StudyGroup(2, "数学", "orange", emptySet(), listOf(GoalSetting(setupDate, 600)), 1, setupDate),
        )
        fun of(before: List<ManualSessionData>, added: ManualSessionData) = StudyRecap.of(
            calc(before, groups = groups, mode = AchievementMode.ALL_GROUPS),
            calc(before + added, groups = groups, mode = AchievementMode.ALL_GROUPS),
            720, "英語", level = 1, allGroupsMode = true,
        )
        val first = of(emptyList(), session(today, 9, 12, groupId = 1))
        assertEquals("もう1つのグループが残っている", Outcome.STEP, first.outcome)
        assertEquals(600L, first.after.remainingSeconds)
        assertEquals(Outcome.GOAL, of(listOf(session(today, 9, 12, groupId = 1)), session(today, 20, 12, groupId = 2)).outcome)
    }

    @Test
    fun wordsNeverBlameAndChangeEachTime() {
        Outcome.entries.forEach { o ->
            val lines = (0..5).map { RecapCheer.line(o, it) }
            assertEquals("言葉が入れ替わること", 3, lines.toSet().size)
            lines.forEach { l -> assertFalse(l, listOf("まだ足りない", "のに", "サボ", "残念").any { it in l }) }
        }
        RecapCheer.line(Outcome.STEP, -1)
    }
}
