package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.DayStats
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** ともしびとの思い出の1つ。[value] は日数・時間・秒など、種類ごとの数 */
data class Memory(val kind: Kind, val date: LocalDate, val value: Long = 0) {
    enum class Kind {
        /** はじめて会った日 */
        MEET,

        /** はじめて一緒に学んだ日 */
        FIRST_STUDY,

        /** はじめて目標を達成した日 */
        FIRST_GOAL,

        /** [value] 日連続で達成した日 */
        STREAK,

        /** 一緒に学んだ時間が [value] 時間になった日 */
        TOTAL_HOURS,

        /** いちばん長く学んだ日（[value] 秒） */
        BEST_DAY,
    }

    val title: String
        get() = when (kind) {
            Kind.MEET -> "はじめて会った日"
            Kind.FIRST_STUDY -> "はじめて一緒に学んだ日"
            Kind.FIRST_GOAL -> "はじめて目標を達成した日"
            Kind.STREAK -> "${value}日連続で達成した日"
            Kind.TOTAL_HOURS -> "一緒に学んだ時間が${value}時間に"
            Kind.BEST_DAY -> "いちばん長く学んだ日（${spokenDuration(value)}）"
        }

    /** ともしびが話す、この日の思い出 */
    val talk: String
        get() = when (kind) {
            Kind.MEET -> "はじめて会った日のこと、ぼくはよく覚えてるよ。"
            Kind.FIRST_STUDY -> "はじめて一緒に学んだ日、どきどきしたなあ！"
            Kind.FIRST_GOAL -> "はじめて目標を達成した日、うれしくて跳ねちゃった！"
            Kind.STREAK -> "${value}日続けて達成したこと、覚えてる？すごかったね！"
            Kind.TOTAL_HOURS -> "一緒に学んだ時間、${value}時間をこえたんだよ！"
            Kind.BEST_DAY -> "${spokenDuration(value)}も学んだ日があったね。よくがんばったなあ。"
        }
}

/**
 * 一緒に過ごした日々の思い出。学習の記録から毎回求めるので、新しく保存するものはない
 * （記録を直したり消したりすれば、思い出も変わる）。
 */
class Memories(
    val today: LocalDate,
    /** 出会った日（利用を始めた日） */
    val metOn: LocalDate?,
    private val history: List<HistoryDay>,
) {
    /** 出会って何日目か（出会った日が1日目） */
    val daysTogether: Int = metOn?.let { ChronoUnit.DAYS.between(it, today).toInt() + 1 } ?: 0

    /** 一緒に学んだ日数 */
    val studyDays: Int = history.count { it.stats.totalSeconds > 0 }

    /** 新しい順の思い出 */
    val all: List<Memory> = collect().sortedWith(compareByDescending<Memory> { it.date }.thenByDescending { it.kind })

    private fun collect(): List<Memory> {
        val met = metOn ?: return emptyList()
        val out = mutableListOf(Memory(Memory.Kind.MEET, met))
        val learned = history.filter { it.stats.totalSeconds > 0 }
        learned.firstOrNull()?.let { out += Memory(Memory.Kind.FIRST_STUDY, it.date) }
        history.firstOrNull { it.stats.achieved }?.let { out += Memory(Memory.Kind.FIRST_GOAL, it.date) }
        for (days in STREAKS) {
            history.firstOrNull { it.run >= days }?.let { out += Memory(Memory.Kind.STREAK, it.date, days.toLong()) }
        }
        var total = 0L
        var next = 0
        for (d in history) {
            total += d.stats.totalSeconds
            while (next < HOURS.size && total >= HOURS[next] * 3600) out += Memory(Memory.Kind.TOTAL_HOURS, d.date, HOURS[next++])
        }
        // 比べる日がそろってから
        if (learned.size >= MIN_DAYS_FOR_BEST) {
            learned.maxBy { it.stats.totalSeconds }.let { out += Memory(Memory.Kind.BEST_DAY, it.date, it.stats.totalSeconds) }
        }
        return out
    }

    /** 今日だけの特別な話：出会ってからの節目の日 */
    fun special(): TomoshibiAgent.Fact? {
        val met = metOn ?: return null
        val years = ChronoUnit.YEARS.between(met, today)
        val line = when {
            years > 0 && met.plusYears(years) == today -> "出会ってから、今日でちょうど${years}年！これからもよろしくね。"
            daysTogether in DAYS || daysTogether >= 100 && daysTogether % 100 == 0 -> "今日は、出会って${daysTogether}日目！一緒にいてくれてありがとう。"
            else -> return null
        }
        return TomoshibiAgent.Fact(line, TomoshibiAgent.Help.Memories)
    }

    /** ふと思い出して話すこと。「1年前の今日」などがあればそれを、なければ思い出を日替わりで */
    fun recall(): TomoshibiAgent.Fact? {
        val byDate = history.associateBy { it.date }
        for ((label, date) in listOf("1年前" to today.minusYears(1), "半年前" to today.minusMonths(6), "1か月前" to today.minusMonths(1))) {
            val then = byDate[date]?.stats ?: continue
            if (then.totalSeconds >= 60) return TomoshibiAgent.Fact(anniversary(label, then), TomoshibiAgent.Help.Memories)
        }
        val past = all.filter { it.date < today }
        if (past.isEmpty()) return null
        return TomoshibiAgent.Fact(past[Math.floorMod(today.toEpochDay(), past.size)].talk, TomoshibiAgent.Help.Memories)
    }

    private fun anniversary(label: String, then: DayStats): String =
        "${label}の今日も、${spokenDuration(then.totalSeconds)}学んでたよ。" + if (then.achieved) "目標も達成してたね！" else "続いてるね！"

    private companion object {
        val STREAKS = listOf(3, 7, 30, 100, 365)
        val HOURS = listOf(1L, 5L, 10L, 25L, 50L, 100L, 250L, 500L, 1000L)
        val DAYS = setOf(7, 30, 50)
        const val MIN_DAYS_FOR_BEST = 3
    }
}

/** 話し言葉での長さ（「20分」「1時間5分」）。秒は切り捨てる */
internal fun spokenDuration(seconds: Long): String {
    val h = seconds / 3600
    val m = seconds % 3600 / 60
    return when {
        h > 0 && m > 0 -> "${h}時間${m}分"
        h > 0 -> "${h}時間"
        else -> "${m}分"
    }
}
