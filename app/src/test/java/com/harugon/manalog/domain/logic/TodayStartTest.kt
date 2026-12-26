package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.logic.TodayStart.Stage
import com.harugon.manalog.domain.logic.TodayStart.Way
import com.harugon.manalog.domain.model.DayStats
import com.harugon.manalog.domain.model.DayStatus
import com.harugon.manalog.domain.model.ManualSessionData
import com.harugon.manalog.domain.model.UsageSessionData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** ホームの「今日やること」ボタンの決め方 */
class TodayStartTest {

    private val min = 60_000L
    private val anki = TodayStart.App("anki", "AnkiDroid")
    private val duo = TodayStart.App("duo", "Duolingo")
    private val timer = Way.Timer(5)

    private fun day(seconds: Long = 0, status: DayStatus = DayStatus.TODAY, rest: Boolean = false) =
        DayStats(LocalDate.of(2026, 12, 26), 600, seconds, 0, emptyList(), status, measured = true, hasProvisional = false, isRestDay = rest)

    private fun use(pkg: String, end: Long, minutes: Int = 10) =
        UsageSessionData(0, pkg, end * min - minutes * min, end * min, SessionQuality.CLOSED)

    private fun record(end: Long, fromTimer: Boolean) = ManualSessionData(0, (end - 10) * min, end * min, null, fromTimer = fromTimer)

    private fun plan(
        today: DayStats = day(),
        apps: List<TodayStart.App> = listOf(anki, duo),
        usage: List<UsageSessionData> = emptyList(),
        manual: List<ManualSessionData> = emptyList(),
        canMeasure: Boolean = true,
    ) = TodayStart.plan(today, apps, usage, manual, canMeasure)

    @Test
    fun repeatsTheWayUsedLastTime() {
        val app = plan(usage = listOf(use("anki", 100), use("duo", 200)), manual = listOf(record(150, fromTimer = true)))
        assertEquals("最後に使ったアプリ", Way.OpenApp("duo", "Duolingo"), app.primary)
        assertEquals(timer, app.secondary)

        val byTimer = plan(usage = listOf(use("anki", 100), use("duo", 200)), manual = listOf(record(250, fromTimer = true)))
        assertEquals("前回がタイマーならタイマー", timer, byTimer.primary)
        assertEquals("アプリは下に小さく", Way.OpenApp("duo", "Duolingo"), byTimer.secondary)
    }

    @Test
    fun ignoresAccidentalOpensRemovedAppsAndHandWrittenRecords() {
        val r = plan(
            usage = listOf(use("anki", 100), use("duo", 200, minutes = 1), use("gone", 300)),
            manual = listOf(record(400, fromTimer = false)),
        )
        assertEquals(Way.OpenApp("anki", "AnkiDroid"), r.primary)
    }

    @Test
    fun startsSomehowEvenWithoutHistory() {
        assertEquals("登録したアプリがあれば、それを開く", Way.OpenApp("anki", "AnkiDroid"), plan().primary)
        val none = plan(apps = emptyList())
        assertEquals(timer, none.primary)
        assertNull(none.secondary)
    }

    @Test
    fun usesTheTimerWhenAppsCannotBeMeasured() {
        val r = plan(usage = listOf(use("anki", 100)), canMeasure = false)
        assertEquals(timer, r.primary)
        assertEquals(Way.OpenApp("anki", "AnkiDroid"), r.secondary)
    }

    @Test
    fun becomesQuietAfterTheGoalAndOnRestDays() {
        assertEquals(Stage.FIRST, plan().stage)
        assertEquals(Stage.MORE, plan(today = day(120)).stage)
        assertEquals(Stage.EASY, plan(today = day(700, DayStatus.ACHIEVED)).stage)
        assertEquals(Stage.EASY, plan(today = day(rest = true)).stage)
        assertEquals("休息日でも、始めていれば続きを応援する", Stage.MORE, plan(today = day(120, rest = true)).stage)
    }
}
