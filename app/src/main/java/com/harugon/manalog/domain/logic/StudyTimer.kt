package com.harugon.manalog.domain.logic

/** 勉強タイマーの種類 */
enum class TimerMode {
    /** ストップウォッチ（経過時間を記録） */
    STOPWATCH,
    /** ポモドーロ（集中と休憩をくり返す。集中した時間だけを記録） */
    POMODORO,
    /** カウントダウン（決めた時間で終了） */
    COUNTDOWN,
}

enum class TimerPhase { FOCUS, BREAK }

/** タイマーの設定（分） */
data class TimerConfig(
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    /** この回数の集中ごとに長い休憩 */
    val longBreakEvery: Int = 4,
    val countdownMinutes: Int = 30,
) {
    fun normalized() = TimerConfig(
        focusMinutes = focusMinutes.coerceIn(1, 120),
        shortBreakMinutes = shortBreakMinutes.coerceIn(1, 60),
        longBreakMinutes = longBreakMinutes.coerceIn(1, 60),
        longBreakEvery = longBreakEvery.coerceIn(2, 8),
        countdownMinutes = countdownMinutes.coerceIn(1, 180),
    )

    fun breakMillisAfter(round: Int): Long =
        (if (round > 0 && round % longBreakEvery == 0) longBreakMinutes else shortBreakMinutes) * 60_000L
}

/**
 * 勉強タイマーの状態。時刻だけで表せるようにしているため、アプリが終了していても再計算できる
 * （常駐サービスを使わない方針、仕様 7.4）。
 *
 * @property runningSince 現在のフェーズを動かし始めた時刻。null は一時停止中（または開始待ち・終了）
 * @property phaseElapsedMs runningSince より前に、現在のフェーズで経過した時間
 * @property phaseTargetMs 現在のフェーズの長さ。null はストップウォッチ
 * @property segments 集中した区間（記録の対象）。進行中の区間は含まない
 * @property completed カウントダウンの終了、または上限到達。再開できない
 */
data class StudyTimerState(
    val mode: TimerMode,
    val groupId: Long?,
    val startedAt: Long,
    val config: TimerConfig,
    val phase: TimerPhase = TimerPhase.FOCUS,
    /** 終えた集中の回数（ポモドーロ） */
    val round: Int = 0,
    val runningSince: Long? = null,
    val phaseElapsedMs: Long = 0,
    val phaseTargetMs: Long? = null,
    val segments: List<TimeInterval> = emptyList(),
    val completed: Boolean = false,
) {
    val isRunning: Boolean get() = runningSince != null
    val isBreak: Boolean get() = phase == TimerPhase.BREAK

    /** 現在のフェーズの経過時間 */
    fun phaseElapsed(now: Long): Long = phaseElapsedMs + (runningSince?.let { (now - it).coerceAtLeast(0) } ?: 0)

    /** 現在のフェーズの残り時間（ストップウォッチは null） */
    fun remaining(now: Long): Long? = phaseTargetMs?.let { (it - phaseElapsed(now)).coerceAtLeast(0) }

    /** これまでに集中した時間（進行中の区間を含む） */
    fun focusMillis(now: Long): Long = segments.sumOf { it.durationMillis } +
        if (phase == TimerPhase.FOCUS) runningSince?.let { (now - it).coerceAtLeast(0) } ?: 0 else 0

    /** 開始待ち（ポモドーロの休憩後など、まだ何も動いていない集中フェーズ） */
    val isWaitingFocus: Boolean get() = !completed && runningSince == null && phase == TimerPhase.FOCUS && phaseElapsedMs == 0L
}

/** フェーズの切り替わり（お知らせの種類） */
sealed interface TimerEvent {
    /** ポモドーロの集中が終わり、休憩に入った */
    data class FocusDone(val round: Int, val breakMillis: Long) : TimerEvent
    /** 休憩が終わった（次の集中は手動で開始） */
    data object BreakDone : TimerEvent
    /** カウントダウンが終わった */
    data object CountdownDone : TimerEvent
    /** 連続で計れる上限に達して止めた */
    data object LimitReached : TimerEvent
}

