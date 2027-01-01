package com.harugon.manalog.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.harugon.manalog.domain.logic.MinuteWindow
import com.harugon.manalog.domain.logic.NotificationConfig
import com.harugon.manalog.domain.logic.ReminderRule
import com.harugon.manalog.domain.logic.StudyTimer
import com.harugon.manalog.domain.logic.StudyTimerState
import com.harugon.manalog.domain.logic.TimerConfig
import com.harugon.manalog.domain.logic.TimerMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.ZoneId

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val consentAt: Long? = null,
    /** 初期設定完了時刻。これより前の日は対象外として扱う */
    val setupAt: Long? = null,
    /** 学習タイムゾーン（初期値は端末のタイムゾーン） */
    val zoneId: String = ZoneId.systemDefault().id,
    val notification: NotificationConfig = NotificationConfig(),
    /** 学習セッションの Live Update（API 37 MetricStyle）を使う */
    val liveUpdateEnabled: Boolean = true,
    val liveSession: LiveSessionState? = null,
    /** 端末内の Gemini Nano で応援メッセージを作る */
    val aiCheerEnabled: Boolean = true,
    val cheerCache: CheerCache? = null,
    val cheerLastAttemptAt: Long? = null,
    /** 達成のお祝いアニメーションを再生した日 */
    val celebratedDate: String? = null,
    /** 最後にホームで、ともしびに会った時刻（しばらくぶりに開いたとき、駆け寄ってくる） */
    val homeVisitedAt: Long? = null,
    /** 今日まだ学習していないとき、ともしびが「少しだけ一緒に」と誘う */
    val offersEnabled: Boolean = true,
    /** 誘いを「またあとで」と断った日（その日はもう誘わない） */
    val offerDeclinedDate: String? = null,
    /** 次にアプリが裏に回ったときに切り替えるアイコン（AppIconVariant.name） */
    val pendingIcon: String? = null,
    /** 1日の達成条件（合計 or すべての学習グループ） */
    val achievementMode: com.harugon.manalog.domain.model.AchievementMode = com.harugon.manalog.domain.model.AchievementMode.TOTAL,
    /** 勉強タイマーの設定 */
    val timer: TimerPrefs = TimerPrefs(),
    /** ともしび育成・学習の森（F20）の表示状態 */
    val growth: GrowthPrefs = GrowthPrefs(),
    /** 使い始めの「はじめの一歩」 */
    val guide: GuidePrefs = GuidePrefs(),
) {
    val zone: ZoneId get() = runCatching { ZoneId.of(zoneId) }.getOrDefault(ZoneId.systemDefault())
}

/** 勉強タイマーの設定（前回の選択を覚えておく） */
data class TimerPrefs(
    val config: TimerConfig = TimerConfig(),
    val lastMode: TimerMode = TimerMode.POMODORO,
    val lastGroupId: Long? = null,
    /** タイマーを動かしている間は画面を消さない */
    val keepScreenOn: Boolean = true,
)

/**
 * 育成機能の設定と表示状態（仕様 12.3 / 14）。
 * 経験値・レベル・解放状態は学習履歴から算出するため保存しない。
 */
data class GrowthPrefs(
    /** 成長演出を確認した報酬ID */
    val seenRewardIds: Set<String> = emptySet(),
    /** 達成通知で告知した報酬ID（同じ報酬を二度通知しない） */
    val notifiedRewardIds: Set<String> = emptySet(),
    /** 既存の学習履歴からの初回案内を済ませた（既存ユーザーの移行） */
    val introduced: Boolean = false,
    /** ホームに育成カードを表示する */
    val homeVisible: Boolean = true,
    /** ホームの育成カードを折りたたむ */
    val homeCollapsed: Boolean = false,
    /** 成長アニメーション */
    val animation: Boolean = true,
    /** 森の時間帯演出 */
    val timeOfDay: Boolean = true,
    /** 季節演出（P2） */
    val season: Boolean = true,
)

/** 使い始めの「はじめの一歩」（達成状況は記録から判定し、ここには保存しない） */
data class GuidePrefs(
    /** ホームのチェックリストを閉じた */
    val dismissed: Boolean = false,
    /** 学習の森を開いたことがある */
    val forestVisited: Boolean = false,
)

/** AIで作った当日の応援メッセージ */
data class CheerCache(val date: String, val payload: String, val model: String?)

/** ユーザーが開始した学習セッション（Live Update 表示中） */
data class LiveSessionState(
    val startedAt: Long,
    val packageName: String?,
    /** 前回更新時の今日の学習秒数（進んでいるか＝学習中かの判定に使う） */
    val lastTotalSeconds: Long,
    val lastProgressAt: Long,
)

