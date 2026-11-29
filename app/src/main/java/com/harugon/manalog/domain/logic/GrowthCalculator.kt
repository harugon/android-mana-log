package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.ForestItem
import com.harugon.manalog.domain.model.ForestStage
import com.harugon.manalog.domain.model.GrowthCelebration
import com.harugon.manalog.domain.model.GrowthLevel
import com.harugon.manalog.domain.model.GrowthReward
import com.harugon.manalog.domain.model.GrowthState
import com.harugon.manalog.domain.model.ItemCategory
import com.harugon.manalog.domain.model.UnlockCondition

/** レベル・森の段階・アイテムの定義（仕様 4 / 5.1 / 6 / 7.1） */
object GrowthTable {

    val LEVELS: List<GrowthLevel> = listOf(
        GrowthLevel(1, "小さな火種", 0, "小さなオレンジ色の炎"),
        GrowthLevel(2, "めばえの炎", 30, "炎が少し大きくなった"),
        GrowthLevel(3, "あたたかな灯", 120, "頬が輝き、柔らかな光をまとう"),
        GrowthLevel(4, "ともしび", 300, "おなじみの、ともしびの姿"),
        GrowthLevel(5, "森の案内人", 600, "周りに小さな光の粒が漂う"),
        GrowthLevel(6, "知恵の炎", 1_500, "炎の中心が金色に輝く"),
        GrowthLevel(7, "希望の炎", 3_000, "炎の先に虹色の光が加わる"),
        GrowthLevel(8, "森の守護者", 6_000, "背中に光の輪が現れる"),
        GrowthLevel(9, "星を灯す者", 15_000, "星の粒が周りを舞う"),
        GrowthLevel(10, "伝説のともしび", 30_000, "黄金の冠と幻想的なオーラをまとう"),
    )

    val STAGES: List<ForestStage> = listOf(
        ForestStage(1, "はじまりの草原", "草地・小石"),
        ForestStage(2, "めばえの丘", "小さな芽"),
        ForestStage(3, "花咲く草原", "草花・蝶"),
        ForestStage(4, "若葉の小道", "若木・小道"),
        ForestStage(5, "緑の森", "複数の木・切り株"),
        ForestStage(6, "せせらぎの森", "小川・橋"),
        ForestStage(7, "癒やしの森", "池・小動物"),
        ForestStage(8, "光の森", "ランタン・蛍"),
        ForestStage(9, "星降る森", "大樹・星空"),
        ForestStage(10, "知恵の楽園", "黄金の大樹・虹色の光"),
    )

    val MAX_LEVEL: Int get() = LEVELS.last().level

    fun level(level: Int): GrowthLevel = LEVELS[(level - 1).coerceIn(0, LEVELS.lastIndex)]
    fun stage(level: Int): ForestStage = STAGES[(level - 1).coerceIn(0, STAGES.lastIndex)]
    private fun exp(level: Int) = UnlockCondition.Exp(level(level).requiredExp)

    /** 森の段階で解放される風景（図鑑ではアイテムとして扱う） */
    val SCENERY_ITEMS: List<ForestItem> = listOf(
        ForestItem("pebble", "小石", ItemCategory.NATURE, "はじまりの草原にころがる、まるい小石。", exp(1)),
        ForestItem("sprout", "小さな芽", ItemCategory.NATURE, "最初の学びから顔を出した、ふたばの芽。", exp(2)),
        ForestItem("butterfly", "蝶", ItemCategory.CREATURE, "花の香りにさそわれて、ひらひら遊びにきた蝶。", exp(3)),
        ForestItem("sapling", "若木", ItemCategory.NATURE, "小道のわきで、すくすく伸びる若い木。", exp(4)),
        ForestItem("signpost", "看板", ItemCategory.FURNITURE, "「この先 学びの森」と書かれた木の看板。", exp(4)),
        ForestItem("stump", "切り株", ItemCategory.NATURE, "ひと休みにちょうどいい、年輪の切り株。", exp(5)),
        ForestItem("mushroom", "きのこ", ItemCategory.NATURE, "木かげにぽこっと生えた、赤い水玉のきのこ。", exp(5)),
        ForestItem("bridge", "小川と橋", ItemCategory.FURNITURE, "せせらぎにかかる、手作りの木の橋。", exp(6)),
        ForestItem("bird", "小鳥", ItemCategory.CREATURE, "枝の上で歌う、おしゃべりな小鳥。", exp(6)),
        ForestItem("rabbit", "うさぎ", ItemCategory.CREATURE, "池のほとりで耳をぴくぴくさせる、のんびり屋のうさぎ。", exp(7)),
        ForestItem("firefly", "蛍とランタン", ItemCategory.CREATURE, "小道を照らすランタンと、夜にまたたく蛍。", exp(8)),
        ForestItem("great_tree", "大樹", ItemCategory.NATURE, "星空にとどきそうな、森いちばんの大きな木。", exp(9)),
        ForestItem("crystal", "クリスタル", ItemCategory.DECORATION, "星のかけらが固まってできた、青く光る結晶。", exp(9)),
        ForestItem("golden_tree", "黄金の大樹", ItemCategory.DECORATION, "積み重ねた学びで金色に輝く、知恵の大樹。", exp(10)),
    )

