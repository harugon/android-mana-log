package com.harugon.manalog.domain.usecase

import com.harugon.manalog.data.prefs.SettingsRepository
import com.harugon.manalog.data.repository.ManaLogRepository
import com.harugon.manalog.domain.logic.GrowthCalculator
import com.harugon.manalog.domain.logic.StudyTimer
import com.harugon.manalog.domain.logic.StudyTimerState
import com.harugon.manalog.domain.logic.TimerEvent
import com.harugon.manalog.domain.logic.TimerMode
import com.harugon.manalog.notification.StudyTimerNotifier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 勉強タイマー（教科ごと）の開始・一時停止・終了と記録（仕様 7.4）。
 *
 * 状態は時刻だけで表して DataStore に保存し、画面・通知の操作・アラームのどこから呼ばれても
 * 同じ結果になるようにする。記録は手動記録（記録元＝タイマー）として保存するため、
 * 学習グループ（教科）の時間・目標・連続日数、全体の目標にそのまま反映される。
 */
class StudyTimerManager(
    private val settingsRepository: SettingsRepository,
    private val repository: ManaLogRepository,
    private val notifier: StudyTimerNotifier,
    private val liveSession: LiveSessionManager,
) {
    private val mutex = Mutex()

    val state: Flow<StudyTimerState?> = settingsRepository.timerState

    /** 記録する教科（groupId が null なら教科なし） */
    data class Subject(val groupId: Long?)

    data class FinishResult(
        /** 記録した秒数（記録しなかった場合は0） */
        val recordedSeconds: Long,
        val groupId: Long?,
        /** 1分未満で記録しなかった */
        val tooShort: Boolean,
    )

    /**
     * タイマーを始める。
     * @param countdownMinutes カウントダウンの時間をこの回だけ変える（ホームの「5分だけ」など）。保存した設定は変えない
     */
    suspend fun start(
        mode: TimerMode,
        groupId: Long?,
        now: Long = System.currentTimeMillis(),
        countdownMinutes: Int? = null,
    ): StudyTimerState = mutex.withLock {
        val prefs = settingsRepository.current().timer
        val config = countdownMinutes?.let { prefs.config.copy(countdownMinutes = it).normalized() } ?: prefs.config
        val state = StudyTimer.start(mode, groupId, config, now)
        settingsRepository.setTimerSelection(mode, groupId)
        settingsRepository.saveTimer(state)
        // アプリ起動からの学習セッション（Live Update）と二重に表示しない
        runCatching { liveSession.stop() }
        publish(state, emptyList(), now)
        state
    }

    suspend fun pause(now: Long = System.currentTimeMillis()) = update(now) { StudyTimer.pause(it, now) }

    suspend fun resume(now: Long = System.currentTimeMillis()) = update(now) { StudyTimer.resume(it, now) }

    suspend fun skipBreak(now: Long = System.currentTimeMillis()) = update(now) { StudyTimer.skipBreak(it, now) }

    /** 経過したフェーズの切り替わりを反映し、お知らせ・通知・アラームを更新する（アラーム・画面復帰・定期取得から） */
    suspend fun reconcile(now: Long = System.currentTimeMillis()) = update(now) { it }

    /**
     * タイマーを終了する。record=true なら集中した区間を記録する（1分未満は記録しない）。
     * @param subject 記録する教科を選び直した場合に指定（null 以外）。中身が null なら「教科なし」
     */
    suspend fun finish(
        memo: String?,
        record: Boolean,
        subject: Subject? = null,
        now: Long = System.currentTimeMillis(),
    ): FinishResult? = mutex.withLock {
        val current = settingsRepository.currentTimer() ?: return@withLock null
        val stopped = StudyTimer.finish(current, now).let { if (subject != null) it.copy(groupId = subject.groupId) else it }
        val segments = StudyTimer.recordable(stopped.segments)
        val tooShort = record && segments.isEmpty()
        if (record && segments.isNotEmpty()) {
            repository.saveTimerSessions(segments, stopped.groupId, memo, now)
        }
        // 先に通知を消してから状態を消す（「タイマーなし」になった時点で、動作中の通知が残らないように）
        notifier.cancelAll()
        settingsRepository.saveTimer(null)
        FinishResult(
            recordedSeconds = if (record) segments.sumOf { it.durationMillis } / 1000 else 0,
            groupId = stopped.groupId,
            tooShort = tooShort,
        )
    }

    suspend fun isRunning(): Boolean = settingsRepository.currentTimer()?.isRunning == true

    suspend fun subjectName(groupId: Long?): String? =
        groupId?.let { id -> repository.loadGroups().firstOrNull { it.id == id }?.name }

    /** 通知に添えるともしびのレベル。集計に失敗しても、タイマーは止めない */
    suspend fun mascotLevel(now: Long = System.currentTimeMillis()): Int =
        runCatching { GrowthCalculator.compute(repository.loadSnapshot().toStatsInput(now)).level.level }.getOrDefault(1)

    private suspend fun update(now: Long, transform: (StudyTimerState) -> StudyTimerState): StudyTimerState? = mutex.withLock {
        val current = settingsRepository.currentTimer() ?: return@withLock null
        val (normalized, events) = StudyTimer.normalize(current, now)
        val next = transform(normalized)
        if (next != current) settingsRepository.saveTimer(next)
        publish(next, events, now)
        next
    }

    /** 通知とアラームを状態に合わせる */
    private suspend fun publish(state: StudyTimerState, events: List<TimerEvent>, now: Long) {
        val subject = subjectName(state.groupId)
        val level = mascotLevel(now)
        if (state.completed) {
            notifier.cancelRunning()
            notifier.cancelAlarm()
        } else {
            notifier.showRunning(state, subject, level, now)
            val deadline = StudyTimer.nextDeadline(state)
            if (deadline != null) notifier.scheduleAlarm(deadline) else notifier.cancelAlarm()
        }
        // まとめて反映した場合も、知らせるのは最後の切り替わりだけ
        events.lastOrNull()?.let { notifier.alert(it, state, subject, level) }
    }
}
