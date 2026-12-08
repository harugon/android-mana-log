package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.DayStats
import com.harugon.manalog.domain.model.DayStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class StudyWeekTest {

    // 2026-12-08 は火曜日。今週は 12/6（日）から
    private val today = LocalDate.of(2026, 12, 8)

    private fun day(date: LocalDate, seconds: Long, goal: Int = 600, status: DayStatus? = null) = DayStats(
        date = date,
        goalSeconds = goal,
        totalSeconds = seconds,
        manualSeconds = 0,
        apps = emptyList(),
        status = status ?: when {
            date > today -> DayStatus.FUTURE
            seconds >= goal -> DayStatus.ACHIEVED
            date == today -> DayStatus.TODAY
            seconds > 0 -> DayStatus.PARTIAL
            else -> DayStatus.MISSED
        },
        measured = true,
        hasProvisional = false,
        isRestDay = false,
    )

    @Test
    fun weekStartsOnSunday() {
        assertEquals(LocalDate.of(2026, 12, 6), StudyWeek.startOf(today))
        assertEquals(LocalDate.of(2026, 12, 6), StudyWeek.startOf(LocalDate.of(2026, 12, 6)))
        assertEquals(LocalDate.of(2026, 12, 6), StudyWeek.startOf(LocalDate.of(2026, 12, 12)))
        assertEquals(DayOfWeek.SUNDAY, StudyWeek.ORDER.first())
        assertEquals(DayOfWeek.SATURDAY, StudyWeek.ORDER.last())
    }

    @Test
    fun reviewComparesWithSamePeriodOfLastWeek() {
        val seconds = mapOf(
            // 先週：日〜火 は 10+5+0 分、水以降の 60分 は比べない
            LocalDate.of(2026, 11, 29) to 600L,
            LocalDate.of(2026, 11, 30) to 300L,
            LocalDate.of(2026, 12, 2) to 3600L,
            // 今週：日 20分、月 0分、火 12分
            LocalDate.of(2026, 12, 6) to 1200L,
            LocalDate.of(2026, 12, 8) to 720L,
        )
        val r = WeeklyReviewer.review(today) { d -> day(d, seconds[d] ?: 0) }
        assertEquals(3, r.elapsedDays)
        assertEquals(1920L, r.totalSeconds)
        assertEquals(900L, r.previousSeconds)
        assertEquals(1020L, r.diffSeconds)
        assertEquals(WeeklyReview.Trend.UP, r.trend)
        assertEquals(2, r.learningDays)
        assertEquals(2, r.achievedDays)
        assertEquals(LocalDate.of(2026, 12, 6), r.bestDay)
        assertEquals(1200L, r.bestDaySeconds)
        assertEquals(960L, r.averagePerLearningDay)
    }

    @Test
    fun reviewTrendIgnoresTinyDifferenceAndHandlesNewUsers() {
        // 先週の月曜 10分、今週の月曜 10分30秒（差は1分未満）
        val mondays = mapOf(LocalDate.of(2026, 11, 30) to 600L, LocalDate.of(2026, 12, 7) to 630L)
        val same = WeeklyReviewer.review(today) { d -> day(d, mondays[d] ?: 0L) }
        assertEquals(WeeklyReview.Trend.SAME, same.trend)

        val down = WeeklyReviewer.review(today) { d -> day(d, if (d < StudyWeek.startOf(today)) 1200L else 0L) }
        assertEquals(WeeklyReview.Trend.DOWN, down.trend)
        assertNull(down.bestDay)
        assertEquals(0L, down.averagePerLearningDay)

        // 先週はまだ使い始める前
        val fresh = WeeklyReviewer.review(today) { d ->
            if (d < StudyWeek.startOf(today)) day(d, 0, status = DayStatus.BEFORE_START) else day(d, 300)
        }
        assertFalse(fresh.hasPrevious)
        assertEquals(WeeklyReview.Trend.NEW, fresh.trend)
    }

    @Test
    fun heatmapLevelsAreRelativeToGoal() {
        val d = today.minusDays(1)
        assertEquals(StudyHeatmap.BLANK, StudyHeatmap.level(day(today.plusDays(1), 0)))
        assertEquals(StudyHeatmap.BLANK, StudyHeatmap.level(day(d, 0, status = DayStatus.BEFORE_START)))
        assertEquals(0, StudyHeatmap.level(day(d, 0)))
        assertEquals(1, StudyHeatmap.level(day(d, 120)))
        assertEquals(2, StudyHeatmap.level(day(d, 300)))
        assertEquals(3, StudyHeatmap.level(day(d, 600)))
        assertEquals(4, StudyHeatmap.level(day(d, 1200)))
        // 目標が30分の日は、20分でも「半分以上」まで
        assertEquals(2, StudyHeatmap.level(day(d, 1200, goal = 1800)))
    }

    @Test
    fun heatmapRangeCoversWholeWeeksEndingToday() {
        val range = StudyHeatmap.range(today)
        assertEquals(today, range.endInclusive)
        assertEquals(DayOfWeek.SUNDAY, range.start.dayOfWeek)
        assertEquals(LocalDate.of(2026, 8, 30), range.start)
        assertTrue(java.time.temporal.ChronoUnit.WEEKS.between(range.start, StudyWeek.startOf(today)) == (StudyHeatmap.WEEKS - 1).toLong())
    }

    @Test
    fun greetingFollowsTimeOfDay() {
        assertEquals("おはようございます", Greeting.of(7))
        assertEquals("こんにちは", Greeting.of(13))
        assertEquals("こんばんは", Greeting.of(20))
        assertEquals("こんばんは", Greeting.of(2))
    }
}
