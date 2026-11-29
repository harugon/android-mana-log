package com.harugon.manalog.ui

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.harugon.manalog.AppContainer
import com.harugon.manalog.data.local.CollectionStateEntity
import com.harugon.manalog.data.prefs.SettingsRepository
import com.harugon.manalog.data.repository.DataSnapshot
import com.harugon.manalog.domain.logic.MinuteWindow
import com.harugon.manalog.domain.logic.StatsCalculator
import com.harugon.manalog.domain.model.CoverageStatus
import com.harugon.manalog.domain.model.DayStats
import com.harugon.manalog.domain.model.StreakSummary
import com.harugon.manalog.domain.usecase.CsvExporter
import com.harugon.manalog.ui.common.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** 画面共通の集計結果 */
class StatsBundle(
    val snapshot: DataSnapshot,
    val now: Long,
    val calc: StatsCalculator,
    val today: DayStats,
    val streak: StreakSummary,
) {
    val zone get() = snapshot.settings.zone
    /** 学習グループごとの連続達成日数 */
    val groupStreaks: Map<Long, Int> by lazy { calc.groupStreaks() }
    val enabledApps get() = snapshot.apps.filter { it.enabled }
    fun appName(pkg: String): String = snapshot.apps.firstOrNull { it.packageName == pkg }?.displayName ?: pkg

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
    val mood: com.harugon.manalog.domain.logic.MascotMood,
    val aiGenerated: Boolean,
    /** 今日まだお祝いを再生していない（達成直後） */
    val shouldCelebrate: Boolean,
    val date: String,
)

class MainViewModel(private val container: AppContainer) : ViewModel() {

    private val repository = container.repository
    private val settingsRepository = container.settingsRepository

