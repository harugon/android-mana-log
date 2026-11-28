package com.harugon.manalog.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.harugon.manalog.domain.logic.MinuteWindow
import com.harugon.manalog.domain.logic.NotificationConfig
import com.harugon.manalog.domain.logic.ReminderRule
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
) {
    val zone: ZoneId get() = runCatching { ZoneId.of(zoneId) }.getOrDefault(ZoneId.systemDefault())
}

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

        val N_ENABLED = booleanPreferencesKey("notif_enabled")
        val N_ACHIEVEMENT = booleanPreferencesKey("notif_achievement")
        val N_QUIET_START = intPreferencesKey("notif_quiet_start")
        val N_QUIET_END = intPreferencesKey("notif_quiet_end")
        val N_MAX = intPreferencesKey("notif_max_per_day")
        val N_INTERVAL = intPreferencesKey("notif_interval_min")
        val N_SKIP_MORNING = booleanPreferencesKey("notif_skip_morning_streak")

        fun ruleEnabled(name: String) = booleanPreferencesKey("notif_${name}_enabled")
        fun ruleStart(name: String) = intPreferencesKey("notif_${name}_start")
        fun ruleEnd(name: String) = intPreferencesKey("notif_${name}_end")
    }

    enum class Rule(val key: String) { MORNING("morning"), NOT_STARTED("not_started"), GOAL_REMAINING("goal_remaining"), STREAK_KEEP("streak_keep"), RESUME("resume") }

    val settings: Flow<AppSettings> = context.dataStore.data.map { it.toSettings() }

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
            ),
            liveUpdateEnabled = this[Keys.LIVE_ENABLED] ?: true,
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

    suspend fun clearAll() = context.dataStore.edit { it.clear() }
}