/**
 * 勉強タイマーの状態遷移（Android 非依存）。すべての操作は「その時刻」を受け取り、
 * まず [normalize] で経過したフェーズの切り替わりを反映してから行う。
 */
object StudyTimer {
    /** 1回のタイマーで記録できる上限（つけっぱなし対策） */
    const val MAX_FOCUS_MILLIS = 12 * 60 * 60_000L

    /** これより短い記録は保存しない */
    const val MIN_RECORD_MILLIS = 60_000L

    fun start(mode: TimerMode, groupId: Long?, config: TimerConfig, now: Long): StudyTimerState {
        val c = config.normalized()
        val target = when (mode) {
            TimerMode.STOPWATCH -> null
            TimerMode.POMODORO -> c.focusMinutes * 60_000L
            TimerMode.COUNTDOWN -> c.countdownMinutes * 60_000L
        }
        return StudyTimerState(mode = mode, groupId = groupId, startedAt = now, config = c, runningSince = now, phaseTargetMs = target)
    }

    /**
     * now までに起きたフェーズの切り替わりを反映する。
     * 区間の終わりは「切り替わるはずだった時刻」にそろえるため、反映が遅れても記録時間は正確になる。
     */
    fun normalize(state: StudyTimerState, now: Long): Pair<StudyTimerState, List<TimerEvent>> {
        var s = state
        val events = ArrayList<TimerEvent>()
        var guard = 0
        while (guard++ < 1000) {
            val since = s.runningSince ?: break
            if (s.phase == TimerPhase.FOCUS) {
                val target = s.phaseTargetMs
                val targetEnd = target?.let { since + (it - s.phaseElapsedMs).coerceAtLeast(0) }
                val limitEnd = since + (MAX_FOCUS_MILLIS - s.segments.sumOf { it.durationMillis }).coerceAtLeast(0)
                val end = minOf(targetEnd ?: Long.MAX_VALUE, limitEnd)
                if (now < end) break
                val segments = s.segments.plusSegment(since, end)
                if (targetEnd != null && targetEnd <= limitEnd) {
                    val round = s.round + 1
                    if (s.mode == TimerMode.POMODORO) {
                        val breakMs = s.config.breakMillisAfter(round)
                        s = s.copy(phase = TimerPhase.BREAK, round = round, runningSince = end, phaseElapsedMs = 0, phaseTargetMs = breakMs, segments = segments)
                        events += TimerEvent.FocusDone(round, breakMs)
                        continue
                    }
                    s = s.copy(round = round, runningSince = null, phaseElapsedMs = target, segments = segments, completed = true)
                    events += TimerEvent.CountdownDone
                } else {
                    s = s.copy(runningSince = null, phaseElapsedMs = s.phaseElapsedMs + (end - since), segments = segments, completed = true)
                    events += TimerEvent.LimitReached
                }
                break
            } else {
                val target = s.phaseTargetMs ?: 0L
                val end = since + (target - s.phaseElapsedMs).coerceAtLeast(0)
                if (now < end) break
                s = s.copy(phase = TimerPhase.FOCUS, runningSince = null, phaseElapsedMs = 0, phaseTargetMs = s.config.focusMinutes * 60_000L)
                events += TimerEvent.BreakDone
                break
            }
        }
        return s to events
    }

    fun pause(state: StudyTimerState, now: Long): StudyTimerState {
        val s = normalize(state, now).first
        val since = s.runningSince ?: return s
        val end = maxOf(now, since)
        return s.copy(
            runningSince = null,
            phaseElapsedMs = s.phaseElapsedMs + (end - since),
            segments = if (s.phase == TimerPhase.FOCUS) s.segments.plusSegment(since, end) else s.segments,
        )
    }

    fun resume(state: StudyTimerState, now: Long): StudyTimerState {
        val s = normalize(state, now).first
        if (s.completed || s.isRunning) return s
        return s.copy(runningSince = now)
    }

