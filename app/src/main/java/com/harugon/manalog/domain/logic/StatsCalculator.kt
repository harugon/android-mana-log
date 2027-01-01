package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.AchievementMode
import com.harugon.manalog.domain.model.AppDayUsage
import com.harugon.manalog.domain.model.DayStats
import com.harugon.manalog.domain.model.DayStatus
import com.harugon.manalog.domain.model.GoalSetting
import com.harugon.manalog.domain.model.GroupDayStats
import com.harugon.manalog.domain.model.StudyGroup
import com.harugon.manalog.domain.model.ManualSessionData
import com.harugon.manalog.domain.model.StreakSummary
import com.harugon.manalog.domain.model.UsageSessionData
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 集計に必要な入力一式 */
data class StatsInput(
    val zone: ZoneId,
    val now: Long,
    /** 初期設定完了時刻（これより前は対象外） */
    val setupAt: Long?,
    val usageSessions: List<UsageSessionData>,
    val manualSessions: List<ManualSessionData>,
    val goals: List<GoalSetting>,
    /** 計測（イベント取得）に成功した区間 */
    val coverage: List<TimeInterval>,
    val restDays: Set<LocalDate> = emptySet(),
    val defaultGoalSeconds: Int = DEFAULT_GOAL_SECONDS,
    val groups: List<StudyGroup> = emptyList(),
    val achievementMode: AchievementMode = AchievementMode.TOTAL,
) {
    companion object {
        const val DEFAULT_GOAL_SECONDS = 600
    }
}

/** ある日の集計と、その日までの連続達成日数 */
data class HistoryDay(val stats: DayStats, val run: Int) {
    val date: LocalDate get() = stats.date
}

/**
 * 日次集計・ストリーク計算（仕様 5.2 / 6）。
 *
 * 区間は日をまたいだまま保存し、日別集計の時点で学習タイムゾーンの日界（00:00）で分割する。
 * こうすることでタイムゾーン設定を変更しても保存データを書き換えずに再集計できる。
 */
class StatsCalculator(private val input: StatsInput) {

    val today: LocalDate = Instant.ofEpochMilli(input.now).atZone(input.zone).toLocalDate()
    val setupDate: LocalDate? = input.setupAt?.let { Instant.ofEpochMilli(it).atZone(input.zone).toLocalDate() }

    private val goalsSorted = input.goals.sortedBy { it.effectiveDate }
    private val autoByDay: Map<LocalDate, List<Pair<UsageSessionData, TimeInterval>>>
    private val manualByDay: Map<LocalDate, List<TimeInterval>>
    /** グループ指定のある手動記録（グループID, 区間） */
    private val manualGroupByDay: Map<LocalDate, List<Pair<Long, TimeInterval>>>
    private val groupsSorted = input.groups.sortedWith(compareBy({ it.sortOrder }, { it.id }))
    private val coverageByDay: Map<LocalDate, List<TimeInterval>>
    private val cache = HashMap<LocalDate, DayStats>()

    init {
        val auto = HashMap<LocalDate, MutableList<Pair<UsageSessionData, TimeInterval>>>()
        input.usageSessions.forEach { s ->
            val end = minOf(s.end, input.now)
            forEachDay(s.start, end) { day, iv -> auto.getOrPut(day) { ArrayList() } += s to iv }
        }
        autoByDay = auto
        val manual = HashMap<LocalDate, MutableList<TimeInterval>>()
        input.manualSessions.forEach { m ->
            forEachDay(m.start, minOf(m.end, input.now)) { day, iv -> manual.getOrPut(day) { ArrayList() } += iv }
        }
        manualByDay = manual
        val manualGroup = HashMap<LocalDate, MutableList<Pair<Long, TimeInterval>>>()
        input.manualSessions.filter { it.groupId != null }.forEach { m ->
            forEachDay(m.start, minOf(m.end, input.now)) { day, iv -> manualGroup.getOrPut(day) { ArrayList() } += m.groupId!! to iv }
        }
        manualGroupByDay = manualGroup
        val cov = HashMap<LocalDate, MutableList<TimeInterval>>()
        input.coverage.forEach { c ->
            forEachDay(c.start, c.end) { day, iv -> cov.getOrPut(day) { ArrayList() } += iv }
        }
        coverageByDay = cov
    }

    fun dayStart(date: LocalDate): Long = date.atStartOfDay(input.zone).toInstant().toEpochMilli()

    fun dateOf(epochMillis: Long): LocalDate = Instant.ofEpochMilli(epochMillis).atZone(input.zone).toLocalDate()