    /** 最長連続達成日数で解放される記念アイテム（仕様 6） */
    val STREAK_ITEMS: List<ForestItem> = listOf(
        ForestItem("streak_flower", "小さな花", ItemCategory.NATURE, "三日続けた記念に咲いた、ちいさな花。", UnlockCondition.LongestStreak(3)),
        ForestItem("streak_clover", "四つ葉のクローバー", ItemCategory.NATURE, "一週間の記念。見つけた人に幸運を運ぶよ。", UnlockCondition.LongestStreak(7)),
        ForestItem("streak_bench", "木製のベンチ", ItemCategory.FURNITURE, "二週間の記念。ともしびと並んで座れるベンチ。", UnlockCondition.LongestStreak(14)),
        ForestItem("streak_lantern", "金色のランタン", ItemCategory.FURNITURE, "ひと月の記念。森をやさしく照らす金色の灯り。", UnlockCondition.LongestStreak(30)),
        ForestItem("streak_rainbow_butterfly", "虹色の蝶", ItemCategory.CREATURE, "五十日の記念。羽が七色にきらめく、めずらしい蝶。", UnlockCondition.LongestStreak(50)),
        ForestItem("streak_monument", "伝説の石碑", ItemCategory.DECORATION, "百日の記念。きみの歩みが刻まれた石碑。", UnlockCondition.LongestStreak(100)),
        ForestItem("streak_eternal_flame", "永遠の炎", ItemCategory.DECORATION, "一年の記念。決して消えない、ともしびの兄弟。", UnlockCondition.LongestStreak(365)),
    )

    val ALL_ITEMS: List<ForestItem> = SCENERY_ITEMS + STREAK_ITEMS

    fun item(id: String): ForestItem? = ALL_ITEMS.firstOrNull { it.id == id }

    fun conditionLabel(c: UnlockCondition): String = when (c) {
        is UnlockCondition.Exp -> if (c.exp == 0L) "はじめから" else "累計学習 ${durationLabel(c.exp)}"
        is UnlockCondition.LongestStreak -> "最長 ${c.days}日連続で達成"
    }

    /** EXP（分）を「30分」「2時間」「25時間」のように表す */
    fun durationLabel(exp: Long): String = when {
        exp < 60 -> "${exp}分"
        exp % 60 == 0L -> "${exp / 60}時間"
        else -> "${exp / 60}時間${exp % 60}分"
    }
}

/**
 * 育成状態の算出（仕様 3 / 12.1）。Android に依存しない純粋なロジック。
 *
 * - 自動計測のうち進行中（OPEN）の区間を除き、自動計測と手動記録の和集合から累計学習時間を求める。
 *   重複する時間（アプリ間・グループ間・自動と手動）は二重加算しない。
 * - 経験値をイベントごとに加算・保存せず、毎回履歴から算出する。再同期や区間の更新で二重加算しない。
 * - 最長連続達成日数も、同じ確定区間を使った既存の達成判定（StatsCalculator）で求める。
 */
object GrowthCalculator {

    /** 進行中（OPEN）の自動計測区間を除いた入力 */
    fun confirmedInput(input: StatsInput): StatsInput =
        input.copy(usageSessions = input.usageSessions.filter { it.quality != SessionQuality.OPEN })

    fun compute(input: StatsInput): GrowthState {
        val confirmed = confirmedInput(input)
        val confirmedMillis = totalMillis(confirmed)
        val allMillis = totalMillis(input)
        val longest = if (input.setupAt == null) 0 else StatsCalculator(confirmed).streak().longest
        return stateOf(confirmedMillis, longest, provisionalMillis = (allMillis - confirmedMillis).coerceAtLeast(0))
    }

