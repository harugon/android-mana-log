package com.harugon.manalog.ui

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.harugon.manalog.AppContainer
import com.harugon.manalog.data.local.CollectionStateEntity
import com.harugon.manalog.data.prefs.SettingsRepository
import com.harugon.manalog.ManaLogApp
import com.harugon.manalog.data.repository.DataSnapshot
import com.harugon.manalog.domain.logic.GettingStarted
import com.harugon.manalog.domain.logic.GrowthCalculator
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.logic.MinuteWindow
import com.harugon.manalog.domain.logic.StatsCalculator
import com.harugon.manalog.domain.logic.StudyRhythm
import com.harugon.manalog.domain.logic.StudyRhythmAnalyzer
import com.harugon.manalog.domain.logic.StudyTimerState
import com.harugon.manalog.domain.logic.TimerConfig
import com.harugon.manalog.domain.logic.TimerMode
import com.harugon.manalog.domain.model.AchievementMode
import com.harugon.manalog.domain.model.CoverageStatus
import com.harugon.manalog.domain.model.DayStats
import com.harugon.manalog.domain.model.GrowthCelebration
import com.harugon.manalog.domain.model.GrowthState
import com.harugon.manalog.domain.model.StreakSummary
import com.harugon.manalog.domain.usecase.CsvExporter
import com.harugon.manalog.domain.usecase.StudyTimerManager
import com.harugon.manalog.launcher.AppIconVariant
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.forest.ForestImage
import com.harugon.manalog.ui.forest.ForestScene
import com.harugon.manalog.ui.forest.ForestScenes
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
        val growth = GrowthCalculator.compute(snap.toStatsInput(t))
        StatsBundle(snap, t, calc, calc.day(calc.today), calc.streak(), growth)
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
        val ctx = container.cheerService.context(settings, s.calc, s.now, s.growth)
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

    // ---- ともしび育成・学習の森 ----

    /**
     * まだ見ていない成長演出。既存ユーザーの初回は過去分をまとめた案内（isIntroduction）にする。
     * 報酬が何もない初回は、案内を出さずに導入済みにする。
     */
    val celebration: StateFlow<GrowthCelebration?> = stats.map { s ->
        if (s == null || !s.snapshot.settings.onboardingCompleted) return@map null
        val g = s.snapshot.settings.growth
        val c = if (g.introduced) {
            GrowthCalculator.celebration(s.growth, g.seenRewardIds)
        } else {
            GrowthCalculator.celebration(s.growth, emptySet(), isIntroduction = true)
        }
        if (c == null && !g.introduced) settingsRepository.setGrowthIntroduced()
        c
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 成長演出を確認した（同じ報酬の演出を繰り返さない） */
    fun acknowledgeCelebration(c: GrowthCelebration) = viewModelScope.launch {
        settingsRepository.markRewardsSeen(c.rewardIds)
    }

    /** 森の描画状態。時間帯・季節は端末の現地時刻で決める（演出のみ） */
    fun forestScene(s: StatsBundle, now: Long = s.now): ForestScene =
        ForestScenes.of(s.growth, s.snapshot.settings.growth, now)

    fun setGrowthHomeVisible(v: Boolean) = viewModelScope.launch { settingsRepository.setGrowthHomeVisible(v) }
    fun setGrowthHomeCollapsed(v: Boolean) = viewModelScope.launch { settingsRepository.setGrowthHomeCollapsed(v) }
    fun setGrowthAnimation(v: Boolean) = viewModelScope.launch { settingsRepository.setGrowthAnimation(v) }
    fun setForestTimeOfDay(v: Boolean) = viewModelScope.launch { settingsRepository.setForestTimeOfDay(v) }
    fun setForestSeason(v: Boolean) = viewModelScope.launch { settingsRepository.setForestSeason(v) }

    /** 森の画像を保存・共有する（P1） */
    fun saveForestImage(bitmap: android.graphics.Bitmap, share: Boolean) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                if (share) ForestImage.share(container.appContext, bitmap)
                else ForestImage.saveToGallery(container.appContext, bitmap)
            }
        }
        if (share) {
            (result.getOrNull() as? Intent)?.let { intent -> _shareRequests.value = intent } ?: run { _messages.value = "画像を共有できませんでした" }
        } else {
            _messages.value = if (result.isSuccess) "森の画像を「ピクチャ」に保存しました" else "画像を保存できませんでした"
        }
    }

    private val _shareRequests = MutableStateFlow<Intent?>(null)
    val shareRequests: StateFlow<Intent?> = _shareRequests.asStateFlow()
    fun consumeShareRequest() { _shareRequests.value = null }

    /** キャラクターをタップ：別のひとこと */
    fun nextCheer() {
        cheerSeed.value = (cheerSeed.value + 1) % 50
    }

    /** 現在のアイコン（切り替え待ちがあればそれ） */
    fun currentIcon(): AppIconVariant {
        val pending = stats.value?.snapshot?.settings?.pendingIcon
        return pending?.let { runCatching { AppIconVariant.valueOf(it) }.getOrNull() }
            ?: container.appIconManager.current()
    }

    fun selectIcon(variant: AppIconVariant) = viewModelScope.launch {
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
        (container.appContext as ManaLogApp).appScope.launch {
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
    val timer: StateFlow<StudyTimerState?> =
        container.studyTimer.state.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun startTimer(mode: TimerMode, groupId: Long?) = viewModelScope.launch {
        container.studyTimer.start(mode, groupId)
        refreshPermissions()
    }

    /**
     * ホームの「まずは少しだけ」：前回の教科で、指定した分数のカウントダウンをすぐに始める。
     * タイマーの設定（いつもの時間）は変えない。
     */
    fun quickStartTimer(minutes: Int) = viewModelScope.launch {
        val s = stats.value
        val groupId = s?.snapshot?.settings?.timer?.lastGroupId?.takeIf { id -> s.snapshot.groups.any { it.id == id } }
        container.studyTimer.start(TimerMode.COUNTDOWN, groupId, countdownMinutes = minutes)
        refreshPermissions()
    }

    private val _recordedPulse = MutableStateFlow(0)

    /** タイマーで記録できるたびに増える（お祝いの演出に使う） */
    val recordedPulse: StateFlow<Int> = _recordedPulse.asStateFlow()

    fun pauseTimer() = viewModelScope.launch { container.studyTimer.pause() }
    fun resumeTimer() = viewModelScope.launch { container.studyTimer.resume() }
    fun skipBreak() = viewModelScope.launch { container.studyTimer.skipBreak() }

    /** 画面の時計がフェーズの切り替わりに達したとき（お知らせ・通知を更新） */
    fun reconcileTimer() = viewModelScope.launch { container.studyTimer.reconcile() }

    fun finishTimer(memo: String?, record: Boolean, groupId: Long? = null) = viewModelScope.launch {
        val subject = if (record) StudyTimerManager.Subject(groupId) else null
        val result = container.studyTimer.finish(memo, record, subject) ?: return@launch
        _messages.value = when {
            !record -> "タイマーの記録を破棄しました"
            result.tooShort -> "1分未満のため記録しませんでした"
            else -> "${Format.duration(result.recordedSeconds)}を記録しました"
        }
        if (result.recordedSeconds > 0) {
            _recordedPulse.value++
            container.syncUseCase.sync(evaluateNotifications = true)
        }
    }

    fun setTimerConfig(config: TimerConfig) = viewModelScope.launch {
        settingsRepository.setTimerConfig(config)
    }

    fun setTimerSelection(mode: TimerMode, groupId: Long?) = viewModelScope.launch {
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
        if (repository.loadSnapshot().groups.isEmpty()) settingsRepository.setAchievementMode(AchievementMode.TOTAL)
        _messages.value = "グループを削除しました"
    }

    fun setAchievementMode(mode: AchievementMode) = viewModelScope.launch {
        settingsRepository.setAchievementMode(mode)
    }

    // ---- はじめの一歩 ----

    fun dismissGuide() = viewModelScope.launch { settingsRepository.setGuideDismissed() }
    fun markForestVisited() = viewModelScope.launch { settingsRepository.markForestVisited() }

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
    fun setSmartTiming(v: Boolean) = viewModelScope.launch { settingsRepository.setSmartTiming(v) }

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
