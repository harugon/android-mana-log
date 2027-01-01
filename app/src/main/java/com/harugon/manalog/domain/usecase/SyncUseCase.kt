package com.harugon.manalog.domain.usecase

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.harugon.manalog.data.local.NotificationLogEntity
import com.harugon.manalog.data.local.ManaLogDatabase
import com.harugon.manalog.data.repository.ManaLogRepository
import com.harugon.manalog.data.usage.InstalledApps
import com.harugon.manalog.data.usage.UsageCollector
import com.harugon.manalog.domain.logic.LogStatus
import com.harugon.manalog.domain.logic.NotificationLogEntry
import com.harugon.manalog.domain.logic.NotificationPlanner
import com.harugon.manalog.domain.logic.NotificationType
import com.harugon.manalog.domain.logic.PlannerInput
import com.harugon.manalog.domain.logic.StatsCalculator
import com.harugon.manalog.domain.logic.StudyRhythm
import com.harugon.manalog.domain.logic.StudyRhythmAnalyzer
import com.harugon.manalog.notification.NotificationHelper
import com.harugon.manalog.widget.WidgetUpdater
import com.harugon.manalog.worker.WorkScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * 計測データの取得 → 集計 → 通知判定を行う。定期Worker・画面復帰・再通知の共通処理。
 */
