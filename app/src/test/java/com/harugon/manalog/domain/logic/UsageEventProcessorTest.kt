package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.logic.RawUsageEvent.Type
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageEventProcessorTest {

    private val processor = UsageEventProcessor()
    private val anki = "com.ichi2.anki"
    private val duo = "com.duolingo"
    private val windows = listOf(TrackingWindow(anki, 0), TrackingWindow(duo, 0))
    private val min = 60_000L

    private fun ev(t: Long, pkg: String, cls: String?, type: Type) = RawUsageEvent(t, pkg, cls, type)
    private fun resumed(t: Long, pkg: String, cls: String = "Main") = ev(t, pkg, cls, Type.ACTIVITY_RESUMED)
    private fun paused(t: Long, pkg: String, cls: String = "Main") = ev(t, pkg, cls, Type.ACTIVITY_PAUSED)
    private fun global(t: Long, type: Type) = ev(t, "", null, type)

    @Test
    fun activityTransitionsInsideAppAreOneSession() {
        // T04: Activity遷移を1区間にまとめる（Bの開始がAの停止より先・後の両パターン）
        val events = listOf(
            resumed(0, anki, "A"),
            resumed(5 * min, anki, "B"),
            paused(5 * min + 10, anki, "A"),
            paused(8 * min, anki, "B"),
            resumed(8 * min + 500, anki, "C"),
            paused(10 * min, anki, "C"),
        )
        val r = processor.process(ProcessorState(), events, windows, queryEnd = 20 * min, settleAt = 15 * min)
        assertEquals(1, r.sessions.size)
        assertEquals(0L, r.sessions[0].start)
        assertEquals(10 * min, r.sessions[0].end)
        assertEquals(SessionQuality.CLOSED, r.sessions[0].quality)
    }

    @Test
    fun untrackedAppsAreIgnored() {
        // T02: 未登録アプリは加算しない
        val events = listOf(resumed(0, "com.example.game"), paused(10 * min, "com.example.game"))
        val r = processor.process(ProcessorState(), events, windows, queryEnd = 20 * min, settleAt = 15 * min)
        assertTrue(r.sessions.isEmpty())
    }

    @Test
    fun screenOffAndLockCloseSessions() {
        val events = listOf(
            resumed(0, anki),
            global(3 * min, Type.KEYGUARD_SHOWN),
            resumed(4 * min, duo),
            global(6 * min, Type.SCREEN_NON_INTERACTIVE),
        )
        val r = processor.process(ProcessorState(), events, windows, queryEnd = 20 * min, settleAt = 15 * min)
        assertEquals(listOf(0L to 3 * min, 4 * min to 6 * min), r.sessions.map { it.start to it.end })
    }

    @Test
    fun startupWithoutShutdownDoesNotGuessLongTime() {
        // T06: 終了イベント欠損時は最後に確認できた時刻で打ち切り、長時間を推測加算しない
        val events = listOf(
            resumed(0, anki),
            resumed(2 * min, duo),
            paused(3 * min, duo),
            global(5 * 60 * min, Type.DEVICE_STARTUP),
        )
        val r = processor.process(ProcessorState(), events, windows, queryEnd = 6 * 60 * min, settleAt = 6 * 60 * min - 5 * min)
        val ankiSession = r.sessions.single { it.packageName == anki }
        assertEquals(3 * min, ankiSession.end)
        assertEquals(SessionQuality.CUT, ankiSession.quality)
    }

    @Test
    fun openSessionIsProvisionalUntilQueryEnd() {
        val r = processor.process(ProcessorState(), listOf(resumed(min, anki)), windows, queryEnd = 10 * min, settleAt = 5 * min)
        val s = r.sessions.single()
        assertEquals(SessionQuality.OPEN, s.quality)
        assertEquals(10 * min, s.end)
        assertEquals(min, r.settledState.apps.getValue(anki).openSince)
    }

    @Test
    fun refetchWithCheckpointProducesSameKeys() {
        // T04: 5分前から再取得しても同じキー＝二重計上しない
        val all = listOf(resumed(min, anki), paused(12 * min, anki), resumed(14 * min, duo), paused(16 * min, duo))
        val first = processor.process(
            ProcessorState(), all.filter { it.timestamp < 10 * min }, windows, queryEnd = 10 * min, settleAt = 5 * min,
        )
        val second = processor.process(
            first.settledState, all.filter { it.timestamp >= 5 * min }, windows, queryEnd = 20 * min, settleAt = 15 * min,
        )
        val firstAnki = first.sessions.single { it.packageName == anki }
        val secondAnki = second.sessions.single { it.packageName == anki }
        assertEquals(firstAnki.sourceKey, secondAnki.sourceKey)
        assertEquals(12 * min, secondAnki.end)
        assertEquals(SessionQuality.CLOSED, secondAnki.quality)
    }

    @Test
    fun splitScreenKeepsBothApps() {
        // T05: 画面分割で2アプリが同時に前面
        val events = listOf(resumed(0, anki), resumed(min, duo), paused(5 * min, anki), paused(6 * min, duo))
        val r = processor.process(ProcessorState(), events, windows, queryEnd = 10 * min, settleAt = 5 * min)
        assertEquals(2, r.sessions.size)
    }

    @Test
    fun registrationWindowIsRespected() {
        // 登録時刻以降のみ計測、解除時刻で打ち切る（T13）
        val w = listOf(TrackingWindow(anki, from = 10 * min, until = 30 * min))
        val events = listOf(resumed(0, anki), paused(5 * min, anki), resumed(20 * min, anki), paused(40 * min, anki))
        val r = processor.process(ProcessorState(), events, w, queryEnd = 50 * min, settleAt = 45 * min)
        assertEquals(listOf(20 * min to 30 * min), r.sessions.map { it.start to it.end })
    }

    @Test
    fun stateRoundTrip() {
        val st = ProcessorState(mapOf(anki to OpenAppState(123L, setOf("A", "B")), duo to OpenAppState(5L, setOf("Main"))))
        assertEquals(st, ProcessorState.decode(st.encode()))
        assertEquals(ProcessorState(), ProcessorState.decode(null))
    }
}
