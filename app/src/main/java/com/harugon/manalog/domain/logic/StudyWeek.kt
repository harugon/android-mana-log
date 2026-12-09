package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.DayStats
import com.harugon.manalog.domain.model.DayStatus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** 週の区切り（日曜はじまり）。ホーム・カレンダー・分析で同じ区切りを使う */
object StudyWeek {
    val FIRST_DAY: DayOfWeek = DayOfWeek.SUNDAY

    /** 日曜〜土曜の並び */
    val ORDER: List<DayOfWeek> = (0L..6L).map { FIRST_DAY.plus(it) }

    fun startOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(FIRST_DAY))
}

/**
 * 今週のふりかえり。今週（日曜〜今日）と、先週の同じ期間（日曜〜同じ曜日）を比べる。
 * 週の途中でも公平に比べられるよう、先週は「同じ曜日まで」で区切る。
 */
data class WeeklyReview(
    val weekStart: LocalDate,
    /** 今週の経過日数（今日を含む、1〜7） */
    val elapsedDays: Int,
    val totalSeconds: Long,
    /** 先週の同じ期間の学習時間 */
    val previousSeconds: Long,
    /** 先週の同じ期間に、比べられる日（利用開始後の日）があったか */
    val hasPrevious: Boolean,
    val achievedDays: Int,
    /** 少しでも学習した日 */
    val learningDays: Int,
    /** 今週いちばん学習した日（学習がなければ null） */
    val bestDay: LocalDate?,
    val bestDaySeconds: Long,
) {
    val diffSeconds: Long get() = totalSeconds - previousSeconds

    /** 学習した日の1日あたり平均 */
    val averagePerLearningDay: Long get() = if (learningDays == 0) 0 else totalSeconds / learningDays

    val trend: Trend
        get() = when {
            !hasPrevious -> Trend.NEW
            // 1分未満の差は「同じくらい」とみなす
            diffSeconds >= 60 -> Trend.UP
            diffSeconds <= -60 -> Trend.DOWN
            else -> Trend.SAME
        }

    enum class Trend { UP, DOWN, SAME, NEW }
}

object WeeklyReviewer {

    /** [dayOf] は日付ごとの集計（StatsCalculator.day など） */
    fun review(today: LocalDate, dayOf: (LocalDate) -> DayStats): WeeklyReview {
        val start = StudyWeek.startOf(today)
        val elapsed = ChronoUnit.DAYS.between(start, today).toInt() + 1
        val thisWeek = (0 until elapsed).map { dayOf(start.plusDays(it.toLong())) }
        val lastWeek = (0 until elapsed).map { dayOf(start.minusWeeks(1).plusDays(it.toLong())) }
        val best = thisWeek.filter { it.totalSeconds > 0 }.maxByOrNull { it.totalSeconds }
        return WeeklyReview(
            weekStart = start,
            elapsedDays = elapsed,
            totalSeconds = thisWeek.sumOf { it.totalSeconds },
            previousSeconds = lastWeek.sumOf { it.totalSeconds },
            hasPrevious = lastWeek.any { it.status != DayStatus.BEFORE_START && it.status != DayStatus.FUTURE },
            achievedDays = thisWeek.count { it.achieved },
            learningDays = thisWeek.count { it.totalSeconds > 0 },
            bestDay = best?.date,
            bestDaySeconds = best?.totalSeconds ?: 0,
        )
    }
}

/**
 * 学習の足あと（直近の数か月を、1日1マスで濃さ分けして並べる）。
 * 濃さは「その日の目標に対してどれくらい学習したか」で決める（目標が日によって違っても比べられる）。
 */
object StudyHeatmap {
    /** 表示する週の数 */
    const val WEEKS = 15

    /** 表示しないマス（未来・利用開始前） */
    const val BLANK = -1

    /** 濃さの段階数（0〜4） */
    const val MAX_LEVEL = 4

    /** 表示範囲（日曜はじまりの [WEEKS] 週。最後は今日） */
    fun range(today: LocalDate): ClosedRange<LocalDate> =
        StudyWeek.startOf(today).minusWeeks((WEEKS - 1).toLong())..today

    /**
     * 0：学習なし、1：目標の半分未満、2：目標の半分以上、3：目標達成、4：目標の2倍以上で達成
     */
    fun level(d: DayStats): Int {
        if (d.status == DayStatus.FUTURE || d.status == DayStatus.BEFORE_START) return BLANK
        val total = d.totalSeconds
        if (total <= 0) return 0
        val goal = d.progressGoalSeconds.coerceAtLeast(1).toLong()
        return when {
            d.achieved && total >= goal * 2 -> 4
            d.achieved -> 3
            total * 2 >= goal -> 2
            else -> 1
        }
    }
}

/** 時間帯のあいさつ（ホームの見出し） */
object Greeting {
    fun of(hour: Int): String = when (hour) {
        in 4..10 -> "おはようございます"
        in 11..17 -> "こんにちは"
        else -> "こんばんは"
    }
}
