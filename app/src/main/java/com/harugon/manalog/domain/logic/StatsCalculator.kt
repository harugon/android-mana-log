package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.AppDayUsage
import com.harugon.manalog.domain.model.DayStats
import com.harugon.manalog.domain.model.DayStatus
import com.harugon.manalog.domain.model.GoalSetting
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
) {
    companion object {
        const val DEFAULT_GOAL_SECONDS = 600
    }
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
    fun goalFor(date: LocalDate): Int {
        var goal: Int? = null
        for (g in goalsSorted) {
            if (g.effectiveDate <= date) goal = g.goalSeconds else break
        }
        return goal ?: goalsSorted.firstOrNull()?.goalSeconds ?: input.defaultGoalSeconds
    }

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

        val status = when {
            setupDate == null || date < setupDate -> DayStatus.BEFORE_START
            totalSeconds >= goal -> DayStatus.ACHIEVED
            date == today -> DayStatus.TODAY
            isRest -> DayStatus.REST
            measured -> if (totalSeconds > 0) DayStatus.PARTIAL else DayStatus.MISSED
            else -> DayStatus.UNMEASURED
        }
        return DayStats(date, goal, totalSeconds, manualMillis / 1000, apps, status, measured, hasProvisional, isRest)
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
        val all = days(start, today)
        var longest = 0
        var longestBeforeToday = 0
        var run = 0
        var achievedDays = 0
        var totalSeconds = 0L
        for (d in all) {
            totalSeconds += d.totalSeconds
            when (effect(d)) {
                Effect.COUNT -> {
                    run++
                    achievedDays++
                }
                Effect.KEEP, Effect.PENDING -> Unit
                Effect.BREAK -> run = 0
            }
            longest = maxOf(longest, run)
            if (d.date < today) longestBeforeToday = longest
        }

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

    private enum class Effect { COUNT, KEEP, PENDING, BREAK }

    private fun effect(d: DayStats): Effect = when (d.status) {
        DayStatus.ACHIEVED -> Effect.COUNT
        DayStatus.REST, DayStatus.TODAY, DayStatus.FUTURE -> Effect.KEEP
        DayStatus.PARTIAL, DayStatus.MISSED, DayStatus.BEFORE_START -> Effect.BREAK
        DayStatus.UNMEASURED -> if (d.date >= today.minusDays(UNMEASURED_GRACE_DAYS)) Effect.PENDING else Effect.BREAK
    }

    companion object {
        /** 起動相当のセッション数を数える際に同一とみなす隙間 */
        const val SESSION_COUNT_GAP_MILLIS = 30_000L
        /** 計測区間の許容欠落 */
        const val COVERAGE_TOLERANCE_MILLIS = 2 * 60_000L
        /** 未計測日を確認待ちとして扱う日数（1＝翌日の終わりまで） */
        const val UNMEASURED_GRACE_DAYS = 1L
    }
}
