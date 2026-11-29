package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.GoalSetting
import com.harugon.manalog.domain.model.GrowthReward
import com.harugon.manalog.domain.model.ManualSessionData
import com.harugon.manalog.domain.model.StudyGroup
import com.harugon.manalog.domain.model.UnlockCondition
import com.harugon.manalog.domain.model.UsageSessionData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** ともしび育成・学習の森（F20）の受入試験のうち、ロジックで判定できるもの */
class GrowthCalculatorTest {

    private val zone = ZoneId.of("Asia/Tokyo")
    private val setupDate = LocalDate.of(2026, 11, 1)
    private val min = 60_000L
    private val sec = 1_000L

    private fun at(date: LocalDate, h: Int, m: Int = 0) = date.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private fun usage(pkg: String, start: Long, end: Long, q: SessionQuality = SessionQuality.CLOSED) =
        UsageSessionData(0, pkg, start, end, q)
    private fun manual(start: Long, end: Long, id: Long = 1, groupId: Long? = null) = ManualSessionData(id, start, end, null, groupId)

    private fun input(
        now: Long,
        usage: List<UsageSessionData> = emptyList(),
        manual: List<ManualSessionData> = emptyList(),
        coverage: List<TimeInterval> = listOf(TimeInterval(at(setupDate, 0), now)),
        rest: Set<LocalDate> = emptySet(),
        groups: List<StudyGroup> = emptyList(),
        zone: ZoneId = this.zone,
        goalSeconds: Int = 600,
    ) = StatsInput(zone, now, at(setupDate, 0), usage, manual, listOf(GoalSetting(setupDate, goalSeconds)), coverage, rest, groups = groups)

    private val d = LocalDate.of(2026, 11, 10)

    @Test
    fun g01_initialState() {
        val s = GrowthCalculator.compute(input(now = at(d, 12)))
        assertEquals(1, s.level.level)
        assertEquals(0L, s.exp)
        assertEquals("小さな火種", s.level.title)
        assertEquals("はじまりの草原", s.stage.name)
        assertEquals(30 * 60L, s.secondsToNext)
    }

    @Test
    fun g02_g03_levelBoundary() {
        val start = at(d, 9)
        val below = GrowthCalculator.compute(input(now = at(d, 12), usage = listOf(usage("a", start, start + 29 * min + 59 * sec))))
        assertEquals(1, below.level.level)
        assertEquals(29L, below.exp)
        assertEquals(1L, below.secondsToNext)

        val reached = GrowthCalculator.compute(input(now = at(d, 12), usage = listOf(usage("a", start, start + 30 * min))))
        assertEquals(2, reached.level.level)
        assertEquals(30L, reached.exp)
        assertEquals("めばえの丘", reached.stage.name)
    }

    @Test
    fun expIsFlooredOnTotalNotPerSession() {
        // 40秒×3回 = 120秒 → 2 EXP（セッションごとの切り捨てはしない）
        val sessions = (0 until 3).map { i -> usage("a", at(d, 9, i * 10), at(d, 9, i * 10) + 40 * sec) }
        assertEquals(2L, GrowthCalculator.compute(input(now = at(d, 12), usage = sessions)).exp)
        // 日をまたぐ学習も日別の切り捨てをしない（23:59:30〜00:00:30 = 1分）
        val cross = usage("a", at(d, 23, 59) + 30 * sec, at(d.plusDays(1), 0, 0) + 30 * sec)
        assertEquals(1L, GrowthCalculator.compute(input(now = at(d.plusDays(1), 12), usage = listOf(cross))).exp)
    }

    @Test
    fun g04_g05_autoAndManualUnion() {
        val auto = usage("a", at(d, 9), at(d, 9, 10))
        val separate = GrowthCalculator.compute(input(now = at(d, 12), usage = listOf(auto), manual = listOf(manual(at(d, 10), at(d, 10, 5)))))
        assertEquals(15L, separate.exp)
        val overlap = GrowthCalculator.compute(input(now = at(d, 12), usage = listOf(auto), manual = listOf(manual(at(d, 9, 2), at(d, 9, 7)))))
        assertEquals(10L, overlap.exp)
    }

    @Test
    fun g06_multipleAppsAndGroupsAreNotDoubleCounted() {
        val english = StudyGroup(1, "英語", "blue", setOf("duo"), listOf(GoalSetting(setupDate, 600)), 0, setupDate)
        val reading = StudyGroup(2, "読書", "purple", setOf("book"), listOf(GoalSetting(setupDate, 600)), 1, setupDate)
        val s = GrowthCalculator.compute(
            input(
                now = at(d, 12),
                // 画面分割などで2アプリが同時に前面（9:00〜9:20 と 9:10〜9:30）→ 30分
                usage = listOf(usage("duo", at(d, 9), at(d, 9, 20)), usage("book", at(d, 9, 10), at(d, 9, 30))),
                // グループ指定の手動記録も同じ時間帯なら加算しない
                manual = listOf(manual(at(d, 9, 5), at(d, 9, 25), groupId = 1)),
                groups = listOf(english, reading),
            )
        )
        assertEquals(30L, s.exp)
    }

