package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.DayStats
import com.harugon.manalog.domain.model.ManualSessionData
import com.harugon.manalog.domain.model.UsageSessionData

/**
 * ホームの「今日やること」ボタン。迷わず始められるよう、始め方を1つに決めて大きく出す。
 * 始め方は「前回の学習と同じ」。もう一方の始め方は、下に小さく添える。
 */
data class TodayStart(
    val stage: Stage,
    val primary: Way,
    val secondary: Way?,
) {
    enum class Stage {
        /** 今日はまだ学習していない */
        FIRST,

        /** 目標の途中 */
        MORE,

        /** 目標に届いた・休息日（すすめすぎないよう、ボタンも控えめにする） */
        EASY,
    }

    sealed interface Way {
        /** 学習アプリをひらく（時間は自動で記録される） */
        data class OpenApp(val packageName: String, val name: String) : Way

        /** タイマーで少しだけ */
        data class Timer(val minutes: Int) : Way
    }

    /** 登録している学習アプリ */
    data class App(val packageName: String, val name: String)

    companion object {
        /** ひと息で始められる長さ */
        const val MINUTES = 5

        /** これより短いアプリの利用は「うっかり開いただけ」とみなす（学習リズムと同じ） */
        private const val MIN_USAGE_MILLIS = StudyRhythmAnalyzer.MIN_SESSION_MILLIS

        /**
         * @param apps 登録していて、いま有効な学習アプリ
         * @param canMeasure アプリの利用時間を自動で記録できるか（使用状況へのアクセス）
         */
        fun plan(
            today: DayStats,
            apps: List<App>,
            usage: List<UsageSessionData>,
            manual: List<ManualSessionData>,
            canMeasure: Boolean,
        ): TodayStart {
            val names = apps.associateBy { it.packageName }
            val lastUse = usage.filter { it.packageName in names && it.end - it.start >= MIN_USAGE_MILLIS }.maxByOrNull { it.end }
            val lastTimer = manual.filter { it.fromTimer }.maxOfOrNull { it.end }
            val app = (lastUse?.let { names[it.packageName] } ?: apps.firstOrNull())?.let { Way.OpenApp(it.packageName, it.name) }
            val timer = Way.Timer(MINUTES)
            val stage = when {
                today.achieved || (today.isRestDay && today.totalSeconds == 0L) -> Stage.EASY
                today.totalSeconds > 0 -> Stage.MORE
                else -> Stage.FIRST
            }
            // アプリを開いても記録できないときや、前回がタイマーのときは、タイマーを先にする
            val preferApp = app != null && canMeasure && (lastTimer == null || (lastUse != null && lastUse.end >= lastTimer))
            return if (preferApp) TodayStart(stage, app!!, timer) else TodayStart(stage, timer, app)
        }
    }
}
