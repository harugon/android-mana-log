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

    /** 学習アプリを開いてすぐは、まだ利用時間に表れないことがある */
    const val WARM_UP_MILLIS = 3 * 60_000L

    /** しばらく学習時間が増えていないときの再判定の間隔 */
    const val UNSURE_INTERVAL_MILLIS = 5 * 60_000L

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
        // 学習が進んでいるあいだは「あと○分」が変わるたびに、ともしびを進める。進んでいるか分からないとき・止まっているときは、間をあける
        val step = LiveRoad.nextStepMillis(remaining)
        val delay = when {
            !running -> MAX_CHECK_INTERVAL_MILLIS
            progressed || now - state.startedAt < WARM_UP_MILLIS -> step
            else -> maxOf(step, UNSURE_INTERVAL_MILLIS)
        }
        return Plan(null, running, remaining, next, delay)
    }
}