    /** 累計ミリ秒と最長連続達成日数から状態を作る */
    fun stateOf(confirmedMillis: Long, longestStreak: Int, provisionalMillis: Long = 0): GrowthState {
        val exp = confirmedMillis / 60_000L
        val level = levelFor(exp)
        val next = GrowthTable.LEVELS.getOrNull(level.level)
        val unlocked = GrowthTable.ALL_ITEMS.filter { isUnlocked(it, exp, longestStreak) }
        return GrowthState(
            confirmedMillis = confirmedMillis,
            provisionalMillis = provisionalMillis,
            level = level,
            next = next,
            stage = GrowthTable.stage(level.level),
            nextStage = next?.let { GrowthTable.stage(it.level) },
            longestStreak = longestStreak,
            unlockedItems = unlocked,
        )
    }

    fun levelFor(exp: Long): GrowthLevel = GrowthTable.LEVELS.last { exp >= it.requiredExp }

    fun isUnlocked(item: ForestItem, exp: Long, longestStreak: Int): Boolean = when (val c = item.condition) {
        is UnlockCondition.Exp -> exp >= c.exp
        is UnlockCondition.LongestStreak -> longestStreak >= c.days
    }

    /**
     * 集計対象の学習区間の和集合（ミリ秒）。
     * StatsCalculator と同じく、利用開始日（学習タイムゾーンの 0:00）から現在時刻までを対象とする。
     */
    fun totalMillis(input: StatsInput): Long {
        val setupAt = input.setupAt ?: return 0L
        val zone = input.zone
        val from = java.time.Instant.ofEpochMilli(setupAt).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        val range = TimeInterval(from, input.now)
        if (range.isEmpty) return 0L
        val intervals = input.usageSessions.map { TimeInterval(it.start, it.end) } +
            input.manualSessions.map { TimeInterval(it.start, it.end) }
        return Intervals.totalMillis(Intervals.clip(intervals, range))
    }

    /** 到達済みの報酬（レベル2以上のレベルアップと、連続達成記念アイテム） */
    fun reachedRewards(state: GrowthState): List<GrowthReward> {
        val levels = GrowthTable.LEVELS.filter { it.level in 2..state.level.level }
            .map { GrowthReward.LevelUp(it, GrowthTable.stage(it.level)) }
        val items = GrowthTable.STREAK_ITEMS.filter { state.isUnlocked(it) }.map { GrowthReward.StreakItem(it) }
        return levels + items
    }

    /** まだ確認していない報酬 */
    fun pendingRewards(state: GrowthState, seenIds: Set<String>): List<GrowthReward> =
        reachedRewards(state).filter { it.id !in seenIds }

    /**
     * 未確認の報酬を1つの演出にまとめる。複数レベルを一度に通過した場合は最終到達レベルと、
     * その間に解放された風景・アイテムをまとめて返す。報酬がなければ null。
     */
    fun celebration(state: GrowthState, seenIds: Set<String>, isIntroduction: Boolean = false): GrowthCelebration? {
        val pending = pendingRewards(state, seenIds)
        if (pending.isEmpty()) return null
        val levelUps = pending.filterIsInstance<GrowthReward.LevelUp>()
        val top = levelUps.maxByOrNull { it.level.level }
        val newLevels = levelUps.mapTo(HashSet()) { it.level.level }
        val scenery = GrowthTable.SCENERY_ITEMS.filter { item ->
            val c = item.condition as UnlockCondition.Exp
            newLevels.any { GrowthTable.level(it).requiredExp == c.exp }
        }
        val streakItems = pending.filterIsInstance<GrowthReward.StreakItem>().map { it.item }
        return GrowthCelebration(
            level = top?.level,
            stage = top?.stage,
            newItems = scenery + streakItems,
            rewardIds = pending.mapTo(LinkedHashSet()) { it.id },
            isIntroduction = isIntroduction,
        )
    }

    /** 次のレベルアップまでの残りが少ない（ひとことの「レベルアップ直前」に使う） */
    fun isNearLevelUp(state: GrowthState, thresholdSeconds: Long = 10 * 60L): Boolean =
        !state.isMaxLevel && state.secondsToNext <= thresholdSeconds

    /** 達成通知に統合する育成の告知文（タイトル, 本文）。報酬がなければ null */
    fun notificationText(c: GrowthCelebration): Pair<String, String>? {
        val level = c.level
        val stage = c.stage
        val streakItem = c.newItems.lastOrNull { it.condition is UnlockCondition.LongestStreak }
        return when {
            level != null && stage != null -> "ともしびがLv.${level.level}に成長！" to "きみの学びで、${stage.name}が生まれたよ。"
            streakItem != null -> "新しい宝物「${streakItem.name}」" to "一緒に歩いてきた記念に、新しい宝物が増えたよ！"
            else -> null
        }
    }
}
