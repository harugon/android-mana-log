package com.harugon.manalog.domain.logic

/**
 * UsageStatsManager のイベントを抽象化したもの（Android非依存で単体テスト可能にするため）。
 */
data class RawUsageEvent(
    val timestamp: Long,
    val packageName: String,
    val className: String?,
    val type: Type,
) {
    enum class Type {
        ACTIVITY_RESUMED,
        ACTIVITY_PAUSED,
        ACTIVITY_STOPPED,
        /** 画面消灯 */
        SCREEN_NON_INTERACTIVE,
        /** ロック画面表示 */
        KEYGUARD_SHOWN,
        DEVICE_SHUTDOWN,
        DEVICE_STARTUP,
    }
}

/** 計測対象アプリと、計測を有効とする期間 [from, until)。 */
data class TrackingWindow(val packageName: String, val from: Long, val until: Long? = null) {
    fun contains(t: Long): Boolean = t >= from && (until == null || t < until)
}

/** チェックポイント時点で前面にあったアプリの状態。 */
data class OpenAppState(val openSince: Long, val resumedClasses: Set<String>)

/** チェックポイント（ある時刻におけるアプリ状態の集合）。 */
data class ProcessorState(val apps: Map<String, OpenAppState> = emptyMap()) {

    fun encode(): String = apps.entries.sortedBy { it.key }.joinToString("\n") { (pkg, st) ->
        pkg + "\t" + st.openSince + "\t" + st.resumedClasses.sorted().joinToString(",")
    }

    companion object {
        fun decode(payload: String?): ProcessorState {
            if (payload.isNullOrBlank()) return ProcessorState()
            val map = LinkedHashMap<String, OpenAppState>()
            payload.lineSequence().forEach { line ->
                val parts = line.split('\t')
                if (parts.size >= 2) {
                    val since = parts[1].toLongOrNull() ?: return@forEach
                    val classes = parts.getOrNull(2).orEmpty().split(',').filter { it.isNotEmpty() }.toSet()
                    map[parts[0]] = OpenAppState(since, classes)
                }
            }
            return ProcessorState(map)
        }
    }
}

enum class SessionQuality {
    /** 終了イベントで閉じた確定区間 */
    CLOSED,
    /** 集計時点でまだ前面にある進行中区間（暫定値） */
    OPEN,
    /** 終了イベントの欠損などにより、最後に確認できた時刻で打ち切った区間 */
    CUT,
}

data class DetectedSession(
    val packageName: String,
    val start: Long,
    val end: Long,
    val quality: SessionQuality,
) {
    /** 再取得時に同じ区間を同一行として更新するためのキー（アプリ＋開始時刻）。 */
    val sourceKey: String get() = "$packageName@$start"
}

data class ProcessResult(
    val sessions: List<DetectedSession>,
    /** settleAt 時点の状態（次回のチェックポイント） */
    val settledState: ProcessorState,
)

/**
 * イベント列から前面利用区間を推定する（仕様 5.1）。
 *
 * - アプリ単位で「RESUMED中のActivity集合」を管理し、同一アプリ内のActivity遷移は1区間にまとめる。
 * - 画面消灯・ロック・シャットダウンで全区間を終了する。
 * - シャットダウンイベントが欠損したまま起動イベントを受けた場合は、直前に確認できたイベント時刻で打ち切る
 *   （長時間を推測加算しない）。
 * - 同一アプリで [mergeGapMillis] 以内に再開した区間は結合する。
 */