    /** 1分ごとに現在時刻を更新し、日付変更・進行中区間を反映する */
    private val ticker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(30_000)
        }
    }
    private val nowOverride = MutableStateFlow(0L)

    val stats: StateFlow<StatsBundle?> = combine(repository.snapshot, ticker, nowOverride) { snap, now, override ->
        val t = maxOf(now, override)
        val calc = StatsCalculator(snap.toStatsInput(t))
        StatsBundle(snap, t, calc, calc.day(calc.today), calc.streak())
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** null の間は読み込み中 */
    val onboardingCompleted: StateFlow<Boolean?> = settingsRepository.settings.map { it.onboardingCompleted }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val permissionState = MutableStateFlow(SystemStatus())
    val systemStatus: StateFlow<SystemStatus> = combine(permissionState, container.database.collectionStateDao().observe()) { p, c ->
        p.copy(collection = c)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SystemStatus())

    private val cheerSeed = MutableStateFlow(0)

    val cheer: StateFlow<CheerUi?> = combine(stats, cheerSeed) { s, seed ->
        if (s == null) return@combine null
        val settings = s.snapshot.settings
        val ctx = container.cheerService.context(settings, s.calc, s.now)
        val situation = ctx.homeSituation()
        CheerUi(
            message = container.cheerService.line(settings, ctx, situation, seed),
            mood = ctx.mood(),
            aiGenerated = seed == 0 && container.cheerService.isAiLine(settings, ctx, situation),
            shouldCelebrate = ctx.achieved && settings.celebratedDate != ctx.date.toString(),
            date = ctx.date.toString(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val aiCheerState = container.cheerService.aiState

    /** キャラクターをタップ：別のひとこと */
    fun nextCheer() {
        cheerSeed.value = (cheerSeed.value + 1) % 50
    }

    /** 現在のアイコン（切り替え待ちがあればそれ） */
    fun currentIcon(): com.harugon.manalog.launcher.AppIconVariant {
        val pending = stats.value?.snapshot?.settings?.pendingIcon
        return pending?.let { runCatching { com.harugon.manalog.launcher.AppIconVariant.valueOf(it) }.getOrNull() }
            ?: container.appIconManager.current()
    }

    fun selectIcon(variant: com.harugon.manalog.launcher.AppIconVariant) = viewModelScope.launch {
        val longest = stats.value?.streak?.longest ?: 0
        if (!variant.isUnlocked(longest)) return@launch
        if (variant == container.appIconManager.current()) {
            settingsRepository.setPendingIcon(null)
            _messages.value = "アイコンを「${variant.label}」のままにしました"
        } else {
            settingsRepository.setPendingIcon(variant.name)
            _messages.value = "アプリを閉じると、ホーム画面のアイコンが「${variant.label}」に変わります"
        }
    }

    fun markCelebrated(date: String) = viewModelScope.launch { settingsRepository.setCelebrated(date) }

    /** 画面表示中に Gemini Nano で当日のひとことを作る（推論は前面のときだけ許可されるため） */
    fun refreshCheer(force: Boolean = false) = viewModelScope.launch {
        runCatching {
            val now = System.currentTimeMillis()
            val snap = container.repository.loadSnapshot()
            if (!snap.settings.onboardingCompleted) return@launch
            val calc = StatsCalculator(snap.toStatsInput(now))
            container.cheerService.refreshInForeground(snap.settings, container.cheerService.context(snap.settings, calc, now), now, force)
            if (force) cheerSeed.value = 0
        }
    }

    fun setAiCheerEnabled(v: Boolean) = viewModelScope.launch {
        if (v) {
            settingsRepository.setAiCheerEnabled(true)
            refreshCheer()
        } else {
            container.cheerService.disable()
        }
    }

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    private val _messages = MutableStateFlow<String?>(null)
    val messages: StateFlow<String?> = _messages.asStateFlow()
    fun consumeMessage() { _messages.value = null }

    fun refreshPermissions() {
        permissionState.value = permissionState.value.copy(
            usageGranted = container.usageAccess.hasPermission(),
            notificationGranted = container.notificationHelper.hasPermission(),
            promotedAllowed = container.liveNotifier.canPromote(),
            exactAlarmAllowed = container.studyTimerNotifier.canScheduleExact(),
        )
    }

    /** 画面復帰時の即時取得（定期Workerと同じ処理・排他制御） */
    fun sync(evaluateNotifications: Boolean = true) {
        refreshPermissions()
        if (_syncing.value) return
        viewModelScope.launch {
            _syncing.value = true
            try {
                container.syncUseCase.sync(evaluateNotifications = evaluateNotifications)
                nowOverride.value = System.currentTimeMillis()
                refreshCheer()
            } catch (_: Exception) {
            } finally {
                _syncing.value = false
            }
        }
    }

    fun usageSettingsIntent(): Intent = container.usageAccess.settingsIntent()

    suspend fun studyLaunchIntent(preferred: String? = null): Intent? {
        if (preferred != null) container.installedApps.launchIntent(preferred)?.let { return it }
        val pkgs = stats.value?.enabledApps?.map { it.packageName } ?: return null
        return container.syncUseCase.studyLaunchIntent(pkgs)
    }

    /**
     * 「学習をはじめる」：学習セッション（Live Update）を開始し、起動する対象アプリのIntentを返す。
     * 起動できるアプリがない場合は null（アプリ選択画面へ）。
     */
    suspend fun startStudy(preferred: String? = null): Intent? {
        val intent = studyLaunchIntent(preferred) ?: return null
        val pkg = intent.`package` ?: intent.component?.packageName
        // 画面が裏に回っても処理が続くようアプリ全体のスコープで開始する
        (container.appContext as com.harugon.manalog.ManaLogApp).appScope.launch {
            runCatching { container.liveSession.start(pkg) }
        }
        return intent
    }

    fun promotionSettingsIntent(): Intent = container.liveNotifier.promotionSettingsIntent()

    fun setLiveUpdateEnabled(v: Boolean) = viewModelScope.launch {
        settingsRepository.setLiveUpdateEnabled(v)
        if (!v) container.liveSession.stop()
    }

    fun launchIntentFor(pkg: String): Intent? = container.installedApps.launchIntent(pkg)

    fun appIcon(pkg: String) = container.installedApps.icon(pkg)

    // ---- 勉強タイマー ----

    /** 動いている（または終了して記録待ちの）タイマー */
    val timer: StateFlow<com.harugon.manalog.domain.logic.StudyTimerState?> =
        container.studyTimer.state.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun startTimer(mode: com.harugon.manalog.domain.logic.TimerMode, groupId: Long?) = viewModelScope.launch {
        container.studyTimer.start(mode, groupId)
        refreshPermissions()
    }

    fun pauseTimer() = viewModelScope.launch { container.studyTimer.pause() }
    fun resumeTimer() = viewModelScope.launch { container.studyTimer.resume() }
    fun skipBreak() = viewModelScope.launch { container.studyTimer.skipBreak() }

    /** 画面の時計がフェーズの切り替わりに達したとき（お知らせ・通知を更新） */
    fun reconcileTimer() = viewModelScope.launch { container.studyTimer.reconcile() }

    fun finishTimer(memo: String?, record: Boolean, groupId: Long? = null) = viewModelScope.launch {
        val subject = if (record) com.harugon.manalog.domain.usecase.StudyTimerManager.Subject(groupId) else null
        val result = container.studyTimer.finish(memo, record, subject) ?: return@launch
        _messages.value = when {
            !record -> "タイマーの記録を破棄しました"
            result.tooShort -> "1分未満のため記録しませんでした"
            else -> "${Format.duration(result.recordedSeconds)}を記録しました"
        }
        if (result.recordedSeconds > 0) container.syncUseCase.sync(evaluateNotifications = true)
    }

    fun setTimerConfig(config: com.harugon.manalog.domain.logic.TimerConfig) = viewModelScope.launch {
        settingsRepository.setTimerConfig(config)
    }

    fun setTimerSelection(mode: com.harugon.manalog.domain.logic.TimerMode, groupId: Long?) = viewModelScope.launch {
        settingsRepository.setTimerSelection(mode, groupId)
    }

    fun setTimerKeepScreenOn(v: Boolean) = viewModelScope.launch { settingsRepository.setTimerKeepScreenOn(v) }

    fun canScheduleExactAlarm(): Boolean = container.studyTimerNotifier.canScheduleExact()
    fun exactAlarmSettingsIntent(): Intent = container.studyTimerNotifier.exactAlarmSettingsIntent()

    // ---- 手動記録 ----

    fun saveManual(id: Long?, start: Long, end: Long, memo: String?, groupId: Long? = null) = viewModelScope.launch {
        repository.saveManual(id, start, end, memo, System.currentTimeMillis(), groupId)
        _messages.value = if (id == null) "手動記録を追加しました" else "手動記録を更新しました"
        // 手動記録で目標達成に至った場合の達成判定
        container.syncUseCase.sync(evaluateNotifications = true)
    }

    fun deleteManual(id: Long) = viewModelScope.launch {
        repository.deleteManual(id)
        _messages.value = "手動記録を削除しました"
    }

    // ---- 設定 ----

    fun setGoal(minutes: Int) = viewModelScope.launch {
        val today = stats.value?.calc?.today ?: LocalDate.now()
        repository.setGoal(minutes, today, System.currentTimeMillis())
        _messages.value = "目標を変更しました（明日から適用）"
    }

    // ---- 学習グループ ----

    fun saveGroup(id: Long?, name: String, colorKey: String, goalMinutes: Int, packages: Set<String>) = viewModelScope.launch {
        val today = stats.value?.calc?.today ?: LocalDate.now()
        repository.saveGroup(id, name, colorKey, goalMinutes, packages, today, System.currentTimeMillis())
        _messages.value = if (id == null) "グループ「${name.trim()}」を作成しました" else "グループを更新しました"
    }

    fun deleteGroup(id: Long) = viewModelScope.launch {
        repository.deleteGroup(id)
        // グループがなくなったら合計モードに戻す
        if (repository.loadSnapshot().groups.isEmpty()) settingsRepository.setAchievementMode(com.harugon.manalog.domain.model.AchievementMode.TOTAL)
        _messages.value = "グループを削除しました"
    }

    fun setAchievementMode(mode: com.harugon.manalog.domain.model.AchievementMode) = viewModelScope.launch {
        settingsRepository.setAchievementMode(mode)
    }

    fun setRestDay(date: LocalDate, rest: Boolean) = viewModelScope.launch {
        repository.setRestDay(date, rest, System.currentTimeMillis())
    }

    fun setZoneToDevice() = viewModelScope.launch {
        settingsRepository.setZoneId(java.time.ZoneId.systemDefault().id)
    }

    fun setNotificationsEnabled(v: Boolean) = viewModelScope.launch { settingsRepository.setNotificationsEnabled(v) }
    fun setAchievementEnabled(v: Boolean) = viewModelScope.launch { settingsRepository.setAchievementEnabled(v) }
    fun setRuleEnabled(rule: SettingsRepository.Rule, v: Boolean) = viewModelScope.launch { settingsRepository.setRuleEnabled(rule, v) }
    fun setRuleWindow(rule: SettingsRepository.Rule, w: MinuteWindow) = viewModelScope.launch { settingsRepository.setRuleWindow(rule, w) }
    fun setQuiet(w: MinuteWindow) = viewModelScope.launch { settingsRepository.setQuiet(w) }
    fun setMaxReminders(v: Int) = viewModelScope.launch { settingsRepository.setMaxReminders(v) }
    fun setReminderInterval(min: Int) = viewModelScope.launch { settingsRepository.setReminderInterval(min) }
    fun setSkipMorning(v: Boolean) = viewModelScope.launch { settingsRepository.setSkipMorningWhenStreak(v) }

    fun deleteAppHistory(pkg: String) = viewModelScope.launch {
        repository.deleteAppHistory(pkg)
        _messages.value = "アプリの履歴を削除しました"
    }

    fun deleteHistory() = viewModelScope.launch {
        repository.deleteHistory(System.currentTimeMillis())
        container.notificationHelper.cancelAll()
        _messages.value = "学習履歴を削除しました"
        sync(evaluateNotifications = false)
    }

    fun resetAll(onDone: () -> Unit) = viewModelScope.launch {
        container.resetAll()
        onDone()
    }

    fun exportCsv(uri: Uri) = viewModelScope.launch {
        val bundle = stats.value ?: return@launch
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                container.appContext.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(CsvExporter.export(bundle.snapshot, bundle.calc).toByteArray(Charsets.UTF_8))
                } ?: error("cannot open")
            }.isSuccess
        }
        _messages.value = if (ok) "CSVを書き出しました" else "CSVの書き出しに失敗しました"
    }
}