/**
 * 端末設定値（DataStore）。個別アプリの記録・集計は Room を単一の信頼できるデータ源とする。
 */
class SettingsRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING = booleanPreferencesKey("onboarding_completed")
        val CONSENT_AT = longPreferencesKey("consent_at")
        val SETUP_AT = longPreferencesKey("setup_at")
        val ZONE_ID = stringPreferencesKey("zone_id")

        val LIVE_ENABLED = booleanPreferencesKey("live_update_enabled")
        val LIVE_STARTED = longPreferencesKey("live_started_at")
        val LIVE_PKG = stringPreferencesKey("live_package")
        val LIVE_LAST_TOTAL = longPreferencesKey("live_last_total")
        val LIVE_LAST_PROGRESS = longPreferencesKey("live_last_progress_at")

        val AI_CHEER = booleanPreferencesKey("ai_cheer_enabled")
        val CHEER_DATE = stringPreferencesKey("cheer_date")
        val CHEER_PAYLOAD = stringPreferencesKey("cheer_payload")
        val CHEER_MODEL = stringPreferencesKey("cheer_model")
        val CHEER_ATTEMPT = longPreferencesKey("cheer_last_attempt")
        val CELEBRATED = stringPreferencesKey("celebrated_date")
        val HOME_VISITED = longPreferencesKey("home_visited_at")
        val OFFERS = booleanPreferencesKey("mascot_offers_enabled")
        val OFFER_DECLINED = stringPreferencesKey("mascot_offer_declined_date")
        val PENDING_ICON = stringPreferencesKey("pending_icon")
        val ACHIEVEMENT_MODE = stringPreferencesKey("achievement_mode")

        val TIMER_STATE = stringPreferencesKey("timer_state")
        val TIMER_FOCUS = intPreferencesKey("timer_focus_min")
        val TIMER_SHORT = intPreferencesKey("timer_short_break_min")
        val TIMER_LONG = intPreferencesKey("timer_long_break_min")
        val TIMER_LONG_EVERY = intPreferencesKey("timer_long_break_every")
        val TIMER_COUNTDOWN = intPreferencesKey("timer_countdown_min")
        val TIMER_MODE = stringPreferencesKey("timer_last_mode")
        val TIMER_GROUP = longPreferencesKey("timer_last_group")
        val TIMER_KEEP_SCREEN = booleanPreferencesKey("timer_keep_screen_on")
        val G_SEEN = stringSetPreferencesKey("growth_seen_rewards")
        val G_NOTIFIED = stringSetPreferencesKey("growth_notified_rewards")
        val G_INTRODUCED = booleanPreferencesKey("growth_introduced")
        val G_HOME = booleanPreferencesKey("growth_home_visible")
        val G_COLLAPSED = booleanPreferencesKey("growth_home_collapsed")
        val G_ANIMATION = booleanPreferencesKey("growth_animation")
        val G_TIME = booleanPreferencesKey("forest_time_of_day")
        val G_SEASON = booleanPreferencesKey("forest_season")
        val GUIDE_DISMISSED = booleanPreferencesKey("guide_dismissed")
        val GUIDE_FOREST = booleanPreferencesKey("guide_forest_visited")

        val N_ENABLED = booleanPreferencesKey("notif_enabled")
        val N_ACHIEVEMENT = booleanPreferencesKey("notif_achievement")
        val N_QUIET_START = intPreferencesKey("notif_quiet_start")
        val N_QUIET_END = intPreferencesKey("notif_quiet_end")
        val N_MAX = intPreferencesKey("notif_max_per_day")
        val N_INTERVAL = intPreferencesKey("notif_interval_min")
        val N_SKIP_MORNING = booleanPreferencesKey("notif_skip_morning_streak")
        val N_SMART = booleanPreferencesKey("notif_smart_timing")

        fun ruleEnabled(name: String) = booleanPreferencesKey("notif_${name}_enabled")
        fun ruleStart(name: String) = intPreferencesKey("notif_${name}_start")
        fun ruleEnd(name: String) = intPreferencesKey("notif_${name}_end")
    }

    enum class Rule(val key: String) { MORNING("morning"), NOT_STARTED("not_started"), GOAL_REMAINING("goal_remaining"), STREAK_KEEP("streak_keep"), RESUME("resume") }

    val settings: Flow<AppSettings> = context.dataStore.data.map { it.toSettings() }

    /** 動いている（または終了して記録待ちの）勉強タイマー */
    val timerState: Flow<StudyTimerState?> = context.dataStore.data.map { StudyTimer.decode(it[Keys.TIMER_STATE]) }

    suspend fun current(): AppSettings = settings.first()

    private fun Preferences.toSettings(): AppSettings {
        val d = NotificationConfig()
        fun rule(r: Rule, def: ReminderRule) = ReminderRule(
            enabled = this[Keys.ruleEnabled(r.key)] ?: def.enabled,
            window = MinuteWindow(
                this[Keys.ruleStart(r.key)] ?: def.window.startMinute,
                this[Keys.ruleEnd(r.key)] ?: def.window.endMinute,
            ),
        )
        return AppSettings(
            onboardingCompleted = this[Keys.ONBOARDING] ?: false,
            consentAt = this[Keys.CONSENT_AT],
            setupAt = this[Keys.SETUP_AT],
            zoneId = this[Keys.ZONE_ID] ?: ZoneId.systemDefault().id,
            notification = NotificationConfig(
                enabled = this[Keys.N_ENABLED] ?: d.enabled,
                morning = rule(Rule.MORNING, d.morning),
                notStarted = rule(Rule.NOT_STARTED, d.notStarted),
                goalRemaining = rule(Rule.GOAL_REMAINING, d.goalRemaining),
                streakKeep = rule(Rule.STREAK_KEEP, d.streakKeep),
                resume = rule(Rule.RESUME, d.resume),
                achievementEnabled = this[Keys.N_ACHIEVEMENT] ?: d.achievementEnabled,
                quiet = MinuteWindow(this[Keys.N_QUIET_START] ?: d.quiet.startMinute, this[Keys.N_QUIET_END] ?: d.quiet.endMinute),
                maxRemindersPerDay = this[Keys.N_MAX] ?: d.maxRemindersPerDay,
                minReminderIntervalMinutes = this[Keys.N_INTERVAL] ?: d.minReminderIntervalMinutes,
                skipMorningWhenStreak = this[Keys.N_SKIP_MORNING] ?: d.skipMorningWhenStreak,
                smartTiming = this[Keys.N_SMART] ?: d.smartTiming,
            ),
            liveUpdateEnabled = this[Keys.LIVE_ENABLED] ?: true,
            aiCheerEnabled = this[Keys.AI_CHEER] ?: true,
            cheerCache = this[Keys.CHEER_DATE]?.let { CheerCache(it, this[Keys.CHEER_PAYLOAD].orEmpty(), this[Keys.CHEER_MODEL]) },
            cheerLastAttemptAt = this[Keys.CHEER_ATTEMPT],
            celebratedDate = this[Keys.CELEBRATED],
            homeVisitedAt = this[Keys.HOME_VISITED],
            offersEnabled = this[Keys.OFFERS] ?: true,
            offerDeclinedDate = this[Keys.OFFER_DECLINED],
            pendingIcon = this[Keys.PENDING_ICON],
            achievementMode = this[Keys.ACHIEVEMENT_MODE]
                ?.let { runCatching { com.harugon.manalog.domain.model.AchievementMode.valueOf(it) }.getOrNull() }
                ?: com.harugon.manalog.domain.model.AchievementMode.TOTAL,
            timer = TimerPrefs(
                config = TimerConfig(
                    focusMinutes = this[Keys.TIMER_FOCUS] ?: 25,
                    shortBreakMinutes = this[Keys.TIMER_SHORT] ?: 5,
                    longBreakMinutes = this[Keys.TIMER_LONG] ?: 15,
                    longBreakEvery = this[Keys.TIMER_LONG_EVERY] ?: 4,
                    countdownMinutes = this[Keys.TIMER_COUNTDOWN] ?: 30,
                ).normalized(),
                lastMode = this[Keys.TIMER_MODE]?.let { runCatching { TimerMode.valueOf(it) }.getOrNull() } ?: TimerMode.POMODORO,
                lastGroupId = this[Keys.TIMER_GROUP],
                keepScreenOn = this[Keys.TIMER_KEEP_SCREEN] ?: true,
            ),
            growth = GrowthPrefs(
                seenRewardIds = this[Keys.G_SEEN].orEmpty(),
                notifiedRewardIds = this[Keys.G_NOTIFIED].orEmpty(),
                introduced = this[Keys.G_INTRODUCED] ?: false,
                homeVisible = this[Keys.G_HOME] ?: true,
                homeCollapsed = this[Keys.G_COLLAPSED] ?: false,
                animation = this[Keys.G_ANIMATION] ?: true,
                timeOfDay = this[Keys.G_TIME] ?: true,
                season = this[Keys.G_SEASON] ?: true,
            ),
            guide = GuidePrefs(
                dismissed = this[Keys.GUIDE_DISMISSED] ?: false,
                forestVisited = this[Keys.GUIDE_FOREST] ?: false,
            ),
            liveSession = this[Keys.LIVE_STARTED]?.let { started ->
                LiveSessionState(
                    startedAt = started,
                    packageName = this[Keys.LIVE_PKG],
                    lastTotalSeconds = this[Keys.LIVE_LAST_TOTAL] ?: 0L,
                    lastProgressAt = this[Keys.LIVE_LAST_PROGRESS] ?: started,
                )
            },
        )
    }

    suspend fun setConsent(at: Long) = context.dataStore.edit { it[Keys.CONSENT_AT] = at }

    suspend fun completeOnboarding(at: Long) = context.dataStore.edit {
        it[Keys.ONBOARDING] = true
        if (it[Keys.SETUP_AT] == null) it[Keys.SETUP_AT] = at
        if (it[Keys.ZONE_ID] == null) it[Keys.ZONE_ID] = ZoneId.systemDefault().id
    }

    suspend fun resetSetupAt(at: Long) = context.dataStore.edit { it[Keys.SETUP_AT] = at }

    suspend fun setZoneId(zoneId: String) = context.dataStore.edit { it[Keys.ZONE_ID] = zoneId }

    suspend fun setNotificationsEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.N_ENABLED] = enabled }
    suspend fun setAchievementEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.N_ACHIEVEMENT] = enabled }
    suspend fun setRuleEnabled(rule: Rule, enabled: Boolean) = context.dataStore.edit { it[Keys.ruleEnabled(rule.key)] = enabled }
    suspend fun setRuleWindow(rule: Rule, window: MinuteWindow) = context.dataStore.edit {
        it[Keys.ruleStart(rule.key)] = window.startMinute
        it[Keys.ruleEnd(rule.key)] = window.endMinute
    }
    suspend fun setQuiet(window: MinuteWindow) = context.dataStore.edit {
        it[Keys.N_QUIET_START] = window.startMinute
        it[Keys.N_QUIET_END] = window.endMinute
    }
    suspend fun setMaxReminders(value: Int) = context.dataStore.edit { it[Keys.N_MAX] = value.coerceIn(0, 5) }
    suspend fun setReminderInterval(minutes: Int) = context.dataStore.edit { it[Keys.N_INTERVAL] = minutes.coerceIn(60, 12 * 60) }
    suspend fun setSkipMorningWhenStreak(value: Boolean) = context.dataStore.edit { it[Keys.N_SKIP_MORNING] = value }
    suspend fun setSmartTiming(value: Boolean) = context.dataStore.edit { it[Keys.N_SMART] = value }

    suspend fun setLiveUpdateEnabled(v: Boolean) = context.dataStore.edit { it[Keys.LIVE_ENABLED] = v }

    suspend fun saveLiveSession(state: LiveSessionState?) = context.dataStore.edit {
        if (state == null) {
            it.remove(Keys.LIVE_STARTED); it.remove(Keys.LIVE_PKG); it.remove(Keys.LIVE_LAST_TOTAL); it.remove(Keys.LIVE_LAST_PROGRESS)
        } else {
            it[Keys.LIVE_STARTED] = state.startedAt
            if (state.packageName != null) it[Keys.LIVE_PKG] = state.packageName else it.remove(Keys.LIVE_PKG)
            it[Keys.LIVE_LAST_TOTAL] = state.lastTotalSeconds
            it[Keys.LIVE_LAST_PROGRESS] = state.lastProgressAt
        }
    }

    suspend fun setAiCheerEnabled(v: Boolean) = context.dataStore.edit {
        it[Keys.AI_CHEER] = v
        if (!v) { it.remove(Keys.CHEER_DATE); it.remove(Keys.CHEER_PAYLOAD); it.remove(Keys.CHEER_MODEL) }
    }

    suspend fun saveCheerCache(cache: CheerCache) = context.dataStore.edit {
        it[Keys.CHEER_DATE] = cache.date
        it[Keys.CHEER_PAYLOAD] = cache.payload
        if (cache.model != null) it[Keys.CHEER_MODEL] = cache.model else it.remove(Keys.CHEER_MODEL)
    }

    suspend fun setCheerAttempt(at: Long) = context.dataStore.edit { it[Keys.CHEER_ATTEMPT] = at }

    suspend fun clearCheerCache() = context.dataStore.edit {
        it.remove(Keys.CHEER_DATE); it.remove(Keys.CHEER_PAYLOAD); it.remove(Keys.CHEER_MODEL); it.remove(Keys.CHEER_ATTEMPT)
    }

    suspend fun setAchievementMode(mode: com.harugon.manalog.domain.model.AchievementMode) =
        context.dataStore.edit { it[Keys.ACHIEVEMENT_MODE] = mode.name }

    suspend fun setPendingIcon(name: String?) = context.dataStore.edit {
        if (name == null) it.remove(Keys.PENDING_ICON) else it[Keys.PENDING_ICON] = name
    }

    suspend fun setCelebrated(date: String) = context.dataStore.edit { it[Keys.CELEBRATED] = date }

    suspend fun setHomeVisited(at: Long) = context.dataStore.edit { it[Keys.HOME_VISITED] = at }

    suspend fun setOffersEnabled(v: Boolean) = context.dataStore.edit { it[Keys.OFFERS] = v }
    suspend fun setOfferDeclined(date: String) = context.dataStore.edit { it[Keys.OFFER_DECLINED] = date }

    // ---- 勉強タイマー ----

    suspend fun currentTimer(): StudyTimerState? = timerState.first()

    suspend fun saveTimer(state: StudyTimerState?) = context.dataStore.edit {
        if (state == null) it.remove(Keys.TIMER_STATE) else it[Keys.TIMER_STATE] = StudyTimer.encode(state)
    }

    suspend fun setTimerConfig(config: TimerConfig) = context.dataStore.edit {
        val c = config.normalized()
        it[Keys.TIMER_FOCUS] = c.focusMinutes
        it[Keys.TIMER_SHORT] = c.shortBreakMinutes
        it[Keys.TIMER_LONG] = c.longBreakMinutes
        it[Keys.TIMER_LONG_EVERY] = c.longBreakEvery
        it[Keys.TIMER_COUNTDOWN] = c.countdownMinutes
    }

    /** 前回選んだモードと教科（次回の初期値） */
    suspend fun setTimerSelection(mode: TimerMode, groupId: Long?) = context.dataStore.edit {
        it[Keys.TIMER_MODE] = mode.name
        if (groupId == null) it.remove(Keys.TIMER_GROUP) else it[Keys.TIMER_GROUP] = groupId
    }

    suspend fun setTimerKeepScreenOn(v: Boolean) = context.dataStore.edit { it[Keys.TIMER_KEEP_SCREEN] = v }

    // ---- ともしび育成・学習の森 ----

    /** 報酬を確認済みにする（初回案内もあわせて完了にする） */
    suspend fun markRewardsSeen(ids: Set<String>) = context.dataStore.edit {
        it[Keys.G_SEEN] = it[Keys.G_SEEN].orEmpty() + ids
        it[Keys.G_NOTIFIED] = it[Keys.G_NOTIFIED].orEmpty() + ids
        it[Keys.G_INTRODUCED] = true
    }

    suspend fun markRewardsNotified(ids: Set<String>) = context.dataStore.edit {
        it[Keys.G_NOTIFIED] = it[Keys.G_NOTIFIED].orEmpty() + ids
    }

    /**
     * 初回案内なしで導入済みにする（到達済みの報酬がない場合）。
     * 既存ユーザーで報酬がある場合は、確認済みにするまで初回案内を出す。
     */
    suspend fun setGrowthIntroduced() = context.dataStore.edit { it[Keys.G_INTRODUCED] = true }

    /** 履歴削除：育成の表示状態を初期化する（表示設定は残す） */
    suspend fun resetGrowthProgress() = context.dataStore.edit {
        it.remove(Keys.G_SEEN)
        it.remove(Keys.G_NOTIFIED)
        it[Keys.G_INTRODUCED] = true
    }

    suspend fun setGrowthHomeVisible(v: Boolean) = context.dataStore.edit { it[Keys.G_HOME] = v }
    suspend fun setGrowthHomeCollapsed(v: Boolean) = context.dataStore.edit { it[Keys.G_COLLAPSED] = v }
    suspend fun setGrowthAnimation(v: Boolean) = context.dataStore.edit { it[Keys.G_ANIMATION] = v }
    suspend fun setForestTimeOfDay(v: Boolean) = context.dataStore.edit { it[Keys.G_TIME] = v }
    suspend fun setForestSeason(v: Boolean) = context.dataStore.edit { it[Keys.G_SEASON] = v }

    // ---- はじめの一歩 ----

    suspend fun setGuideDismissed() = context.dataStore.edit { it[Keys.GUIDE_DISMISSED] = true }

    /** 学習の森を開いた（すでに記録済みなら書き込まない） */
    suspend fun markForestVisited() {
        if (current().guide.forestVisited) return
        context.dataStore.edit { it[Keys.GUIDE_FOREST] = true }
    }

    suspend fun clearAll() = context.dataStore.edit { it.clear() }
}
