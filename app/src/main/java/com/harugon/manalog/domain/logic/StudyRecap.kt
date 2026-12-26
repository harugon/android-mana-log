package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.DayStats
import java.time.LocalDate

/**
 * 記録した直後の「できた！」画面に出す内容。
 * 記録する前と後の集計を持ち、今日の時間・今週の並び・連続日数が「いま変わった」ところを見せる。
 */
data class StudyRecap(
    /** いま記録した秒数 */
    val recordedSeconds: Long,
    /** 記録した教科（教科なしは null） */
    val subjectName: String?,
    /** 記録する前の今日 */
    val before: DayStats,
    /** 記録したあとの今日 */
    val after: DayStats,
    /** 今週の7日（日曜はじまり。今日は記録したあとの状態） */
    val week: List<DayStats>,
    /** 記録したあとの連続達成日数（今日が達成なら今日を含む） */
    val streak: Int,
    /** ともしびのレベル */
    val level: Int,
    /** 「すべてのグループ」の目標で達成を決めているか */
    val allGroupsMode: Boolean = false,
) {
    enum class Outcome {
        /** この記録で、今日の目標に届いた */
        GOAL,

        /** 目標に届いたあとの、もうひとがんばり */
        BONUS,

        /** 目標まではもう少し */
        STEP,
    }

    val today: LocalDate get() = after.date

    val outcome: Outcome
        get() = when {
            !after.achieved -> Outcome.STEP
            before.achieved -> Outcome.BONUS
            else -> Outcome.GOAL
        }

    /** 記録する前の連続達成日数（増えるのは、この記録で今日の目標に届いたときだけ） */
    val streakBefore: Int get() = if (outcome == Outcome.GOAL) streak - 1 else streak

    val progressBefore: Float get() = ratio(before)
    val progressAfter: Float get() = ratio(after)

    private fun ratio(d: DayStats): Float =
        if (d.achieved) 1f else (d.totalSeconds.toFloat() / d.progressGoalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)

    companion object {
        /** [before]・[after] は、記録する前と後のデータを同じ時刻で集計したもの */
        fun of(before: StatsCalculator, after: StatsCalculator, recordedSeconds: Long, subjectName: String?, level: Int, allGroupsMode: Boolean = false): StudyRecap {
            val today = after.today
            val start = StudyWeek.startOf(today)
            return StudyRecap(
                recordedSeconds = recordedSeconds,
                subjectName = subjectName,
                before = before.day(today),
                after = after.day(today),
                week = after.days(start, start.plusDays(6)),
                streak = after.streak().current,
                level = level,
                allGroupsMode = allGroupsMode,
            )
        }
    }
}

/** 「できた！」画面での、ともしびのひとこと。足りない分を責めず、できたことを一緒に喜ぶ */
object RecapCheer {
    private val lines = mapOf(
        StudyRecap.Outcome.GOAL to listOf(
            "今日の目標、達成だよ！やったね！",
            "目標に届いたよ！一緒に喜ぼう！",
            "今日のぶん、できたね！すごい！",
        ),
        StudyRecap.Outcome.BONUS to listOf(
            "目標のあとも、まだ進んだね！",
            "今日はたっぷり学べたね！",
            "もうひとがんばり、ちゃんと見てたよ！",
        ),
        StudyRecap.Outcome.STEP to listOf(
            "いい一歩だね！その調子！",
            "ちゃんと前に進んでるよ！",
            "始められたのが、いちばんすごいよ！",
        ),
    )

    fun line(outcome: StudyRecap.Outcome, seed: Int): String = lines.getValue(outcome).let { it[Math.floorMod(seed, it.size)] }

    /** 記録ごとに言葉が変わるよう、その日の合計時間から選ぶ */
    fun line(recap: StudyRecap): String = line(recap.outcome, (recap.after.totalSeconds / 60).toInt())
}
