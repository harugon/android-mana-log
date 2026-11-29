package com.harugon.manalog.domain.model

import com.harugon.manalog.domain.logic.SessionQuality
import java.time.LocalDate

/** 自動計測された前面利用区間 */
data class UsageSessionData(
    val id: Long,
    val packageName: String,
    val start: Long,
    val end: Long,
    val quality: SessionQuality,
)

/** 手動記録 */
data class ManualSessionData(
    val id: Long,
    val start: Long,
    val end: Long,
    val memo: String?,
    /** 学習グループ（任意） */
    val groupId: Long? = null,
    /** 勉強タイマーで記録した */
    val fromTimer: Boolean = false,
)

/**
 * 学習グループ（例：「英語」＝Duolingo・AnkiDroid）。グループごとに1日の目標を持つ。
 * アプリは1つのグループにだけ所属できる。
 */
data class StudyGroup(
    val id: Long,
    val name: String,
    val colorKey: String,
    val packages: Set<String>,
    /** 日付別の目標（変更は翌日から適用） */
    val goals: List<GoalSetting>,
    val sortOrder: Int,
    /** この日以降の集計に含める */
    val createdDate: LocalDate,
)

/** 1日の達成条件 */
enum class AchievementMode {
    /** 登録アプリすべての合計が1日の目標以上（標準） */
    TOTAL,
    /** すべての学習グループがそれぞれの目標以上 */
    ALL_GROUPS,
}

data class GroupDayStats(
    val groupId: Long,
    val name: String,
    val colorKey: String,
    val seconds: Long,
    val goalSeconds: Int,
) {
    val achieved: Boolean get() = seconds >= goalSeconds
    val remainingSeconds: Long get() = (goalSeconds - seconds).coerceAtLeast(0)
}

/** 日付別の目標（effectiveDate 以降に適用） */
data class GoalSetting(val effectiveDate: LocalDate, val goalSeconds: Int)

/** 学習対象アプリ */
data class TrackedApp(
    val packageName: String,
    val displayName: String,
    val registeredAt: Long,
    val disabledAt: Long?,
    val enabled: Boolean,
)

enum class DayStatus {
    /** 未来 */
    FUTURE,
    /** 利用開始前（対象外） */
    BEFORE_START,
    /** 今日（未達・進行中） */
    TODAY,
    /** 目標達成 */
    ACHIEVED,
    /** 学習あり・未達（確定） */
    PARTIAL,
    /** 未学習を確認（確定） */
    MISSED,
    /** 未計測（取得不能・権限なし等） */
    UNMEASURED,
    /** 休息日（P1） */
    REST,
}

data class AppDayUsage(
    val packageName: String,
    val seconds: Long,
    val sessionCount: Int,
)

data class DayStats(
    val date: LocalDate,
    val goalSeconds: Int,
    /** 自動＋手動の和集合（秒） */
    val totalSeconds: Long,
    /** 手動記録のみの合計（秒、和集合） */
    val manualSeconds: Long,
    val apps: List<AppDayUsage>,
    val status: DayStatus,
    /** その日（現在時刻まで）の計測が途切れなく取得できているか */
    val measured: Boolean,
    /** 進行中（暫定）の区間を含むか */
    val hasProvisional: Boolean,
    val isRestDay: Boolean,
    /** 学習グループ別の集計 */
    val groups: List<GroupDayStats> = emptyList(),
    /**
     * 達成判定に使う目標秒数。合計モードでは goalSeconds、
     * グループモードでは「今日の時間＋各グループの残り時間の合計」（達成時は今日の時間）。
     */
    val progressGoalSeconds: Int = goalSeconds,
) {
    val achieved: Boolean get() = status == DayStatus.ACHIEVED
    val remainingSeconds: Long get() = (progressGoalSeconds - totalSeconds).coerceAtLeast(0)
}

data class StreakSummary(
    /** 現在の連続達成日数（今日が達成なら今日を含む） */
    val current: Int,
    /** 昨日までの連続達成日数 */
    val currentBeforeToday: Int,
    val longest: Int,
    /** 今日を除いた最長記録（実績バッジの初回判定用） */
    val longestBeforeToday: Int,
    val achievedDays: Int,
    val totalSeconds: Long,
    /** 連続記録の中に未計測（確認待ち）の日がある */
    val hasPendingDay: Boolean,
    /** 昨日から遡った確定未達の連続日数 */
    val consecutiveMissedDays: Int,
)

/** 計測状態 */
enum class CoverageStatus {
    OK,
    NO_PERMISSION,
    NO_APPS,
    ERROR,
    NEVER,
}
