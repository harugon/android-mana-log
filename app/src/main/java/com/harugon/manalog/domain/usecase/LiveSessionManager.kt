package com.harugon.manalog.domain.usecase

import com.harugon.manalog.data.prefs.LiveSessionState
import com.harugon.manalog.data.prefs.SettingsRepository
import com.harugon.manalog.data.repository.DataSnapshot
import com.harugon.manalog.data.repository.ManaLogRepository
import com.harugon.manalog.data.usage.InstalledApps
import com.harugon.manalog.domain.logic.GrowthCalculator
import com.harugon.manalog.domain.logic.LiveSessionPlanner
import com.harugon.manalog.domain.logic.NotificationPlanner
import com.harugon.manalog.domain.logic.StatsCalculator
import com.harugon.manalog.notification.LiveSessionNotifier
import com.harugon.manalog.notification.NotificationHelper
import com.harugon.manalog.worker.WorkScheduler

/**
 * 学習セッション（Live Update）の開始・更新・終了。
 */
class LiveSessionManager(
    private val settingsRepository: SettingsRepository,
    private val repository: ManaLogRepository,
    private val notifier: LiveSessionNotifier,
    private val notificationHelper: NotificationHelper,
    private val installedApps: InstalledApps,
    private val workScheduler: WorkScheduler,
) {
    /** 更新結果。達成をLive Updateで伝えた場合は、通常の達成通知を重ねて出さない */
    data class Result(val achievedShown: Boolean)

    /**
     * ホームで学習アプリを開くときに呼ぶ。開始できた場合 true。
     * 設定でオフ・通知権限なし・今日の目標を達成済みの場合は開始しない。
     */
    suspend fun start(packageName: String?, now: Long = System.currentTimeMillis()): Boolean {
        val snapshot = repository.loadSnapshot()
        if (!snapshot.settings.liveUpdateEnabled || !notificationHelper.hasPermission()) return false
        val calc = StatsCalculator(snapshot.toStatsInput(now))
        val today = calc.day(calc.today)
        if (today.achieved) return false
        val state = LiveSessionState(startedAt = now, packageName = packageName, lastTotalSeconds = today.totalSeconds, lastProgressAt = now)
        settingsRepository.saveLiveSession(state)
        refresh(snapshot.copy(settings = snapshot.settings.copy(liveSession = state)), calc, now)
        return true
    }

    suspend fun refresh(snapshot: DataSnapshot, calc: StatsCalculator, now: Long): Result {
        val state = snapshot.settings.liveSession ?: return Result(false)
        if (!snapshot.settings.liveUpdateEnabled || !notificationHelper.hasPermission()) {
            stop()
            return Result(false)
        }
        val today = calc.day(calc.today)
        val streak = calc.streak()
        val level = GrowthCalculator.compute(snapshot.toStatsInput(now)).level.level
        val plan = LiveSessionPlanner.plan(state, now, today.totalSeconds, today.progressGoalSeconds, hasOpenSession = today.hasProvisional)
        when (plan.end) {
            LiveSessionPlanner.End.ACHIEVED -> {
                val milestone = NotificationPlanner.MILESTONES.lastOrNull { streak.current >= it && streak.longestBeforeToday < it }
                notifier.showAchieved(today.totalSeconds, streak.current, milestone, level, notificationHelper.celebration(snapshot, now))
                clearState()
                return Result(achievedShown = true)
            }
            LiveSessionPlanner.End.IDLE, LiveSessionPlanner.End.EXPIRED -> {
                stop()
                return Result(false)
            }
            null -> Unit
        }
        val pkg = state.packageName
        notifier.showRunning(
            subject = pkg?.let { p ->
                snapshot.groups.firstOrNull { p in it.packages }?.name ?: snapshot.apps.firstOrNull { it.packageName == p }?.displayName
            },
            running = plan.running,
            remainingSeconds = plan.remainingSeconds,
            todaySeconds = today.totalSeconds,
            startedAt = state.startedAt,
            now = now,
            launchIntent = pkg?.let { installedApps.launchIntent(it) },
            level = level,
        )
        plan.nextState?.let { settingsRepository.saveLiveSession(it) }
        plan.nextCheckDelayMillis?.let { workScheduler.scheduleLiveCheck(it) }
        return Result(false)
    }

    /** 終了操作・スワイプ消去・自動終了 */
    suspend fun stop() {
        notifier.cancel()
        clearState()
    }

    private suspend fun clearState() {
        settingsRepository.saveLiveSession(null)
        workScheduler.cancelLiveCheck()
    }
}