    @Test
    fun g07_g08_partialAndRestDaysStillGrow() {
        val partialDay = d
        val restDay = d.plusDays(1)
        val s = GrowthCalculator.compute(
            input(
                now = at(d.plusDays(2), 12),
                usage = listOf(usage("a", at(partialDay, 9), at(partialDay, 9, 4)), usage("a", at(restDay, 9), at(restDay, 9, 6))),
                rest = setOf(restDay),
            )
        )
        assertEquals(10L, s.exp)
    }

    @Test
    fun unmeasuredDayStillCountsSavedSessions() {
        val s = GrowthCalculator.compute(
            input(now = at(d, 12), usage = listOf(usage("a", at(d, 9), at(d, 9, 30))), coverage = emptyList())
        )
        assertEquals(30L, s.exp)
    }

    @Test
    fun g09_restingDoesNotShrink() {
        val usageList = listOf(usage("a", at(d, 9), at(d, 11)))
        val now = GrowthCalculator.compute(input(now = at(d, 12), usage = usageList))
        val week = GrowthCalculator.compute(input(now = at(d.plusDays(7), 12), usage = usageList))
        assertEquals(now.level, week.level)
        assertEquals(now.exp, week.exp)
        assertEquals(now.unlockedIds, week.unlockedIds)
    }

    private fun streakDays(days: Int, startDay: LocalDate = setupDate) =
        (0 until days).map { i -> usage("a", at(startDay.plusDays(i.toLong()), 9), at(startDay.plusDays(i.toLong()), 9, 10)) }

    @Test
    fun g10_g11_streakItemsUseLongestStreak() {
        val seven = streakDays(7)
        val s7 = GrowthCalculator.compute(input(now = at(setupDate.plusDays(6), 12), usage = seven))
        assertEquals(7, s7.longestStreak)
        assertTrue(s7.unlockedIds.containsAll(listOf("streak_flower", "streak_clover")))
        assertFalse("streak_bench" in s7.unlockedIds)

        // 3日休んでストリークが途切れても、最長記録で解放済みのアイテムは残る
        val later = GrowthCalculator.compute(input(now = at(setupDate.plusDays(10), 12), usage = seven))
        assertTrue("streak_clover" in later.unlockedIds)
        assertEquals(7, later.longestStreak)
    }

    @Test
    fun g12_resyncDoesNotDoubleCount() {
        val a = usage("a", at(d, 9), at(d, 9, 20))
        val once = GrowthCalculator.compute(input(now = at(d, 12), usage = listOf(a)))
        // 同じ区間が再同期で二重に保存されたり、更新で伸びたりしても和集合で数える
        val twice = GrowthCalculator.compute(input(now = at(d, 12), usage = listOf(a, a.copy(id = 2), usage("a", at(d, 9, 5), at(d, 9, 15)))))
        assertEquals(once.exp, twice.exp)
    }

    @Test
    fun g13_deletingManualRecalculatesDownwardWithoutReplay() {
        val m = manual(at(d, 9), at(d, 9, 35))
        val withManual = GrowthCalculator.compute(input(now = at(d, 12), manual = listOf(m)))
        assertEquals(2, withManual.level.level)
        val seen = GrowthCalculator.reachedRewards(withManual).mapTo(HashSet()) { it.id }
        val deleted = GrowthCalculator.compute(input(now = at(d, 12)))
        assertEquals(1, deleted.level.level)
        assertEquals(0L, deleted.exp)
        // g22：再び同じ条件に到達しても、確認済みの演出は繰り返さない
        val again = GrowthCalculator.compute(input(now = at(d, 13), manual = listOf(m)))
        assertNull(GrowthCalculator.celebration(again, seen))
    }

    @Test
    fun g18_maxLevelKeepsCountingExp() {
        val s = GrowthCalculator.stateOf(confirmedMillis = 600L * 60 * min, longestStreak = 0)
        assertEquals(10, s.level.level)
        assertTrue(s.isMaxLevel)
        assertEquals(36_000L, s.exp)
        assertEquals(0L, s.secondsToNext)
        assertEquals(1f, s.progress, 0f)
        assertEquals("知恵の楽園", s.stage.name)
    }

    @Test
    fun g19_multipleLevelsAreSummarized() {
        // いきなり 5時間（Lv.4）に到達：最終レベルと途中の風景をまとめる
        val s = GrowthCalculator.stateOf(confirmedMillis = 300 * min, longestStreak = 3)
        val c = GrowthCalculator.celebration(s, seenIds = emptySet())!!
        assertEquals(4, c.level!!.level)
        assertEquals("若葉の小道", c.stage!!.name)
        assertEquals(listOf("sprout", "butterfly", "sapling", "signpost", "streak_flower"), c.newItems.map { it.id })
        assertEquals(setOf("level:2", "level:3", "level:4", "item:streak_flower"), c.rewardIds)
        // 一部確認済みなら残りだけ
        val partial = GrowthCalculator.celebration(s, seenIds = setOf("level:2", "level:3"))!!
        assertEquals(listOf("sapling", "signpost", "streak_flower"), partial.newItems.map { it.id })
    }

