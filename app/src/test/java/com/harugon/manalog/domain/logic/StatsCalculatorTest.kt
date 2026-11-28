package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.AchievementMode
import com.harugon.manalog.domain.model.DayStatus
import com.harugon.manalog.domain.model.StudyGroup
import com.harugon.manalog.domain.model.GoalSetting
import com.harugon.manalog.domain.model.ManualSessionData
import com.harugon.manalog.domain.model.UsageSessionData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class StatsCalculatorTest {

    private val zone = ZoneId.of("Asia/Tokyo")
    private val setupDate = LocalDate.of(2026, 11, 1)
    private val min = 60_000L

    private fun at(date: LocalDate, h: Int, m: Int = 0) = date.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private fun usage(pkg: String, start: Long, end: Long, q: SessionQuality = SessionQuality.CLOSED) =
        UsageSessionData(0, pkg, start, end, q)

    private fun fullCoverage(now: Long) = listOf(TimeInterval(at(setupDate, 0), now))

    private fun input(
        now: Long,
        usage: List<UsageSessionData> = emptyList(),
        manual: List<ManualSessionData> = emptyList(),
        goals: List<GoalSetting> = listOf(GoalSetting(setupDate, 600)),
        coverage: List<TimeInterval> = fullCoverage(now),
        rest: Set<LocalDate> = emptySet(),
        groups: List<StudyGroup> = emptyList(),
        mode: AchievementMode = AchievementMode.TOTAL,
    ) = StatsInput(zone, now, at(setupDate, 0), usage, manual, goals, coverage, rest, groups = groups, achievementMode = mode)

    private val english = StudyGroup(1, "英語", "blue", setOf("duo", "anki"), listOf(GoalSetting(setupDate, 600)), 0, setupDate)
    private val license = StudyGroup(2, "資格", "orange", setOf("quiz"), listOf(GoalSetting(setupDate, 900)), 1, setupDate)

    @Test
    fun groupsSumAnyMemberAppAndGroupManual() {
        val d = LocalDate.of(2026, 11, 10)
        val calc = StatsCalculator(
            input(
                now = at(d, 22),
                usage = listOf(usage("duo", at(d, 9), at(d, 9, 4)), usage("anki", at(d, 12), at(d, 12, 3)), usage("quiz", at(d, 20), at(d, 20, 5))),
                manual = listOf(ManualSessionData(1, at(d, 21), at(d, 21, 3), "単語帳", groupId = 1), ManualSessionData(2, at(d, 21, 30), at(d, 21, 40), null)),
                groups = listOf(english, license),
            )
        )
        val day = calc.day(d)
        val en = day.groups.first { it.groupId == 1L }
        val li = day.groups.first { it.groupId == 2L }
        assertEquals(600L, en.seconds) // Duolingo 4分 + Anki 3分 + 手動3分（どのアプリでも合計）
        assertTrue(en.achieved)
        assertEquals(300L, li.seconds)
        assertFalse(li.achieved)
        // 合計モード：全体 25分 >= 10分 で達成
        assertEquals(DayStatus.ACHIEVED, day.status)
    }

    @Test
    fun allGroupsModeRequiresEveryGroup() {
        val d = LocalDate.of(2026, 11, 10)
        val usage = listOf(usage("duo", at(d, 9), at(d, 9, 12)), usage("quiz", at(d, 20), at(d, 20, 5)))
        val calc = StatsCalculator(input(now = at(d.plusDays(1), 12), usage = usage, groups = listOf(english, license), mode = AchievementMode.ALL_GROUPS))
        val day = calc.day(d)
        assertEquals("資格が未達なので未達", DayStatus.PARTIAL, day.status)
        // 進み具合の目標：今日17分 + 資格の残り10分
        assertEquals(17 * 60 + 600, day.progressGoalSeconds)
        assertEquals(600L, day.remainingSeconds)

        val done = StatsCalculator(
            input(now = at(d.plusDays(1), 12), usage = usage + usage("quiz", at(d, 21), at(d, 21, 10)), groups = listOf(english, license), mode = AchievementMode.ALL_GROUPS)
        )
        assertEquals(DayStatus.ACHIEVED, done.day(d).status)
        assertEquals(0L, done.day(d).remainingSeconds)
    }

    @Test
    fun allGroupsModeWithoutGroupsFallsBackToTotal() {
        val d = LocalDate.of(2026, 11, 10)
        val calc = StatsCalculator(input(now = at(d, 22), usage = listOf(usage("a", at(d, 9), at(d, 9, 10))), mode = AchievementMode.ALL_GROUPS))
        assertEquals(DayStatus.ACHIEVED, calc.day(d).status)
    }

    @Test
    fun groupGoalChangeAndCreatedDate() {
        val d = LocalDate.of(2026, 11, 10)
        val g = english.copy(goals = listOf(GoalSetting(d, 300), GoalSetting(d.plusDays(1), 1200)), createdDate = d)
        val calc = StatsCalculator(input(now = at(d.plusDays(1), 22), groups = listOf(g)))
        assertTrue("作成前の日は集計しない", calc.day(d.minusDays(1)).groups.isEmpty())
        assertEquals(300, calc.day(d).groups.single().goalSeconds)
        assertEquals(1200, calc.day(d.plusDays(1)).groups.single().goalSeconds)
    }

    @Test
    fun groupStreakCountsConsecutiveDays() {
        val d8 = LocalDate.of(2026, 11, 8)
        val sessions = (0..2).map { i -> val d = d8.plusDays(i.toLong()); usage("duo", at(d, 9), at(d, 9, 10)) } // 8,9,10日に英語達成
        val calc = StatsCalculator(input(now = at(d8.plusDays(3), 12), usage = sessions, groups = listOf(english, license)))
        val streaks = calc.groupStreaks()
        assertEquals(3, streaks[1L]) // 今日（11日）は未達でも当日中は保持
        assertEquals(0, streaks[2L])
    }

    @Test
    fun t01_twoAppsReachGoal() {
        val d = LocalDate.of(2026, 11, 10)
        val calc = StatsCalculator(
            input(
                now = at(d, 22),
                usage = listOf(usage("a", at(d, 9), at(d, 9, 6)), usage("b", at(d, 12), at(d, 12, 4))),
            )
        )
        val day = calc.day(d)
        assertEquals(600L, day.totalSeconds)
        assertEquals(DayStatus.ACHIEVED, day.status)
        assertEquals(2, day.apps.size)
    }

    @Test
    fun t03_sessionAcrossMidnightIsSplit() {
        val d = LocalDate.of(2026, 11, 10)
        val start = at(d, 23, 58)
        val end = start + 5 * min
        val calc = StatsCalculator(input(now = at(d.plusDays(1), 12), usage = listOf(usage("a", start, end))))
        assertEquals(120L, calc.day(d).totalSeconds)
        assertEquals(180L, calc.day(d.plusDays(1)).totalSeconds)
    }

    @Test
    fun t05_overlapsAreUnionedIncludingManual() {
        val d = LocalDate.of(2026, 11, 10)
        val calc = StatsCalculator(
            input(
                now = at(d, 22),
                usage = listOf(usage("a", at(d, 9), at(d, 9, 10)), usage("b", at(d, 9, 5), at(d, 9, 15))),
                manual = listOf(ManualSessionData(1, at(d, 9, 12), at(d, 9, 20), "単語")),
            )
        )
        val day = calc.day(d)
        assertEquals(20 * 60L, day.totalSeconds)
        // アプリ別の合計は総時間と一致しない場合がある
        assertEquals(20 * 60L, day.apps.sumOf { it.seconds })
        assertEquals(8 * 60L, day.manualSeconds)
    }

    @Test
    fun t07_noCoverageIsUnmeasuredButManualCanAchieve() {
        val d = LocalDate.of(2026, 11, 10)
        val now = at(d.plusDays(3), 12)
        val noCov = StatsCalculator(input(now = now, coverage = emptyList()))
        assertEquals(DayStatus.UNMEASURED, noCov.day(d).status)

        val withManual = StatsCalculator(
            input(now = now, coverage = emptyList(), manual = listOf(ManualSessionData(1, at(d, 20), at(d, 20, 15), null)))
        )
        assertEquals(DayStatus.ACHIEVED, withManual.day(d).status)
    }

    @Test
    fun measuredDayWithoutStudyIsMissed() {
        val d = LocalDate.of(2026, 11, 10)
        val calc = StatsCalculator(input(now = at(d.plusDays(1), 12)))
        assertEquals(DayStatus.MISSED, calc.day(d).status)
        assertTrue(calc.day(d).measured)
    }

    @Test
    fun beforeSetupAndFuture() {
        val calc = StatsCalculator(input(now = at(LocalDate.of(2026, 11, 10), 12)))
        assertEquals(DayStatus.BEFORE_START, calc.day(LocalDate.of(2026, 10, 31)).status)
        assertEquals(DayStatus.FUTURE, calc.day(LocalDate.of(2026, 11, 11)).status)
    }

    @Test
    fun t11_streakKeptDuringTodayAndBrokenAfterConfirmedMiss() {
        val d8 = LocalDate.of(2026, 11, 8)
        val sessions = (0..2).map { i -> val d = d8.plusDays(i.toLong()); usage("a", at(d, 9), at(d, 9, 15)) } // 8,9,10日に達成

        // 11日の昼：今日は未達だが昨日までの3日を保持
        val noon11 = StatsCalculator(input(now = at(d8.plusDays(3), 12), usage = sessions))
        val s1 = noon11.streak()
        assertEquals(3, s1.current)
        assertEquals(3, s1.currentBeforeToday)
        assertEquals(DayStatus.TODAY, noon11.day(d8.plusDays(3)).status)

        // 12日：11日が確定未達となり途切れる
        val day12 = StatsCalculator(input(now = at(d8.plusDays(4), 12), usage = sessions))
        assertEquals(0, day12.streak().current)
        assertEquals(3, day12.streak().longest)

        // 今日達成すれば今日を含める
        val today = StatsCalculator(
            input(now = at(d8.plusDays(3), 22), usage = sessions + usage("a", at(d8.plusDays(3), 20), at(d8.plusDays(3), 20, 10)))
        )
        assertEquals(4, today.streak().current)
        assertEquals(3, today.streak().longestBeforeToday)
    }

    @Test
    fun unmeasuredDayIsPendingUntilEndOfNextDay() {
        val d8 = LocalDate.of(2026, 11, 8)
        val sessions = listOf(usage("a", at(d8, 9), at(d8, 9, 15)))
        // 9日は計測区間なし（権限喪失）
        val cov = listOf(TimeInterval(at(setupDate, 0), at(d8.plusDays(1), 0)), TimeInterval(at(d8.plusDays(2), 0), Long.MAX_VALUE))

        val on10 = StatsCalculator(input(now = at(d8.plusDays(2), 12), usage = sessions, coverage = cov))
        assertEquals(DayStatus.UNMEASURED, on10.day(d8.plusDays(1)).status)
        val st = on10.streak()
        assertEquals(1, st.current)
        assertTrue(st.hasPendingDay)

        val on11 = StatsCalculator(input(now = at(d8.plusDays(3), 12), usage = sessions, coverage = cov))
        assertEquals(0, on11.streak().current)
    }

    @Test
    fun t12_goalChangeAppliesFromEffectiveDate() {
        val d = LocalDate.of(2026, 11, 10)
        val goals = listOf(GoalSetting(setupDate, 600), GoalSetting(d.plusDays(1), 1200))
        val sessions = listOf(usage("a", at(d, 9), at(d, 9, 15)), usage("a", at(d.plusDays(1), 9), at(d.plusDays(1), 9, 15)))
        val calc = StatsCalculator(input(now = at(d.plusDays(1), 22), usage = sessions, goals = goals))
        assertEquals(600, calc.day(d).goalSeconds)
        assertEquals(DayStatus.ACHIEVED, calc.day(d).status)
        assertEquals(1200, calc.day(d.plusDays(1)).goalSeconds)
        assertEquals(DayStatus.TODAY, calc.day(d.plusDays(1)).status)
    }

    @Test
    fun restDayKeepsStreakWithoutCounting() {
        val d8 = LocalDate.of(2026, 11, 8)
        val sessions = listOf(usage("a", at(d8, 9), at(d8, 9, 15)), usage("a", at(d8.plusDays(2), 9), at(d8.plusDays(2), 9, 15)))
        val calc = StatsCalculator(input(now = at(d8.plusDays(2), 22), usage = sessions, rest = setOf(d8.plusDays(1))))
        assertEquals(DayStatus.REST, calc.day(d8.plusDays(1)).status)
        assertEquals(2, calc.streak().current)
        assertEquals(2, calc.streak().achievedDays)
    }

    @Test
    fun consecutiveMissedDays() {
        val d = LocalDate.of(2026, 11, 10)
        val calc = StatsCalculator(input(now = at(d, 12), usage = listOf(usage("a", at(LocalDate.of(2026, 11, 5), 9), at(LocalDate.of(2026, 11, 5), 9, 20)))))
        // 6,7,8,9日が確定未達
        assertEquals(4, calc.streak().consecutiveMissedDays)
    }

    @Test
    fun provisionalFlag() {
        val d = LocalDate.of(2026, 11, 10)
        val calc = StatsCalculator(input(now = at(d, 9, 30), usage = listOf(usage("a", at(d, 9), at(d, 9, 30), SessionQuality.OPEN))))
        assertTrue(calc.day(d).hasProvisional)
        assertFalse(calc.day(d.minusDays(1)).hasProvisional)
    }
}
