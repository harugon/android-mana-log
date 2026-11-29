package com.harugon.manalog.domain.usecase

import com.harugon.manalog.data.ai.NanoCheerGenerator
import com.harugon.manalog.data.prefs.AppSettings
import com.harugon.manalog.data.prefs.CheerCache
import com.harugon.manalog.data.prefs.SettingsRepository
import com.harugon.manalog.domain.logic.CheerBank
import com.harugon.manalog.domain.logic.CheerContext
import com.harugon.manalog.domain.logic.CheerPrompt
import com.harugon.manalog.domain.logic.CheerSituation
import com.harugon.manalog.domain.logic.StatsCalculator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

/**
 * 応援メッセージの提供。
 * 当日分をAIで作れていればそれを、なければテンプレート（CheerBank）を返す。
 */
class CheerService(
    private val settingsRepository: SettingsRepository,
    private val generator: NanoCheerGenerator,
) {
    enum class AiState { OFF, UNAVAILABLE, DOWNLOADING, READY, GENERATING, ACTIVE, FAILED }

    private val _aiState = MutableStateFlow(AiState.OFF)
    val aiState: StateFlow<AiState> = _aiState.asStateFlow()
    private val mutex = Mutex()

    fun context(
        settings: AppSettings,
        calc: StatsCalculator,
        now: Long,
        growth: com.harugon.manalog.domain.model.GrowthState? = null,
    ): CheerContext {
        val z = Instant.ofEpochMilli(now).atZone(settings.zone)
        val today = calc.day(calc.today)
        val streak = calc.streak()
        return CheerContext(
            date = calc.today,
            minuteOfDay = z.hour * 60 + z.minute,
            streakBeforeToday = streak.currentBeforeToday,
            goalMinutes = today.goalSeconds / 60,
            todaySeconds = today.totalSeconds,
            achieved = today.achieved,
            consecutiveMissedDays = streak.consecutiveMissedDays,
            yesterdayAchieved = calc.day(calc.today.minusDays(1)).achieved,
            isRestDay = today.isRestDay,
            nearLevelUp = growth != null && com.harugon.manalog.domain.logic.GrowthCalculator.isNearLevelUp(growth),
        )
    }

    /** その場面のひとこと。AIの当日分があれば優先する */
    fun line(settings: AppSettings, ctx: CheerContext, situation: CheerSituation, seed: Int = 0): String {
        val cache = settings.cheerCache
        if (settings.aiCheerEnabled && cache != null && cache.date == ctx.date.toString() && seed == 0) {
            CheerPrompt.decode(cache.payload)[situation]?.let { return it }
        }
        return CheerBank.pick(situation, ctx.date, seed)
    }

    fun isAiLine(settings: AppSettings, ctx: CheerContext, situation: CheerSituation): Boolean {
        val cache = settings.cheerCache ?: return false
        return settings.aiCheerEnabled && cache.date == ctx.date.toString() && CheerPrompt.decode(cache.payload).containsKey(situation)
    }

    /**
     * 画面表示中（アプリが前面）に呼ぶ。当日分がなければ Gemini Nano で作って保存する。
     * 失敗が続かないよう、試行は3時間に1回まで。
     */
    suspend fun refreshInForeground(settings: AppSettings, ctx: CheerContext, now: Long, force: Boolean = false) = mutex.withLock {
        if (!settings.aiCheerEnabled) {
            _aiState.value = AiState.OFF
            return@withLock
        }
        val hasToday = settings.cheerCache?.date == ctx.date.toString()
        when (generator.status()) {
            NanoCheerGenerator.Status.UNAVAILABLE -> {
                _aiState.value = AiState.UNAVAILABLE
                return@withLock
            }
            NanoCheerGenerator.Status.DOWNLOADING -> {
                _aiState.value = AiState.DOWNLOADING
                return@withLock
            }
            NanoCheerGenerator.Status.DOWNLOADABLE -> {
                _aiState.value = AiState.DOWNLOADING
                if (!generator.download()) {
                    _aiState.value = AiState.DOWNLOADING
                    return@withLock
                }
            }
            NanoCheerGenerator.Status.AVAILABLE -> Unit
        }
        if (hasToday && !force) {
            _aiState.value = AiState.ACTIVE
            return@withLock
        }
        val last = settings.cheerLastAttemptAt
        if (!force && last != null && now - last < RETRY_INTERVAL_MILLIS && now >= last) {
            _aiState.value = if (hasToday) AiState.ACTIVE else AiState.READY
            return@withLock
        }
        settingsRepository.setCheerAttempt(now)
        _aiState.value = AiState.GENERATING
        when (val r = generator.generate(CheerPrompt.SYSTEM, CheerPrompt.build(ctx))) {
            is NanoCheerGenerator.Result.Text -> {
                val parsed = CheerPrompt.parse(r.text)
                if (parsed.size >= MIN_ACCEPTED) {
                    settingsRepository.saveCheerCache(CheerCache(ctx.date.toString(), CheerPrompt.encode(parsed), generator.modelName()))
                    _aiState.value = AiState.ACTIVE
                } else {
                    _aiState.value = if (hasToday) AiState.ACTIVE else AiState.FAILED
                }
            }
            is NanoCheerGenerator.Result.Failed -> _aiState.value = if (hasToday) AiState.ACTIVE else AiState.FAILED
        }
    }

    suspend fun disable() {
        settingsRepository.setAiCheerEnabled(false)
        _aiState.value = AiState.OFF
    }

    companion object {
        const val RETRY_INTERVAL_MILLIS = 3 * 60 * 60_000L
        /** 採用するために必要な、条件を満たした文の数 */
        const val MIN_ACCEPTED = 4
    }
}
