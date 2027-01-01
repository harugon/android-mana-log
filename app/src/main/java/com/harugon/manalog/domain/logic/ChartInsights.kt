package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.DayStats
import java.time.DayOfWeek
import java.time.LocalDate

/** 分析画面で、ともしびが指さして話すこと */
data class ChartInsight(val spot: Spot, val line: String) {
    /** 指さすところ */
    sealed interface Spot {
        /** 7日間のグラフの、その日の棒 */
        data class Day(val date: LocalDate) : Spot

        /** 曜日別のグラフ */
        data class Weekday(val day: DayOfWeek) : Spot

        /** 時間帯別のグラフ */
        data class Hour(val hour: Int) : Spot
    }
}

/**
 * グラフの注目するところを、記録から選ぶ。よかったところだけを話し、学習しなかった日や減ったことは取り上げない。
 */
object ChartInsights {
    /** 傾向を話すのに必要な、学習した日数 */
    private const val MIN_DAYS = 3

    /** これより短い記録は、話題にしない */
    private const val MIN_SECONDS = 60L

    /**
     * @param week 直近7日間（最後が今日）
     * @param pattern 直近14日間の学習パターン
     */
    fun of(today: LocalDate, week: List<DayStats>, pattern: LearningPattern): List<ChartInsight> = buildList {
        week.filter { it.totalSeconds >= MIN_SECONDS }.maxByOrNull { it.totalSeconds }?.let { best ->
            val length = spokenDuration(best.totalSeconds)
            val line = if (best.date == today) "この1週間でいちばん長いのは、今日！${length}も学んだね。" else "${name(best.date.dayOfWeek)}がいちばん長かったよ。${length}も学んだね！"
            add(ChartInsight(ChartInsight.Spot.Day(best.date), line))
        }
        if (pattern.learningDays < MIN_DAYS) return@buildList
        pattern.byWeekday.maxByOrNull { it.value }?.takeIf { it.value >= MIN_SECONDS }?.let { (day, _) ->
            add(ChartInsight(ChartInsight.Spot.Weekday(day), "この2週間は、${name(day)}がいちばんはかどってるみたい！"))
        }
        pattern.byHour.indices.maxByOrNull { pattern.byHour[it] }?.takeIf { pattern.byHour[it] >= MIN_SECONDS }?.let { hour ->
            add(ChartInsight(ChartInsight.Spot.Hour(hour), "${hour}時台に学ぶことが多いね。得意な時間なのかも！"))
        }
    }

    private fun name(day: DayOfWeek) = "${"月火水木金土日"[day.value - 1]}曜日"

    /** グラフを見に行こうと誘うひとこと（ホーム・分析画面のいちばん上） */
    const val INVITE = "グラフを見ていて、気づいたことがあるんだ！"
}