class SyncUseCase(
    private val appContext: android.content.Context,
    private val db: ManaLogDatabase,
    private val repository: ManaLogRepository,
    private val collector: UsageCollector,
    private val notificationHelper: NotificationHelper,
    private val installedApps: InstalledApps,
    private val liveSession: LiveSessionManager,
    private val cheerService: CheerService,
    private val settingsRepository: com.harugon.manalog.data.prefs.SettingsRepository,
    private val studyTimer: StudyTimerManager,
    private val workScheduler: WorkScheduler,
) {
    suspend fun sync(evaluateNotifications: Boolean = true, snoozeRequestId: String? = null, now: Long = System.currentTimeMillis()) {
        val result = collector.collect(now)
        val snapshot = repository.loadSnapshot()
        WidgetUpdater.updateAll(appContext, snapshot, now)
        com.harugon.manalog.widget.TomoshibiWidgetUpdater.updateAll(appContext, snapshot, now)
        if (!snapshot.settings.onboardingCompleted) return
        val calc = StatsCalculator(snapshot.toStatsInput(now))
        val live = liveSession.refresh(snapshot, calc, now)
        // 勉強タイマーのフェーズ切り替わり（アラームが遅れた場合の補い）
        runCatching { studyTimer.reconcile(now) }
        if (!evaluateNotifications) return
        // タイマーで勉強している間は「まだ学習していない」などの通知を送らない（終了・記録後に判定する）
        if (studyTimer.isRunning()) return
        evaluate(result, snapshot, calc, live, snoozeRequestId, now)
    }

    private suspend fun evaluate(
        collectResult: UsageCollector.Result,
        snapshot: com.harugon.manalog.data.repository.DataSnapshot,
        calc: StatsCalculator,
        live: LiveSessionManager.Result,
        snoozeRequestId: String?,
        now: Long,
    ) {
        val today = calc.today
        val todayStats = calc.day(today)
        val streak = calc.streak()
        val enabledApps = snapshot.apps.filter { it.enabled }
        val measurable = collectResult is UsageCollector.Result.Success && enabledApps.isNotEmpty() && todayStats.measured

        val logDao = db.notificationLogDao()
        val todayLog = logDao.forDate(today.toString()).mapNotNull { e ->
            val type = runCatching { NotificationType.valueOf(e.type) }.getOrNull() ?: return@mapNotNull null
            val status = runCatching { LogStatus.valueOf(e.status) }.getOrDefault(LogStatus.SENT)
            NotificationLogEntry(type, e.sentAt, status)
        }
        val milestone = NotificationPlanner.MILESTONES.lastOrNull { m ->
            todayStats.achieved && streak.current >= m && streak.longestBeforeToday < m
        }
        val zone = snapshot.settings.zone
        val zoned = Instant.ofEpochMilli(now).atZone(zone)
        val config = snapshot.settings.notification
        // 学習リズム：端末内の学習記録（自動計測・手動記録・タイマー）だけから求める
        val rhythm = StudyRhythmAnalyzer.analyze(today, zone, snapshot.usage, snapshot.manual)
        val permission = notificationHelper.hasPermission()
        val input = PlannerInput(
            today = today,
            nowMillis = now,
            minuteOfDay = zoned.hour * 60 + zoned.minute,
            config = config,
            notificationPermission = permission,
            appInForeground = isAppInForeground(),
            todaySeconds = todayStats.totalSeconds,
            goalSeconds = todayStats.progressGoalSeconds,
            todayMeasurable = measurable,
            streakBeforeToday = streak.currentBeforeToday,
            consecutiveMissedDays = streak.consecutiveMissedDays,
            milestone = milestone,
            todayLog = todayLog,
            snoozeRequestId = snoozeRequestId,
            usualStartMinute = rhythm.usualStart(today),
            idleDays = calc.idleDays(),
        )
        val planned = NotificationPlanner.plan(input)
        val growthNotice = growthNotice(snapshot, now)
        if (todayStats.achieved) notificationHelper.cancelReminder()
        for (p in planned) {
            // 一意キーで記録できた場合のみ送信（WorkManagerの再実行による重複を防ぐ）
            val id = logDao.insert(
                NotificationLogEntity(
                    localDate = today.toString(),
                    type = p.type.name,
                    dedupeKey = p.dedupeKey,
                    sentAt = now,
                    notificationId = if (p.type == NotificationType.ACHIEVEMENT) NotificationHelper.ID_ACHIEVEMENT else NotificationHelper.ID_REMINDER,
                    status = p.status.name,
                )
            )
            if (id == -1L || !p.deliver) continue
            // 学習セッションの Live Update で達成を伝えた場合は重ねて通知しない
            if (p.type == NotificationType.ACHIEVEMENT && live.achievedShown) continue
            val launch = if (p.type == NotificationType.ACHIEVEMENT) null else studyLaunchIntent(enabledApps.map { it.packageName })
            var shown = withCheer(p, snapshot, calc, now)
            // 日次目標の達成とレベルアップ・記念アイテムの解放が同時なら1件にまとめる（仕様 10）
            if (p.type == NotificationType.ACHIEVEMENT && growthNotice != null) {
                val (title, text) = growthNotice.second
                shown = shown.copy(title = title, text = "$text 今日の目標も達成だよ！")
                settingsRepository.markRewardsNotified(growthNotice.first)
            }
            val level = com.harugon.manalog.domain.logic.GrowthCalculator.compute(snapshot.toStatsInput(now)).level.level
            val picture = if (p.type == NotificationType.ACHIEVEMENT) notificationHelper.celebration(snapshot, now) else null
            notificationHelper.show(shown, launch, level, picture)
        }

        // 次の「いつもの時間」の判定を予約する（通知の表示を終えてから。この処理自身が予約から動いている場合があるため）
        val usualHandled = todayStats.totalSeconds > 0 ||
            todayLog.any { it.type == NotificationType.USUAL_TIME } || planned.any { it.type == NotificationType.USUAL_TIME }
        val usable = StudyRhythm(
            weekdayStart = NotificationPlanner.usableUsualStart(config, rhythm.weekdayStart),
            weekendStart = NotificationPlanner.usableUsualStart(config, rhythm.weekendStart),
            sampleDays = rhythm.sampleDays,
        )
        val next = if (permission) StudyRhythmAnalyzer.nextReminderAt(usable, now, zone, todayDone = usualHandled) else null
        workScheduler.scheduleUsualTime(next, now)
    }

    /**
     * 事実（残り時間など）はタイトルに、ともしびのひとこと（AI またはテンプレート）は本文に置く。
     * ひとことは数字を含まないため、生成時点と通知時点で状況が変わっても矛盾しない。
     */
    private fun withCheer(
        p: com.harugon.manalog.domain.logic.PlannedNotification,
        snapshot: com.harugon.manalog.data.repository.DataSnapshot,
        calc: StatsCalculator,
        now: Long,
    ): com.harugon.manalog.domain.logic.PlannedNotification {
        val ctx = cheerService.context(snapshot.settings, calc, now)
        val line = cheerService.line(snapshot.settings, ctx, com.harugon.manalog.domain.logic.CheerSituation.forNotification(p.type))
        return if (p.type == NotificationType.ACHIEVEMENT) p.copy(text = line) else p.copy(title = p.text, text = line)
    }

    /**
     * 達成通知に添える育成の告知（報酬ID, (タイトル, 本文)）。育成専用の通知は送らない。
     * 既存ユーザーの初回は、過去分を通知せず告知済みにする（アプリ内の初回案内でまとめて伝える）。
     */
    private suspend fun growthNotice(
        snapshot: com.harugon.manalog.data.repository.DataSnapshot,
        now: Long,
    ): Pair<Set<String>, Pair<String, String>>? {
        val prefs = snapshot.settings.growth
        val growth = com.harugon.manalog.domain.logic.GrowthCalculator.compute(snapshot.toStatsInput(now))
        if (!prefs.introduced) {
            val reached = com.harugon.manalog.domain.logic.GrowthCalculator.reachedRewards(growth).mapTo(HashSet()) { it.id }
            if (!reached.all { it in prefs.notifiedRewardIds }) settingsRepository.markRewardsNotified(reached)
            return null
        }
        val c = com.harugon.manalog.domain.logic.GrowthCalculator.celebration(growth, prefs.seenRewardIds + prefs.notifiedRewardIds) ?: return null
        val text = com.harugon.manalog.domain.logic.GrowthCalculator.notificationText(c) ?: return null
        return c.rewardIds to text
    }

    /** 未達通知のタップ先：最後に使った対象アプリを優先。起動できなければ null（アプリ選択画面へ） */
    suspend fun studyLaunchIntent(enabledPackages: List<String>): android.content.Intent? {
        val last = repository.lastUsedPackage(enabledPackages)
        val ordered = listOfNotNull(last) + enabledPackages.filter { it != last }
        for (pkg in ordered) {
            installedApps.launchIntent(pkg)?.let { return it }
        }
        return null
    }

    private suspend fun isAppInForeground(): Boolean = withContext(Dispatchers.Main) {
        ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    }
}
