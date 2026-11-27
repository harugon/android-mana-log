package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.ManualSessionData
import com.harugon.manalog.domain.model.UsageSessionData
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class LearningPattern(
    /** 対象期間 */
    val from: LocalDate,
    val to: LocalDate,
    /** 学習した日数 */
    val learningDays: Int,
    /** 曜日別の合計秒数 */
    val byWeekday: Map<DayOfWeek, Long>,
    /** 開始時刻（時）別の学習秒数 */
    val byHour: LongArray,
    /** 各日の最初の学習開始時刻（0:00からの分）の中央値。学習日が少ない場合は null */
    val suggestedStartMinute: Int?,
)

/**
 * 学習パターン分析（P1 / F11）。直近14日間の開始時刻・曜日別の傾向を求める。
 */
object PatternAnalyzer {
    const val DAYS = 14
    const val MIN_LEARNING_DAYS = 5

    fun analyze(
        today: LocalDate,
        zone: ZoneId,
        usage: List<UsageSessionData>,
        manual: List<ManualSessionData>,
    ): LearningPattern {
        val from = today.minusDays(DAYS - 1L)
        val fromMs = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val toMs = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val intervals = (usage.map { TimeInterval(it.start, it.end) } + manual.map { TimeInterval(it.start, it.end) })
        val union = Intervals.union(Intervals.clip(intervals, TimeInterval(fromMs, toMs)), gapMillis = 60_000)

        val byWeekday = DayOfWeek.entries.associateWith { 0L }.toMutableMap()
        val byHour = LongArray(24)
        val firstStart = HashMap<LocalDate, Int>()
        for (iv in union) {
            val z = Instant.ofEpochMilli(iv.start).atZone(zone)
            val date = z.toLocalDate()
            val sec = iv.durationMillis / 1000
            byWeekday[date.dayOfWeek] = byWeekday.getValue(date.dayOfWeek) + sec
            byHour[z.hour] += sec
            val minute = z.hour * 60 + z.minute
            firstStart[date] = minOf(firstStart[date] ?: Int.MAX_VALUE, minute)
        }
        val learningDays = firstStart.size
        val suggestion = if (learningDays >= MIN_LEARNING_DAYS) {
            val sorted = firstStart.values.sorted()
            val median = if (sorted.size % 2 == 1) sorted[sorted.size / 2] else (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2
            // 15分単位に丸める
            (median / 15) * 15
        } else {
            null
        }
        return LearningPattern(from, today, learningDays, byWeekday, byHour, suggestion)
    }
}
