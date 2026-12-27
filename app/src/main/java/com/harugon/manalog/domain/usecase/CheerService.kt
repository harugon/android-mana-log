package com.harugon.manalog.domain.usecase

import com.harugon.manalog.data.ai.CheerGenerator
import com.harugon.manalog.data.ai.ErrorCodes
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
import java.time.Instant

/**
 * 応援メッセージの提供。
 * 当日分をAIで作れていればそれを、なければテンプレート（CheerBank）を返す。
 */
class CheerService(
    private val store: CheerStore,
    private val generator: CheerGenerator,
) {
    constructor(settingsRepository: SettingsRepository, generator: CheerGenerator) :
        this(SettingsCheerStore(settingsRepository), generator)

    /**
     * [UNSUPPORTED] は使えないと確かめられたときだけ。[UNAVAILABLE] は AICore が「使えない」と答えたとき（準備中のこともある）、
     * [CHECK_FAILED] は状態を確かめられなかったとき。どれも保存せず、次に画面を開いたときに調べ直す。
     */
    enum class AiState { OFF, CHECKING, UNSUPPORTED, UNAVAILABLE, CHECK_FAILED, DOWNLOADING, READY, GENERATING, ACTIVE, FAILED }

    private val _aiState = MutableStateFlow(AiState.OFF)
    val aiState: StateFlow<AiState> = _aiState.asStateFlow()

    /** 直近の失敗の理由（ML Kit のエラー番号など）。設定画面に表示する。成功したら消す */
    private val _lastError = MutableStateFlow<Int?>(null)
    val lastError: StateFlow<Int?> = _lastError.asStateFlow()

    /** 使えないときの詳しい情報（端末・AICore・エラー）。設定画面に表示し、写して送れるようにする */
    private val _details = MutableStateFlow<String?>(null)
    val details: StateFlow<String?> = _details.asStateFlow()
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
     * - モデルが未取得なら AICore に取得を頼み、終わればそのまま作る。
     * - すでに別の呼び出しが動いているとき（モデルの取得待ちなど）は何もしない（待ち行列を作らない）。
     * - 失敗が続かないよう、試行は3時間に1回まで（force のときを除く）。
     */
    suspend fun refreshInForeground(settings: AppSettings, ctx: CheerContext, now: Long, force: Boolean = false) {
        if (!settings.aiCheerEnabled) {
            _aiState.value = AiState.OFF
            return
        }
        if (!mutex.tryLock()) return
        try {
            if (force) _aiState.value = AiState.CHECKING
            refreshLocked(settings, ctx, now, force)
            _details.value = if (_aiState.value in PROBLEM_STATES) {
                listOfNotNull(generator.diagnostics(), replyReport).joinToString("\n")
            } else {
                null
            }
        } finally {
            mutex.unlock()
        }
    }

    /** 使えなかった返事の様子。返事はともしびのひとことの案で、学習時間やアプリの名前は含まない */
    private var replyReport: String? = null

    private suspend fun refreshLocked(settings: AppSettings, ctx: CheerContext, now: Long, force: Boolean) {
        val hasToday = settings.cheerCache?.date == ctx.date.toString()
        replyReport = null
        val status = generator.status()
        when (status.status) {
            CheerGenerator.Status.UNSUPPORTED, CheerGenerator.Status.UNAVAILABLE, CheerGenerator.Status.CHECK_FAILED -> {
                _lastError.value = status.errorCode
                _aiState.value = when (status.status) {
                    CheerGenerator.Status.UNSUPPORTED -> AiState.UNSUPPORTED
                    CheerGenerator.Status.UNAVAILABLE -> AiState.UNAVAILABLE
                    else -> AiState.CHECK_FAILED
                }
                return
            }
            CheerGenerator.Status.DOWNLOADING -> {
                _lastError.value = null
                _aiState.value = AiState.DOWNLOADING
                return
            }
            CheerGenerator.Status.DOWNLOADABLE -> {
                _lastError.value = null
                _aiState.value = AiState.DOWNLOADING
                val d = generator.download()
                if (!d.completed) {
                    // 取得に失敗したか、まだ終わっていない。次に画面を開いたときにまた確かめる
                    val after = generator.status().status
                    if (after != CheerGenerator.Status.AVAILABLE) {
                        _lastError.value = d.errorCode
                        _aiState.value = if (d.errorCode != null) AiState.FAILED else AiState.DOWNLOADING
                        return
                    }
                }
            }
            CheerGenerator.Status.AVAILABLE -> Unit
        }
        if (hasToday && !force) {
            _lastError.value = null
            _aiState.value = AiState.ACTIVE
            return
        }
        val last = settings.cheerLastAttemptAt
        if (!force && last != null && now - last < RETRY_INTERVAL_MILLIS && now >= last) {
            _aiState.value = if (hasToday) AiState.ACTIVE else AiState.READY
            return
        }
        store.recordAttempt(now)
        _aiState.value = AiState.GENERATING
        val made = make(ctx)
        if (made.lines.size >= MIN_ACCEPTED) {
            store.saveCache(CheerCache(ctx.date.toString(), CheerPrompt.encode(made.lines), generator.modelName()))
            _lastError.value = null
            _aiState.value = AiState.ACTIVE
        } else {
            replyReport = made.report
            _lastError.value = made.errorCode ?: ErrorCodes.UNUSABLE_RESPONSE
            _aiState.value = if (hasToday) AiState.ACTIVE else AiState.FAILED
        }
    }

    private class Made(val lines: Map<CheerSituation, String>, val errorCode: Int?, val report: String?)

    /**
     * 場面を分けて頼み、使える文を集める。ひととおり頼んでも足りなければ、足りない場面をもう一度だけ頼む。
     * 途中で AI を使えなくなったら（混雑・回数の上限・画面を離れたなど）、そこまでに集めた分で終える。
     */
    private suspend fun make(ctx: CheerContext): Made {
        val lines = LinkedHashMap<CheerSituation, String>()
        val rejected = LinkedHashMap<CheerPrompt.Reject, Int>()
        val replies = mutableListOf<CheerGenerator.Result.Text>()
        var error: Int? = null

        /** 続けて頼めるなら true */
        suspend fun ask(situations: List<CheerSituation>): Boolean =
            when (val r = generator.generate(CheerPrompt.SYSTEM, CheerPrompt.build(ctx, situations))) {
                is CheerGenerator.Result.Text -> {
                    replies += r
                    val reading = CheerPrompt.read(r.text)
                    reading.lines.forEach { (k, v) -> lines.putIfAbsent(k, v) }
                    reading.rejected.forEach { (k, n) -> rejected[k] = (rejected[k] ?: 0) + n }
                    true
                }
                is CheerGenerator.Result.Failed -> {
                    error = r.errorCode ?: ErrorCodes.UNKNOWN
                    r.errorCode == ErrorCodes.EMPTY_RESPONSE
                }
            }

        val batches = CheerPrompt.batches(ctx)
        val finished = batches.all { ask(it) }
        if (finished && lines.size < MIN_ACCEPTED) {
            ask(batches.flatten().filter { it !in lines }.take(CheerPrompt.BATCH_SIZE))
        }

        val report = replies.firstOrNull()?.let { first ->
            buildString {
                appendLine("使えた文: ${lines.size}（必要 $MIN_ACCEPTED）")
                if (rejected.isNotEmpty()) appendLine("外した文: " + rejected.entries.joinToString("、") { "${it.key.label} ${it.value}" })
                appendLine("返事の長さ: " + replies.joinToString("、") { "${it.text.length}文字" + if (it.truncated) "（途中で終了）" else "" })
                append("返事の先頭: ${first.text.trim().take(REPLY_EXCERPT).replace("\n", " / ")}")
            }
        }
        return Made(lines, error, report)
    }

    suspend fun disable() {
        store.setEnabled(false)
        _lastError.value = null
        _details.value = null
        _aiState.value = AiState.OFF
    }

    companion object {
        const val RETRY_INTERVAL_MILLIS = 3 * 60 * 60_000L
        /** 採用するために必要な、条件を満たした文の数 */
        const val MIN_ACCEPTED = 4
        /** 詳しい情報に載せる、返事の先頭の文字数 */
        const val REPLY_EXCERPT = 200
        /** 理由と「もう一度調べる」を出す状態 */
        val PROBLEM_STATES = setOf(AiState.UNSUPPORTED, AiState.UNAVAILABLE, AiState.CHECK_FAILED, AiState.FAILED)
    }
}

/** 応援文の保存先（テストでは偽物に差し替える） */
interface CheerStore {
    suspend fun recordAttempt(at: Long)
    suspend fun saveCache(cache: CheerCache)
    suspend fun setEnabled(enabled: Boolean)
}

/** アプリの設定（DataStore）に保存する */
class SettingsCheerStore(private val repo: SettingsRepository) : CheerStore {
    override suspend fun recordAttempt(at: Long) {
        repo.setCheerAttempt(at)
    }

    override suspend fun saveCache(cache: CheerCache) {
        repo.saveCheerCache(cache)
    }

    override suspend fun setEnabled(enabled: Boolean) {
        repo.setAiCheerEnabled(enabled)
    }
}
