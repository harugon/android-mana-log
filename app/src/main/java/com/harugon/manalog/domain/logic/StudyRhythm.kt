package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.ManualSessionData
import com.harugon.manalog.domain.model.UsageSessionData
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 学習リズム：その人が「いつも勉強を始める時刻」（平日・休日別、0:00からの分）。
 * 通知を、決まった時間帯ではなく本人の習慣の時刻に合わせるために使う。
 * null は「まだわからない」または「日によって大きくばらつく」。
 */
data class StudyRhythm(
    val weekdayStart: Int?,
    val weekendStart: Int?,
    /** 判定に使った学習日数（平日・休日の合計） */
    val sampleDays: Int,
) {
    val isKnown: Boolean get() = weekdayStart != null || weekendStart != null

    fun usualStart(date: LocalDate): Int? = if (StudyRhythmAnalyzer.isWeekend(date)) weekendStart else weekdayStart

    companion object {
        val UNKNOWN = StudyRhythm(null, null, 0)
    }
}

/**
 * 学習リズムの算出（Android 非依存）。
 * 直近 [LOOKBACK_DAYS] 日（今日を除く）の記録（自動計測・手動記録・タイマー）から、各日の最初の開始時刻を集めて
 * 平日・休日ごとの中央値を求める。使うのは端末内の学習記録だけで、画面のオン/オフや登録していないアプリの情報は使わない。
 */
object StudyRhythmAnalyzer {
    const val LOOKBACK_DAYS = 28

    /** 平日・休日それぞれ、この日数以上の記録があればその種類だけで判定する */
    const val MIN_DAYS_PER_TYPE = 4

    /** 種類別に足りないときは、全体でこの日数以上あれば全体の中央値を使う */
    const val MIN_DAYS_TOTAL = 5

    /** これより短い記録は「最初の開始」に数えない（うっかり開いただけの起動を除く） */
    const val MIN_SESSION_MILLIS = 2 * 60_000L

    /** 開始時刻のばらつき（四分位範囲）がこれを超える場合は「決まった時間がない」とみなす */
    const val MAX_SPREAD_MINUTES = 180

    /** 通知はいつもの時刻のこの分数前に出す（そろそろ、の合図） */
    const val LEAD_MINUTES = 5

    fun isWeekend(date: LocalDate): Boolean = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY

    fun analyze(
        today: LocalDate,
        zone: ZoneId,
        usage: List<UsageSessionData>,
        manual: List<ManualSessionData>,
    ): StudyRhythm {
        val from = today.minusDays(LOOKBACK_DAYS.toLong())
        val fromMs = from.atStartOfDay(zone).toInstant().toEpochMilli()
        // 今日の記録は含めない（今日の途中で目安が動かないように）
        val toMs = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val intervals = usage.map { TimeInterval(it.start, it.end) } + manual.map { TimeInterval(it.start, it.end) }
        val union = Intervals.union(Intervals.clip(intervals, TimeInterval(fromMs, toMs)), gapMillis = 60_000)

        val firstStart = HashMap<LocalDate, Int>()
        for (iv in union) {
            if (iv.durationMillis < MIN_SESSION_MILLIS) continue
            val z = Instant.ofEpochMilli(iv.start).atZone(zone)
            val minute = z.hour * 60 + z.minute
            firstStart.merge(z.toLocalDate(), minute, ::minOf)
        }
        val weekday = firstStart.filterKeys { !isWeekend(it) }.values.toList()
        val weekend = firstStart.filterKeys { isWeekend(it) }.values.toList()
        // 平日・休日の記録が足りないほうは、全体の目安で補う（全体もばらつくなら null）
        val overall = typical(firstStart.values.toList(), MIN_DAYS_TOTAL)
        return StudyRhythm(
            weekdayStart = typical(weekday, MIN_DAYS_PER_TYPE) ?: overall,
            weekendStart = typical(weekend, MIN_DAYS_PER_TYPE) ?: overall,
            sampleDays = firstStart.size,
        )
    }

    /** 十分な日数があり、ばらつきが小さければ中央値（5分単位） */
    private fun typical(minutes: List<Int>, minDays: Int): Int? {
        if (minutes.size < minDays) return null
        val sorted = minutes.sorted()
        val q1 = sorted[sorted.size / 4]
        val q3 = sorted[(sorted.size * 3 / 4).coerceAtMost(sorted.lastIndex)]
        if (q3 - q1 > MAX_SPREAD_MINUTES) return null
        val n = sorted.size
        val median = if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) / 2
        return median / 5 * 5
    }

    /**
     * 次に「いつもの時間」の通知を判定する時刻（いつもの時刻の [LEAD_MINUTES] 分前）。
     * 今日はもう勉強した・すでに知らせた場合は翌日以降。わからない場合は null。
     */
    fun nextReminderAt(rhythm: StudyRhythm, now: Long, zone: ZoneId, todayDone: Boolean): Long? {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        for (offset in 0L..7L) {
            if (offset == 0L && todayDone) continue
            val date = today.plusDays(offset)
            val usual = rhythm.usualStart(date) ?: continue
            val at = date.atStartOfDay(zone).plusMinutes((usual - LEAD_MINUTES).coerceAtLeast(0).toLong()).toInstant().toEpochMilli()
            if (at > now) return at
        }
        return null
    }
}