    /** 休憩を切り上げて、すぐ次の集中を始める */
    fun skipBreak(state: StudyTimerState, now: Long): StudyTimerState {
        val s = normalize(state, now).first
        if (s.phase != TimerPhase.BREAK) return s
        return s.copy(phase = TimerPhase.FOCUS, runningSince = now, phaseElapsedMs = 0, phaseTargetMs = s.config.focusMinutes * 60_000L)
    }

    /** 終了：止めた状態と、記録する集中区間を返す */
    fun finish(state: StudyTimerState, now: Long): StudyTimerState = pause(state, now)

    /** 次にフェーズが切り替わる時刻（お知らせのアラーム用）。止まっていれば null */
    fun nextDeadline(state: StudyTimerState): Long? {
        val since = state.runningSince ?: return null
        return when (state.phase) {
            TimerPhase.FOCUS -> {
                val targetEnd = state.phaseTargetMs?.let { since + (it - state.phaseElapsedMs).coerceAtLeast(0) }
                val limitEnd = since + (MAX_FOCUS_MILLIS - state.segments.sumOf { it.durationMillis }).coerceAtLeast(0)
                minOf(targetEnd ?: Long.MAX_VALUE, limitEnd)
            }
            TimerPhase.BREAK -> since + ((state.phaseTargetMs ?: 0L) - state.phaseElapsedMs).coerceAtLeast(0)
        }
    }

    /** 記録する区間（1秒未満の区間は除く）。合計が [MIN_RECORD_MILLIS] 未満なら空 */
    fun recordable(segments: List<TimeInterval>): List<TimeInterval> {
        val list = segments.filter { it.durationMillis >= 1_000 }.sortedBy { it.start }
        return if (list.sumOf { it.durationMillis } < MIN_RECORD_MILLIS) emptyList() else list
    }

    private fun List<TimeInterval>.plusSegment(start: Long, end: Long): List<TimeInterval> {
        if (end <= start) return this
        val last = lastOrNull()
        // 一時停止せずに続いた区間（ポモドーロの区切りを除く）はつなげる
        return if (last != null && last.end == start) dropLast(1) + TimeInterval(last.start, end) else this + TimeInterval(start, end)
    }

    // ---- 保存用の文字列表現（DataStore） ----

    private const val VERSION = "1"

    fun encode(s: StudyTimerState): String = listOf(
        VERSION,
        s.mode.name,
        s.groupId?.toString() ?: "-",
        s.startedAt.toString(),
        s.phase.name,
        s.round.toString(),
        s.runningSince?.toString() ?: "-",
        s.phaseElapsedMs.toString(),
        s.phaseTargetMs?.toString() ?: "-",
        with(s.config) { "$focusMinutes,$shortBreakMinutes,$longBreakMinutes,$longBreakEvery,$countdownMinutes" },
        if (s.completed) "1" else "0",
        s.segments.joinToString(";") { "${it.start}-${it.end}" },
    ).joinToString("|")

    fun decode(text: String?): StudyTimerState? = runCatching {
        val p = text?.split("|") ?: return null
        if (p.size != 12 || p[0] != VERSION) return null
        val c = p[9].split(",").map { it.toInt() }
        StudyTimerState(
            mode = TimerMode.valueOf(p[1]),
            groupId = p[2].takeIf { it != "-" }?.toLong(),
            startedAt = p[3].toLong(),
            phase = TimerPhase.valueOf(p[4]),
            round = p[5].toInt(),
            runningSince = p[6].takeIf { it != "-" }?.toLong(),
            phaseElapsedMs = p[7].toLong(),
            phaseTargetMs = p[8].takeIf { it != "-" }?.toLong(),
            config = TimerConfig(c[0], c[1], c[2], c[3], c[4]),
            completed = p[10] == "1",
            segments = if (p[11].isEmpty()) emptyList() else p[11].split(";").map { seg ->
                val (a, b) = seg.split("-").map { it.toLong() }
                TimeInterval(a, b)
            },
        )
    }.getOrNull()
}