class UsageEventProcessor(
    private val mergeGapMillis: Long = DEFAULT_MERGE_GAP_MILLIS,
) {

    /**
     * @param initial  queryStart 時点の状態（前回チェックポイント）
     * @param events   [queryStart, queryEnd) のイベント
     * @param windows  計測対象アプリと有効期間
     * @param queryEnd 今回の取得終了時刻（通常は現在時刻）
     * @param settleAt 次回チェックポイントとする時刻（queryEnd - 再取得幅）
     */
    fun process(
        initial: ProcessorState,
        events: List<RawUsageEvent>,
        windows: List<TrackingWindow>,
        queryEnd: Long,
        settleAt: Long,
    ): ProcessResult {
        val windowByPkg = windows.associateBy { it.packageName }
        // 対象外になったアプリの状態は引き継がない
        val open = HashMap<String, MutableOpen>()
        initial.apps.forEach { (pkg, st) ->
            if (windowByPkg.containsKey(pkg) && st.resumedClasses.isNotEmpty()) {
                open[pkg] = MutableOpen(st.openSince, st.resumedClasses.toMutableSet())
            }
        }
        val closed = ArrayList<DetectedSession>()
        var lastEventTs: Long? = null
        var settled: ProcessorState? = null

        fun closeAll(at: Long, quality: SessionQuality) {
            open.forEach { (pkg, o) -> closed += DetectedSession(pkg, o.since, maxOf(at, o.since), quality) }
            open.clear()
        }

        fun snapshot(): ProcessorState = ProcessorState(
            open.mapValues { (_, o) -> OpenAppState(o.since, o.classes.toSet()) }
        )

        for (ev in events.sortedBy { it.timestamp }) {
            if (settled == null && ev.timestamp >= settleAt) settled = snapshot()
            when (ev.type) {
                RawUsageEvent.Type.SCREEN_NON_INTERACTIVE,
                RawUsageEvent.Type.KEYGUARD_SHOWN,
                RawUsageEvent.Type.DEVICE_SHUTDOWN -> closeAll(ev.timestamp, SessionQuality.CLOSED)

                RawUsageEvent.Type.DEVICE_STARTUP -> {
                    // シャットダウンを観測できていない区間は、最後に確認できた時刻で打ち切る
                    val cutAt = lastEventTs ?: ev.timestamp
                    open.forEach { (pkg, o) ->
                        closed += DetectedSession(pkg, o.since, maxOf(o.since, minOf(cutAt, ev.timestamp)), SessionQuality.CUT)
                    }
                    open.clear()
                }

                RawUsageEvent.Type.ACTIVITY_RESUMED -> {
                    val w = windowByPkg[ev.packageName]
                    if (w != null && w.contains(ev.timestamp)) {
                        val o = open.getOrPut(ev.packageName) { MutableOpen(ev.timestamp, mutableSetOf()) }
                        o.classes += ev.className.orEmpty()
                    }
                }

                RawUsageEvent.Type.ACTIVITY_PAUSED,
                RawUsageEvent.Type.ACTIVITY_STOPPED -> {
                    val o = open[ev.packageName]
                    if (o != null) {
                        o.classes -= ev.className.orEmpty()
                        if (o.classes.isEmpty()) {
                            closed += DetectedSession(ev.packageName, o.since, ev.timestamp, SessionQuality.CLOSED)
                            open.remove(ev.packageName)
                        }
                    }
                }
            }
            lastEventTs = ev.timestamp
        }
        if (settled == null) settled = snapshot()

        // 未終了の区間は進行中（暫定）として queryEnd まで
        val openSessions = open.map { (pkg, o) ->
            DetectedSession(pkg, o.since, maxOf(o.since, queryEnd), SessionQuality.OPEN)
        }

        // 計測期間の終了（登録解除）で切り詰め
        val clipped = (closed + openSessions).mapNotNull { s ->
            val w = windowByPkg[s.packageName] ?: return@mapNotNull null
            val start = maxOf(s.start, w.from)
            var end = s.end
            var quality = s.quality
            if (w.until != null && end > w.until) {
                end = w.until
                quality = SessionQuality.CLOSED
            }
            if (end > start) s.copy(start = start, end = end, quality = quality) else null
        }

        // 解除済みアプリの状態は次回へ持ち越さない
        val settledFiltered = ProcessorState(
            settled!!.apps.filterKeys { pkg -> windowByPkg[pkg]?.let { it.until == null || it.until > settleAt } == true }
        )
        return ProcessResult(mergeSameApp(clipped), settledFiltered)
    }

    /** 同一アプリで短い隙間しかない区間を結合（Activity遷移の瞬間的な隙間を吸収）。開始時刻＝キーは先頭区間のものを使う。 */
    private fun mergeSameApp(sessions: List<DetectedSession>): List<DetectedSession> =
        sessions.groupBy { it.packageName }.flatMap { (_, list) ->
            val sorted = list.sortedBy { it.start }
            val out = ArrayList<DetectedSession>()
            for (s in sorted) {
                val last = out.lastOrNull()
                if (last != null && s.start <= last.end + mergeGapMillis) {
                    val end = maxOf(last.end, s.end)
                    val quality = if (s.end >= last.end) s.quality else last.quality
                    out[out.lastIndex] = last.copy(end = end, quality = quality)
                } else {
                    out += s
                }
            }
            out
        }.sortedBy { it.start }

    private class MutableOpen(val since: Long, val classes: MutableSet<String>)

    companion object {
        const val DEFAULT_MERGE_GAP_MILLIS = 5_000L
    }
}