    /** 区間を日界で分割して日ごとに渡す */
    private inline fun forEachDay(start: Long, end: Long, block: (LocalDate, TimeInterval) -> Unit) {
        if (end <= start) return
        var day = dateOf(start)
        var cursor = start
        // 異常に長い区間による無限ループを避けるため上限を設ける
        var guard = 0
        while (cursor < end && guard < 400) {
            val next = dayStart(day.plusDays(1))
            val e = minOf(end, next)
            if (e > cursor) block(day, TimeInterval(cursor, e))
            cursor = next
            day = day.plusDays(1)
            guard++
        }
    }

    /** その日に適用される目標（日付別に保存、変更は effectiveDate から適用） */
    fun goalFor(date: LocalDate): Int = goalFor(goalsSorted, date, input.defaultGoalSeconds)

    /** その日に集計対象となる学習グループ（作成日以降） */
    fun groupsOn(date: LocalDate): List<StudyGroup> = groupsSorted.filter { it.createdDate <= date }

    fun day(date: LocalDate): DayStats = cache.getOrPut(date) { computeDay(date) }

    fun days(from: LocalDate, to: LocalDate): List<DayStats> {
        val out = ArrayList<DayStats>()
        var d = from
        while (d <= to) {
            out += day(d)
            d = d.plusDays(1)
        }
        return out
    }

    private fun computeDay(date: LocalDate): DayStats {
        val goal = goalFor(date)
        val isRest = date in input.restDays
        if (date > today) {
            return DayStats(date, goal, 0, 0, emptyList(), DayStatus.FUTURE, measured = false, hasProvisional = false, isRestDay = isRest)
        }
        val autoPairs = autoByDay[date].orEmpty()
        val manual = manualByDay[date].orEmpty()
        val autoIntervals = autoPairs.map { it.second }
        val totalMillis = Intervals.totalMillis(autoIntervals + manual)
        val manualMillis = Intervals.totalMillis(manual)
        val apps = autoPairs.groupBy { it.first.packageName }.map { (pkg, list) ->
            val ivs = list.map { it.second }
            AppDayUsage(
                packageName = pkg,
                seconds = Intervals.totalMillis(ivs) / 1000,
                sessionCount = Intervals.union(ivs, SESSION_COUNT_GAP_MILLIS).size,
            )
        }.sortedByDescending { it.seconds }
        val hasProvisional = autoPairs.any { it.first.quality == SessionQuality.OPEN }
        val totalSeconds = totalMillis / 1000

        val start = dayStart(date)
        val end = minOf(dayStart(date.plusDays(1)), input.now)
        val requiredStart = maxOf(start, input.setupAt ?: start)
        val measured = if (requiredStart >= end) {
            true
        } else {
            Intervals.uncoveredMillis(coverageByDay[date].orEmpty(), TimeInterval(requiredStart, end)) <= COVERAGE_TOLERANCE_MILLIS
        }

        // 学習グループ別：所属アプリの区間とグループ指定の手動記録の和集合
        val groupStats = groupsOn(date).map { g ->
            val ivs = autoPairs.filter { it.first.packageName in g.packages }.map { it.second } +
                manualGroupByDay[date].orEmpty().filter { it.first == g.id }.map { it.second }
            GroupDayStats(g.id, g.name, g.colorKey, Intervals.totalMillis(ivs) / 1000, goalFor(g.goals, date, input.defaultGoalSeconds))
        }
        val useGroups = input.achievementMode == AchievementMode.ALL_GROUPS && groupStats.isNotEmpty()
        val reached = if (useGroups) groupStats.all { it.achieved } else totalSeconds >= goal
        val progressGoal = if (useGroups) (totalSeconds + groupStats.sumOf { it.remainingSeconds }).toInt() else goal

        val status = when {
            setupDate == null || date < setupDate -> DayStatus.BEFORE_START
            reached -> DayStatus.ACHIEVED
            date == today -> DayStatus.TODAY
            isRest -> DayStatus.REST
            measured -> if (totalSeconds > 0) DayStatus.PARTIAL else DayStatus.MISSED
            else -> DayStatus.UNMEASURED
        }
        return DayStats(date, goal, totalSeconds, manualMillis / 1000, apps, status, measured, hasProvisional, isRest, groupStats, progressGoal)
    }

