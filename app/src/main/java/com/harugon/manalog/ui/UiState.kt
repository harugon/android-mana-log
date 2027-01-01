package com.harugon.manalog.ui

import com.harugon.manalog.data.local.CollectionStateEntity
import com.harugon.manalog.data.repository.DataSnapshot
import com.harugon.manalog.domain.logic.GettingStarted
import com.harugon.manalog.domain.logic.ChartInsight
import com.harugon.manalog.domain.logic.ChartInsights
import com.harugon.manalog.domain.logic.LearningPattern
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.logic.Memories
import com.harugon.manalog.domain.logic.PatternAnalyzer
import com.harugon.manalog.domain.logic.StatsCalculator
import com.harugon.manalog.domain.logic.StudyHeatmap
import com.harugon.manalog.domain.logic.StudyRhythm
import com.harugon.manalog.domain.logic.StudyRhythmAnalyzer
import com.harugon.manalog.domain.logic.TomoshibiAgent
import com.harugon.manalog.domain.logic.WeeklyReview
import com.harugon.manalog.domain.logic.WeeklyReviewer
import com.harugon.manalog.domain.model.AchievementMode
import com.harugon.manalog.domain.model.CoverageStatus
import com.harugon.manalog.domain.model.DayStats
import com.harugon.manalog.domain.model.GrowthState
import com.harugon.manalog.domain.model.StreakSummary
import java.time.Instant
import java.time.LocalDate

/** 画面共通の集計結果 */
class StatsBundle(
    val snapshot: DataSnapshot,
    val now: Long,
    val calc: StatsCalculator,
    val today: DayStats,
    val streak: StreakSummary,
    /** ともしび育成・学習の森（確定区間から算出） */
    val growth: GrowthState,
) {
    val zone get() = snapshot.settings.zone
    /** 学習グループごとの連続達成日数 */
    val groupStreaks: Map<Long, Int> by lazy { calc.groupStreaks() }
    val enabledApps get() = snapshot.apps.filter { it.enabled }
    fun appName(pkg: String): String = snapshot.apps.firstOrNull { it.packageName == pkg }?.displayName ?: pkg

    /** 学習リズム（いつも勉強を始める時刻）。通知のタイミングに使う */
    val rhythm: StudyRhythm by lazy { StudyRhythmAnalyzer.analyze(calc.today, zone, snapshot.usage, snapshot.manual) }

    /** 「すべてのグループ」の目標を達成すると今日の達成になる */
    val allGroupsMode: Boolean
        get() = today.groups.isNotEmpty() && snapshot.settings.achievementMode == AchievementMode.ALL_GROUPS

    /** 使い始めの「はじめの一歩」をホームに出すか */
    val guideVisible: Boolean
        get() = GettingStarted.isVisible(snapshot.settings.setupAt, now, snapshot.settings.guide.dismissed)

    /** 「はじめの一歩」の達成状況 */
    val guide: GettingStarted.Progress by lazy {
        GettingStarted.progress(
            GettingStarted.Input(
                hasAppsOrGroups = enabledApps.isNotEmpty() || snapshot.groups.isNotEmpty(),
                hasRecord = snapshot.usage.isNotEmpty() || snapshot.manual.isNotEmpty(),
                achievedDays = streak.achievedDays,
                forestVisited = snapshot.settings.guide.forestVisited,
            ),
        )
    }

    /** 利用を始めた日（これより前は集計の対象外）。初期設定前は null */
    val setupDate: LocalDate? get() = snapshot.settings.setupAt?.let(calc::dateOf)

    /** 現在時刻（学習タイムゾーン）の「時」。あいさつに使う */
    val hourOfDay: Int get() = Instant.ofEpochMilli(now).atZone(zone).hour

    /** 今週のふりかえり（先週の同じ期間との比較） */
    val weeklyReview: WeeklyReview by lazy { WeeklyReviewer.review(calc.today, calc::day) }

    /** 学習の足あと（直近の数か月） */
    val heatmapDays: List<DayStats> by lazy {
        val range = StudyHeatmap.range(calc.today)
        calc.days(range.start, range.endInclusive)
    }

    /** 学習パターン（直近14日間の曜日別・時間帯別） */
    val pattern: LearningPattern by lazy { PatternAnalyzer.analyze(calc.today, zone, snapshot.usage, snapshot.manual) }

    /** 分析画面で、ともしびが指さして説明するところ */
    val insights: List<ChartInsight> by lazy { ChartInsights.of(calc.today, calc.days(calc.today.minusDays(6), calc.today), pattern) }

    /** ともしびと過ごした日々の思い出 */
    val memories: Memories by lazy { Memories(calc.today, setupDate, calc.history()) }

    /** 翌日以降に適用予定の目標変更（分） */
    val pendingGoalMinutes: Int?
        get() {
            val next = calc.goalFor(calc.today.plusDays(1))
            return if (next != today.goalSeconds) next / 60 else null
        }
}

data class SystemStatus(
    val usageGranted: Boolean = false,
    val notificationGranted: Boolean = false,
    /** Live Update（昇格通知）をユーザーが許可しているか */
    val promotedAllowed: Boolean = true,
    /** 勉強タイマーのお知らせを時間ぴったりに出せるか */
    val exactAlarmAllowed: Boolean = true,
    val collection: CollectionStateEntity? = null,
) {
    val coverageStatus: CoverageStatus
        get() = collection?.coverageStatus?.let { runCatching { CoverageStatus.valueOf(it) }.getOrNull() } ?: CoverageStatus.NEVER
}

/** ホームの「ともしび」 */
data class CheerUi(
    val message: String,
    val mood: MascotMood,
    val aiGenerated: Boolean,
    /** 今日まだお祝いを再生していない（達成直後） */
    val shouldCelebrate: Boolean,
    val date: String,
    /** ひとことに添えて、ともしびが手伝うこと（吹き出しの下にボタンを出す） */
    val help: TomoshibiAgent.Help? = null,
    /** ボタンを出せないところ（学習の森）で使う、いつものひとこと */
    val plain: String = message,
)

