package com.harugon.manalog.domain.logic

/**
 * 半開区間 [start, end)（UTCのepoch milliseconds）。
 */
data class TimeInterval(val start: Long, val end: Long) {
    val durationMillis: Long get() = (end - start).coerceAtLeast(0)
    val isEmpty: Boolean get() = end <= start
}

/**
 * 区間演算ユーティリティ。総学習時間は区間の和集合で計算し、二重加算しない（仕様 5.2）。
 */
object Intervals {

    /** 重なる区間・隣接区間（gapMillis以下の隙間）を結合した和集合を返す。結果は開始時刻順。 */
    fun union(intervals: Iterable<TimeInterval>, gapMillis: Long = 0): List<TimeInterval> {
        val sorted = intervals.filterNot { it.isEmpty }.sortedBy { it.start }
        if (sorted.isEmpty()) return emptyList()
        val result = ArrayList<TimeInterval>(sorted.size)
        var curStart = sorted[0].start
        var curEnd = sorted[0].end
        for (i in 1 until sorted.size) {
            val iv = sorted[i]
            if (iv.start <= curEnd + gapMillis) {
                if (iv.end > curEnd) curEnd = iv.end
            } else {
                result += TimeInterval(curStart, curEnd)
                curStart = iv.start
                curEnd = iv.end
            }
        }
        result += TimeInterval(curStart, curEnd)
        return result
    }

    /** 区間を [range.start, range.end) に切り詰める。範囲外は除外。 */
    fun clip(intervals: Iterable<TimeInterval>, range: TimeInterval): List<TimeInterval> =
        intervals.mapNotNull { iv ->
            val s = maxOf(iv.start, range.start)
            val e = minOf(iv.end, range.end)
            if (e > s) TimeInterval(s, e) else null
        }

    /** 和集合の合計ミリ秒。 */
    fun totalMillis(intervals: Iterable<TimeInterval>): Long =
        union(intervals).sumOf { it.durationMillis }

    /** range のうち、covered で覆われていない部分の合計ミリ秒。 */
    fun uncoveredMillis(covered: Iterable<TimeInterval>, range: TimeInterval): Long {
        if (range.isEmpty) return 0
        val coveredInRange = totalMillis(clip(covered, range))
        return range.durationMillis - coveredInRange
    }
}