    /**
     * ストリーク計算（仕様 6）。
     * - 今日が未達でも当日中は昨日までの記録を保持。達成なら今日を含める。
     * - 確定した未達日（PARTIAL / MISSED）で途切れる。
     * - 未計測日は翌日の終わりまで「確認待ち」として途切れさせない（加算もしない）。
     *   それを過ぎても目標未達なら未達として扱う。手動記録で達成に至れば遡って再計算される。
     * - 休息日（P1）は維持するが加算しない。
     */
    fun streak(): StreakSummary {
        val start = setupDate
        if (start == null || start > today) {
            return StreakSummary(0, 0, 0, 0, 0, 0, hasPendingDay = false, consecutiveMissedDays = 0)
        }
        val all = history()
        val longest = all.maxOf { it.run }
        val longestBeforeToday = all.filter { it.date < today }.maxOfOrNull { it.run } ?: 0
        val achievedDays = all.count { it.stats.achieved }
        val totalSeconds = all.sumOf { it.stats.totalSeconds }

        val todayStats = day(today)
        var before = 0
        var pending = false
        var d = today.minusDays(1)
        while (d >= start) {
            when (effect(day(d))) {
                Effect.COUNT -> before++
                Effect.KEEP -> Unit
                Effect.PENDING -> pending = true
                Effect.BREAK -> break
            }
            d = d.minusDays(1)
        }
        val current = before + if (todayStats.achieved) 1 else 0

        var missed = 0
        d = today.minusDays(1)
        while (d >= start) {
            val st = day(d).status
            if (st == DayStatus.PARTIAL || st == DayStatus.MISSED) missed++
            else if (st == DayStatus.REST) Unit
            else break
            d = d.minusDays(1)
        }
        return StreakSummary(
            current = current,
            currentBeforeToday = before,
            longest = longest,
            longestBeforeToday = longestBeforeToday,
            achievedDays = achievedDays,
            totalSeconds = totalSeconds,
            hasPendingDay = pending,
            consecutiveMissedDays = missed,
        )
    }

    /** 利用を始めた日から今日までの、日ごとの集計と、その日までの連続達成日数（古い順） */
    fun history(): List<HistoryDay> {
        val start = setupDate ?: return emptyList()
        var run = 0
        return days(start, today).map { d ->
            when (effect(d)) {
                Effect.COUNT -> run++
                Effect.KEEP, Effect.PENDING -> Unit
                Effect.BREAK -> run = 0
            }
            HistoryDay(d, run)
        }
    }

    /**
     * 昨日から遡って、まったく学習しなかった日（未学習）が続いた日数。休息日は飛ばし、学習した日・未計測の日・利用開始前で止める。
     * 少しでも学習した日（未達を含む）はリセットする（通知を控えるかどうかの判定用。連続記録の判定とは別）。
     */
    fun idleDays(maxDays: Int = 30): Int {
        val start = setupDate ?: return 0
        var count = 0
        var d = today.minusDays(1)
        repeat(maxDays) {
            if (d < start) return count
            when (day(d).status) {
                DayStatus.MISSED -> count++
                DayStatus.REST -> Unit
                else -> return count
            }
            d = d.minusDays(1)
        }
        return count
    }

    /**
     * グループごとの連続達成日数（今日が達成なら今日を含む）。
     * 全体のストリークと同じく、今日の未達・休息日・確認待ちの未計測日では途切れない。
     */
    fun groupStreaks(): Map<Long, Int> = groupsSorted.associate { g ->
        var count = 0
        var d = today
        val start = maxOf(g.createdDate, setupDate ?: g.createdDate)
        while (d >= start) {
            val day = day(d)
            val gs = day.groups.firstOrNull { it.groupId == g.id }
            when {
                gs != null && gs.achieved -> count++
                d == today || day.status == DayStatus.REST -> Unit
                day.status == DayStatus.UNMEASURED && d >= today.minusDays(UNMEASURED_GRACE_DAYS) -> Unit
                else -> break
            }
            d = d.minusDays(1)
        }
        g.id to count
    }

    private enum class Effect { COUNT, KEEP, PENDING, BREAK }

    private fun effect(d: DayStats): Effect = when (d.status) {
        DayStatus.ACHIEVED -> Effect.COUNT
        DayStatus.REST, DayStatus.TODAY, DayStatus.FUTURE -> Effect.KEEP
        DayStatus.PARTIAL, DayStatus.MISSED, DayStatus.BEFORE_START -> Effect.BREAK
        DayStatus.UNMEASURED -> if (d.date >= today.minusDays(UNMEASURED_GRACE_DAYS)) Effect.PENDING else Effect.BREAK
    }

    companion object {
        fun goalFor(goals: List<GoalSetting>, date: LocalDate, default: Int): Int {
            val sorted = goals.sortedBy { it.effectiveDate }
            var goal: Int? = null
            for (g in sorted) {
                if (g.effectiveDate <= date) goal = g.goalSeconds else break
            }
            return goal ?: sorted.firstOrNull()?.goalSeconds ?: default
        }

        /** 起動相当のセッション数を数える際に同一とみなす隙間 */
        const val SESSION_COUNT_GAP_MILLIS = 30_000L
        /** 計測区間の許容欠落 */
        const val COVERAGE_TOLERANCE_MILLIS = 2 * 60_000L
        /** 未計測日を確認待ちとして扱う日数（1＝翌日の終わりまで） */
        const val UNMEASURED_GRACE_DAYS = 1L
    }
}