    @Test
    fun g20_openSessionsDoNotGrantRewardsUntilConfirmed() {
        val start = at(d, 9)
        val open = usage("a", start, start + 40 * min, SessionQuality.OPEN)
        val s = GrowthCalculator.compute(input(now = start + 40 * min, usage = listOf(usage("a", start - 20 * min, start), open)))
        assertEquals(20L, s.exp)
        assertEquals(1, s.level.level)
        assertEquals(40 * min, s.provisionalMillis)
        // 確定（CLOSED）になれば反映
        val closed = GrowthCalculator.compute(input(now = start + 40 * min, usage = listOf(usage("a", start - 20 * min, start), open.copy(quality = SessionQuality.CLOSED))))
        assertEquals(60L, closed.exp)
        assertEquals(2, closed.level.level)
        // CUT区間は既存の有効区間と同じく対象
        val cut = GrowthCalculator.compute(input(now = start + 40 * min, usage = listOf(open.copy(quality = SessionQuality.CUT))))
        assertEquals(40L, cut.exp)
    }

    @Test
    fun openSessionDoesNotCountTowardStreakItems() {
        // 3日目の達成が OPEN 区間だけなら「小さな花」はまだ
        val days = streakDays(2) + usage("a", at(setupDate.plusDays(2), 9), at(setupDate.plusDays(2), 9, 10), SessionQuality.OPEN)
        val s = GrowthCalculator.compute(input(now = at(setupDate.plusDays(2), 9, 10), usage = days))
        assertEquals(2, s.longestStreak)
        assertFalse("streak_flower" in s.unlockedIds)
    }

    @Test
    fun g21_timezoneChangeKeepsTotalForSameIntervals() {
        val list = listOf(usage("a", at(d, 9), at(d, 10)), usage("a", at(d.plusDays(1), 22), at(d.plusDays(1), 23)))
        val tokyo = GrowthCalculator.compute(input(now = at(d.plusDays(3), 12), usage = list))
        val ny = GrowthCalculator.compute(input(now = at(d.plusDays(3), 12), usage = list, zone = ZoneId.of("America/New_York")))
        assertEquals(120L, tokyo.exp)
        assertEquals(tokyo.exp, ny.exp)
    }

    @Test
    fun notStartedHasNoGrowth() {
        val s = GrowthCalculator.compute(input(now = at(d, 12)).copy(setupAt = null, usageSessions = listOf(usage("a", at(d, 9), at(d, 10)))))
        assertEquals(0L, s.exp)
    }

    @Test
    fun tablesAreConsistent() {
        assertEquals(10, GrowthTable.LEVELS.size)
        assertEquals(10, GrowthTable.STAGES.size)
        assertEquals(listOf(0L, 30, 120, 300, 600, 1500, 3000, 6000, 15000, 30000), GrowthTable.LEVELS.map { it.requiredExp })
        assertEquals(GrowthTable.ALL_ITEMS.size, GrowthTable.ALL_ITEMS.map { it.id }.toSet().size)
        assertEquals(listOf(3, 7, 14, 30, 50, 100, 365), GrowthTable.STREAK_ITEMS.map { (it.condition as UnlockCondition.LongestStreak).days })
        // すべての段階に風景アイテムがある
        GrowthTable.LEVELS.forEach { l ->
            assertTrue(GrowthTable.SCENERY_ITEMS.any { (it.condition as UnlockCondition.Exp).exp == l.requiredExp })
        }
        assertEquals("2時間", GrowthTable.durationLabel(120))
        assertEquals("30分", GrowthTable.durationLabel(30))
    }

    @Test
    fun notificationTextForLevelAndItem() {
        val s = GrowthCalculator.stateOf(confirmedMillis = 600 * min, longestStreak = 0)
        val c = GrowthCalculator.celebration(s, seenIds = (2..4).map { GrowthReward.levelRewardId(it) }.toSet())!!
        assertEquals("ともしびがLv.5に成長！" to "きみの学びで、緑の森が生まれたよ。", GrowthCalculator.notificationText(c))
        val item = GrowthCalculator.celebration(
            GrowthCalculator.stateOf(0, longestStreak = 7), seenIds = setOf("item:streak_flower"),
        )!!
        assertEquals("新しい宝物「四つ葉のクローバー」", GrowthCalculator.notificationText(item)!!.first)
    }

    @Test
    fun nearLevelUp() {
        assertTrue(GrowthCalculator.isNearLevelUp(GrowthCalculator.stateOf(25 * min, 0)))
        assertFalse(GrowthCalculator.isNearLevelUp(GrowthCalculator.stateOf(5 * min, 0)))
        assertFalse(GrowthCalculator.isNearLevelUp(GrowthCalculator.stateOf(40_000 * min, 0)))
    }
}
