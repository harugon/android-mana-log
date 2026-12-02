package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.GoalSetting
import com.harugon.manalog.domain.model.ManualSessionData
import com.harugon.manalog.domain.model.UsageSessionData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class StudyRhythmTest {

    private val zone = ZoneId.of("Asia/Tokyo")
    /** 2026-12-02 は水曜日 */
    private val today = LocalDate.of(2026, 12, 2)
    private val min = 60_000L

    private fun at(date: LocalDate, h: Int, m: Int = 0) = date.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private fun usage(start: Long, minutes: Int) = UsageSessionData(0, "anki", start, start + minutes * min, SessionQuality.CLOSED)
    private fun pastDays(n: Int) = (1..n).map { today.minusDays(it.toLong()) }

    /** 平日は 20時台、休日は 9時台に始める人（少しずつずれる） */
    private fun regularLearner(): List<UsageSessionData> = pastDays(21).mapIndexed { i, d ->
        val jitter = (i % 3) * 10 // 0, 10, 20 分
        if (StudyRhythmAnalyzer.isWeekend(d)) usage(at(d, 9, 20 + jitter), 15) else usage(at(d, 20, jitter), 15)
    }

    @Test
    fun weekdayAndWeekendAreSeparate() {
        val r = StudyRhythmAnalyzer.analyze(today, zone, regularLearner(), emptyList())
        assertEquals(20 * 60 + 10, r.weekdayStart)
        assertEquals(9 * 60 + 30, r.weekendStart)
        assertEquals(21, r.sampleDays)
        assertEquals(20 * 60 + 10, r.usualStart(today))
        assertEquals(9 * 60 + 30, r.usualStart(LocalDate.of(2026, 12, 5))) // 土曜日
    }

    @Test
    fun shortAccidentalOpensAndTodayAreIgnored() {
        // 毎朝7時に30秒だけ開いてしまう（うっかり起動）、今日は6時に勉強した
        val noise = pastDays(21).map { d -> UsageSessionData(0, "duo", at(d, 7), at(d, 7) + 30_000, SessionQuality.CLOSED) }
        val todaySession = usage(at(today, 6), 30)
        val r = StudyRhythmAnalyzer.analyze(today, zone, regularLearner() + noise + todaySession, emptyList())
        assertEquals(20 * 60 + 10, r.weekdayStart)
    }

    @Test
    fun manualAndTimerRecordsCount() {
        // アプリを使わず、タイマー（手動記録）だけで毎晩21時に勉強する人
        val manual = pastDays(10).map { d -> ManualSessionData(0, at(d, 21), at(d, 21, 30), null, fromTimer = true) }
        val r = StudyRhythmAnalyzer.analyze(today, zone, emptyList(), manual)
        assertEquals(21 * 60, r.weekdayStart)
        assertEquals(21 * 60, r.weekendStart)
    }

    @Test
    fun notEnoughDaysIsUnknown() {
        val few = pastDays(4).map { d -> usage(at(d, 20), 15) }
        val r = StudyRhythmAnalyzer.analyze(today, zone, few, emptyList())
        assertFalse(r.isKnown)
        assertEquals(4, r.sampleDays)
    }

    @Test
    fun irregularLearnerIsUnknown() {
        // 朝・昼・夜とばらばら（四分位範囲が3時間を超える）
        val hours = listOf(7, 13, 21, 8, 22, 12, 19, 6, 23, 14, 9, 20, 15, 7)
        val sessions = pastDays(hours.size).mapIndexed { i, d -> usage(at(d, hours[i]), 15) }
        val r = StudyRhythmAnalyzer.analyze(today, zone, sessions, emptyList())
        assertNull(r.weekdayStart)
        assertNull(r.weekendStart)
        assertTrue(r.sampleDays >= StudyRhythmAnalyzer.MIN_DAYS_TOTAL)
    }

    @Test
    fun fewWeekendDaysFallBackToOverall() {
        // 平日だけ（土日は2日）：休日は全体の目安で補う
        val sessions = pastDays(14).filter { !StudyRhythmAnalyzer.isWeekend(it) }.map { d -> usage(at(d, 19, 30), 20) } +
            usage(at(LocalDate.of(2026, 11, 29), 19, 30), 20) // 日曜
        val r = StudyRhythmAnalyzer.analyze(today, zone, sessions, emptyList())
        assertEquals(19 * 60 + 30, r.weekdayStart)
        assertEquals(19 * 60 + 30, r.weekendStart)
    }

    @Test
    fun nextReminderIsJustBeforeUsualTime() {
        val r = StudyRhythm(weekdayStart = 20 * 60 + 10, weekendStart = 9 * 60 + 30, sampleDays = 21)
        // 水曜 12:00 → 今日の 20:05
        assertEquals(at(today, 20, 5), StudyRhythmAnalyzer.nextReminderAt(r, at(today, 12), zone, todayDone = false))
        // 今日はもう勉強した → 木曜の 20:05
        assertEquals(at(today.plusDays(1), 20, 5), StudyRhythmAnalyzer.nextReminderAt(r, at(today, 12), zone, todayDone = true))
        // 金曜 21:00 → 土曜（休日）の 9:25
        val friday = LocalDate.of(2026, 12, 4)
        assertEquals(at(friday.plusDays(1), 9, 25), StudyRhythmAnalyzer.nextReminderAt(r, at(friday, 21), zone, todayDone = false))
        assertNull(StudyRhythmAnalyzer.nextReminderAt(StudyRhythm.UNKNOWN, at(today, 12), zone, todayDone = false))
    }

    @Test
    fun idleDaysCountOnlyDaysWithoutAnyStudy() {
        val setup = today.minusDays(20)
        val now = at(today, 12)
        fun calc(usage: List<UsageSessionData>, rest: Set<LocalDate> = emptySet()) = StatsCalculator(
            StatsInput(
                zone, now, at(setup, 0), usage, emptyList(), listOf(GoalSetting(setup, 600)),
                listOf(TimeInterval(at(setup, 0), now)), rest,
            ),
        )
        // 5日前に少しだけ（未達）学習、それ以降は何もしていない
        val partial = listOf(usage(at(today.minusDays(5), 20), 3))
        assertEquals(4, calc(partial).idleDays())
        // 休息日は数えずに飛ばす
        assertEquals(3, calc(partial, rest = setOf(today.minusDays(2))).idleDays())
        // 昨日少しでも学習していれば 0（連続記録の「未達」とは別に数える）
        assertEquals(0, calc(partial + usage(at(today.minusDays(1), 21), 2)).idleDays())
    }
}
