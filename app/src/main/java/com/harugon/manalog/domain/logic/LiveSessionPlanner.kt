package com.harugon.manalog.domain.logic

import com.harugon.manalog.data.prefs.LiveSessionState

/**
 * 学習セッション（Live Update）の状態判定。
 *
 * ユーザーがホームなどから学習アプリを開いたときだけ開始し（Live Update はユーザー起点の活動に限る）、
 * 目標達成・終了操作・長時間の停止で終了する。
 */
object LiveSessionPlanner {
    /** 開始直後や最後の進捗から、学習中とみなす猶予 */
    const val RUNNING_GRACE_MILLIS = 20 * 60_000L
    /** 進捗がないまま、この時間が過ぎたら自動で終了 */
    const val IDLE_END_MILLIS = 60 * 60_000L
    /** セッションの最大継続時間 */
    const val MAX_SESSION_MILLIS = 4 * 60 * 60_000L
    /** 次回の再判定の上限 */
    const val MAX_CHECK_INTERVAL_MILLIS = 15 * 60_000L

    enum class End { ACHIEVED, IDLE, EXPIRED }

    data class Plan(
        val end: End?,
        /** 学習が進んでいる（タイマーを動かす）か、一時停止表示か */
        val running: Boolean,
        val remainingSeconds: Long,
        val nextState: LiveSessionState?,
        /** 次に再判定する時間（ミリ秒後）。終了時は null */
        val nextCheckDelayMillis: Long?,
    )

    fun plan(
        state: LiveSessionState,
        now: Long,
        todaySeconds: Long,
        goalSeconds: Int,
        hasOpenSession: Boolean,
    ): Plan {
        val remaining = (goalSeconds - todaySeconds).coerceAtLeast(0)
        if (todaySeconds >= goalSeconds) return Plan(End.ACHIEVED, false, 0, null, null)
        if (now - state.startedAt > MAX_SESSION_MILLIS) return Plan(End.EXPIRED, false, remaining, null, null)

        val progressed = todaySeconds > state.lastTotalSeconds || hasOpenSession
        val lastProgressAt = if (progressed) now else state.lastProgressAt
        if (now - lastProgressAt > IDLE_END_MILLIS) return Plan(End.IDLE, false, remaining, null, null)

        val running = progressed || now - lastProgressAt < RUNNING_GRACE_MILLIS
        val next = state.copy(lastTotalSeconds = maxOf(todaySeconds, state.lastTotalSeconds), lastProgressAt = lastProgressAt)
        // 学習中なら目標到達の見込み時刻の少し後に、止まっていれば定期的に再判定する
        val delay = if (running) minOf(remaining * 1000 + 60_000L, MAX_CHECK_INTERVAL_MILLIS) else MAX_CHECK_INTERVAL_MILLIS
        return Plan(null, running, remaining, next, delay)
    }
}
