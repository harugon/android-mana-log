package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.logic.TomoshibiAgent.Fact
import com.harugon.manalog.domain.logic.TomoshibiAgent.Help
import com.harugon.manalog.domain.logic.TomoshibiAgent.Situation
import com.harugon.manalog.domain.model.GoalSetting
import com.harugon.manalog.domain.model.ManualSessionData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TomoshibiAgentTest {

    private val today = LocalDate.of(2026, 12, 17) // 木曜日
    private val zone = ZoneId.of("Asia/Tokyo")

    private fun ctx(hour: Int, minute: Int = 0, seconds: Long = 0, achieved: Boolean = false, missed: Int = 0, rest: Boolean = false) = CheerContext(
        date = today, minuteOfDay = hour * 60 + minute, streakBeforeToday = 2, goalMinutes = 10, todaySeconds = seconds,
        achieved = achieved, consecutiveMissedDays = missed, yesterdayAchieved = true, isRestDay = rest,
    )

    private fun at(cheer: CheerContext, usual: Int? = 20 * 60) =
        Situation(cheer, usual, timerActive = false, guiding = false, offersEnabled = true, declinedToday = false)

    // ---- 誘うかどうか ----

    @Test
    fun waitsForTheUsualTimeBeforeInviting() {
        assertFalse("いつもの時間より前は、自分からは誘わない", TomoshibiAgent.shouldOffer(at(ctx(19, 30))))
        assertTrue("いつもの時間の5分前から", TomoshibiAgent.shouldOffer(at(ctx(19, 55))))
        assertTrue(TomoshibiAgent.shouldOffer(at(ctx(21))))
        assertFalse("リズムがわからないうちは、夕方まで待つ", TomoshibiAgent.shouldOffer(at(ctx(15, 59), usual = null)))
        assertTrue(TomoshibiAgent.shouldOffer(at(ctx(16), usual = null)))
    }

    @Test
    fun neverInvitesWhenItWouldBeABother() {
        val evening = at(ctx(20))
        val quiet = mapOf(
            "断られた日" to evening.copy(declinedToday = true),
            "タイマーの動作中" to evening.copy(timerActive = true),
            "はじめの一歩の案内中" to evening.copy(guiding = true),
            "設定でオフ" to evening.copy(offersEnabled = false),
            "もう学習した" to at(ctx(20, seconds = 60)),
            "達成した" to at(ctx(20, seconds = 600, achieved = true)),
            "休息日" to at(ctx(20, rest = true)),
            "夜ふけ" to at(ctx(22)),
            "早朝" to at(ctx(5), usual = 5 * 60),
        )
        for ((why, s) in quiet) {
            assertFalse(why, TomoshibiAgent.mayOffer(s))
            for (turn in 0..6) assertFalse("$why・$turn 回目", TomoshibiAgent.talk(s, turn).help is Help.Study)
        }
    }

    @Test
    fun welcomesBackBeforeInviting() {
        val back = at(ctx(20, missed = 3))
        assertEquals("数日あいたら、まず「おかえり」だけ", CheerSituation.HOME_RETURN, TomoshibiAgent.talk(back, 0).situation)
        assertNull(TomoshibiAgent.talk(back, 0).help)
        assertEquals("話しかけてくれたら、誘ってみる", Help.Study(5), TomoshibiAgent.talk(back, 1).help)
    }

    @Test
    fun inviteMentionsTheUsualTimeOnlyAroundIt() {
        assertEquals(CheerSituation.OFFER_USUAL, TomoshibiAgent.talk(at(ctx(20, 10)), 0).situation)
        assertEquals(CheerSituation.OFFER, TomoshibiAgent.talk(at(ctx(21, 30)), 0).situation)
        assertEquals(CheerSituation.OFFER, TomoshibiAgent.talk(at(ctx(17), usual = null), 0).situation)
    }

    // ---- 何を話すか ----

    private val memory = Fact("思い出の話", Help.Memories)
    private val rhythm = Fact("リズムの話")

    @Test
    fun tapsAlternateBetweenTopicsAndCheers() {
        val s = at(ctx(12))
        val talks = (0..8).map { TomoshibiAgent.talk(s, it, facts = listOf(memory, rhythm)) }
        assertEquals(CheerSituation.HOME_START, talks[0].situation)
        assertEquals(Help.Study(5), talks[1].help)
        assertNull("続けて質問しない", talks[2].help)
        assertEquals(memory.line, talks[3].fact)
        assertEquals(rhythm.line, talks[5].fact)
        assertEquals("話題がなくなったら、いつものひとこと", CheerSituation.HOME_START, talks[7].situation)
        assertNotEquals("毎回ちがう文になるよう、数を渡す", talks[6].seed, talks[8].seed)
    }

    @Test
    fun theSameInviteIsNotRepeatedOnTap() {
        val s = at(ctx(20))
        assertEquals(Help.Study(5), TomoshibiAgent.talk(s, 0, facts = listOf(memory)).help)
        assertEquals(memory.line, TomoshibiAgent.talk(s, 1, facts = listOf(memory)).fact)
    }

    @Test
    fun specialDayIsToldFirstUnlessItIsTimeToStudy() {
        val special = Fact("出会って100日", Help.Memories)
        assertEquals(special.line, TomoshibiAgent.talk(at(ctx(12)), 0, special).fact)
        assertEquals(Help.Study(5), TomoshibiAgent.talk(at(ctx(20)), 0, special).help)
        assertEquals("誘いのあとでも聞ける", special.line, TomoshibiAgent.talk(at(ctx(20)), 1, special).fact)
    }

    @Test
    fun staysQuietAtNightAndWhileStudying() {
        for (s in listOf(at(ctx(23)), at(ctx(12)).copy(timerActive = true))) {
            for (turn in 0..6) {
                val t = TomoshibiAgent.talk(s, turn, memory, listOf(memory, rhythm))
                assertNull(t.fact)
                assertNull(t.help)
            }
        }
    }

    @Test
    fun invitationsAskAndNothingBlames() {
        for (s in listOf(CheerSituation.OFFER, CheerSituation.OFFER_USUAL)) CheerBank.all(s).forEach { assertTrue(it, it.endsWith("？")) }
        val facts = (0..23).map { RhythmTalk.line(it * 60) } + ChartInsights.INVITE + ScreenTalk.AWAY
        facts.forEach { assertTrue(it, CheerPrompt.isAcceptable(it)) }
    }

    @Test
    fun aiInvitationMustBeAQuestion() {
        val reading = CheerPrompt.read("さそい：今日も一緒にがんばろうね。\nいつもの時間：そろそろ一緒に始めてみる？\nまたあとで：いつでも待ってるよ。")
        assertEquals(setOf(CheerSituation.OFFER_USUAL, CheerSituation.OFFER_DECLINED), reading.lines.keys)
        assertEquals(mapOf(CheerPrompt.Reject.NOT_ASKING to 1), reading.rejected)
    }

    // ---- 思い出・グラフの気づき ----

    private fun calc(setup: LocalDate, now: LocalDate, studied: Map<LocalDate, Int>): StatsCalculator {
        fun at(d: LocalDate, h: Int) = d.atTime(h, 0).atZone(zone).toInstant().toEpochMilli()
        val nowMs = at(now, 21)
        val manual = studied.entries.mapIndexed { i, (d, min) -> ManualSessionData(i.toLong(), at(d, 9), at(d, 9) + min * 60_000L, null) }
        return StatsCalculator(
            StatsInput(zone, nowMs, at(setup, 0), emptyList(), manual, listOf(GoalSetting(setup, 600)), listOf(TimeInterval(at(setup, 0), nowMs))),
        )
    }

    private fun memories(calc: StatsCalculator) = Memories(calc.today, calc.setupDate, calc.history())

    /** 数は記録から入るので、数を除いた言い回しが、いつものひとことと同じ基準を満たすこと */
    private fun assertKind(line: String) = assertTrue(line, CheerPrompt.isAcceptable(line.replace(Regex("[0-9]+"), "何")))

    @Test
    fun memoriesComeFromTheRecord() {
        val setup = today.minusDays(20)
        // 出会った2日後に短く、その翌日から3日続けて達成。2日目に長く学ぶ
        val studied = mapOf(setup.plusDays(2) to 5, setup.plusDays(3) to 12, setup.plusDays(4) to 65, setup.plusDays(5) to 10)
        val m = memories(calc(setup, today, studied))
        assertEquals(21, m.daysTogether)
        assertEquals(4, m.studyDays)
        assertEquals(
            setOf(
                Memory(Memory.Kind.MEET, setup),
                Memory(Memory.Kind.FIRST_STUDY, setup.plusDays(2)),
                Memory(Memory.Kind.FIRST_GOAL, setup.plusDays(3)),
                Memory(Memory.Kind.STREAK, setup.plusDays(5), 3),
                Memory(Memory.Kind.TOTAL_HOURS, setup.plusDays(4), 1),
                Memory(Memory.Kind.BEST_DAY, setup.plusDays(4), 65 * 60),
            ),
            m.all.toSet(),
        )
        assertEquals("新しい順", m.all.sortedByDescending { it.date }.map { it.date }, m.all.map { it.date })
        m.all.forEach { assertKind(it.talk) }
        // 記録を消せば、思い出も消える
        assertEquals(listOf(Memory.Kind.MEET), memories(calc(setup, today, emptyMap())).all.map { it.kind })
        assertTrue(Memories(today, null, emptyList()).all.isEmpty())
    }

    @Test
    fun remembersTheSameDayLongAgo() {
        val studied = mapOf(today.minusYears(1) to 20, today.minusMonths(1) to 15)
        val m = memories(calc(today.minusYears(1).minusDays(3), today, studied))
        assertEquals("1年前の今日も、20分学んでたよ。目標も達成してたね！", m.recall()!!.line)
        val month = memories(calc(today.minusMonths(1), today, mapOf(today.minusMonths(1) to 5)))
        assertEquals("1か月前の今日も、5分学んでたよ。続いてるね！", month.recall()!!.line)
        assertEquals(Help.Memories, month.recall()!!.help)
        assertNull("会ったその日は、まだ思い出がない", memories(calc(today, today, emptyMap())).recall())
    }

    @Test
    fun celebratesDaysTogetherOnlyOnMilestones() {
        fun special(daysAgo: Long) = memories(calc(today.minusDays(daysAgo), today, emptyMap())).special()?.line
        assertTrue(special(99)!!.contains("100日目"))
        assertTrue(special(6)!!.contains("7日目"))
        assertNull(special(98))
        assertNull(special(0))
        val years = memories(calc(today.minusYears(2), today, emptyMap())).special()!!.line
        assertTrue(years, years.contains("2年"))
        listOf(special(99)!!, years).forEach(::assertKind)
    }

    @Test
    fun insightsPointAtTheBestOfEachChart() {
        // 火曜日に長く、水曜日と今日に短く
        val c = calc(today.minusDays(30), today, mapOf(today.minusDays(2) to 42, today.minusDays(1) to 12, today to 10))
        fun of(c: StatsCalculator, manual: List<ManualSessionData>) =
            ChartInsights.of(c.today, c.days(c.today.minusDays(6), c.today), PatternAnalyzer.analyze(c.today, zone, emptyList(), manual))
        val start = { d: LocalDate -> d.atTime(9, 0).atZone(zone).toInstant().toEpochMilli() }
        val manual = listOf(today.minusDays(2) to 42, today.minusDays(1) to 12, today to 10).map { (d, m) -> ManualSessionData(1, start(d), start(d) + m * 60_000L, null) }
        val insights = of(c, manual)
        assertEquals(
            listOf(ChartInsight.Spot.Day(today.minusDays(2)), ChartInsight.Spot.Weekday(java.time.DayOfWeek.TUESDAY), ChartInsight.Spot.Hour(9)),
            insights.map { it.spot },
        )
        assertEquals("火曜日がいちばん長かったよ。42分も学んだね！", insights[0].line)
        insights.forEach { assertKind(it.line) }

        assertTrue("記録がなければ、何も話さない", of(calc(today.minusDays(3), today, emptyMap()), emptyList()).isEmpty())
        val first = of(calc(today, today, mapOf(today to 8)), listOf(manual.last()))
        assertEquals("学習した日が少ないうちは、傾向を話さない", 1, first.size)
        assertTrue(first[0].line, first[0].line.contains("今日"))
    }
}
