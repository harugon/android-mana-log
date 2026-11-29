package com.harugon.manalog.domain.model

/**
 * ともしび育成・学習の森（F20）のモデル。
 *
 * レベル・森の段階・アイテムはすべて学習履歴から算出する。保存するのは「確認済み報酬ID」などの表示状態だけ。
 * アイテムIDは安定した識別子とし、表示名や列挙順序に依存させない。
 */

/** ともしびの成長段階（仕様 4） */
data class GrowthLevel(
    val level: Int,
    val title: String,
    /** このレベルに必要な累計EXP（＝累計学習分） */
    val requiredExp: Long,
    /** 外見の変化（図鑑・TalkBack用） */
    val appearance: String,
)

/** 学習の森の発展段階（仕様 5.1）。ともしびのレベルと同じEXPで発展する */
data class ForestStage(
    val level: Int,
    val name: String,
    /** 解放される風景 */
    val scenery: String,
)

enum class ItemCategory(val label: String) {
    NATURE("自然"),
    FURNITURE("家具"),
    CREATURE("生き物"),
    DECORATION("装飾"),
}

/** アイテムの解放条件 */
sealed interface UnlockCondition {
    /** 累計EXP（森の段階）で解放 */
    data class Exp(val exp: Long) : UnlockCondition
    /** 最長連続達成日数で解放（仕様 6） */
    data class LongestStreak(val days: Int) : UnlockCondition
}

data class ForestItem(
    /** 安定した識別子（保存・報酬IDに使う） */
    val id: String,
    val name: String,
    val category: ItemCategory,
    val description: String,
    val condition: UnlockCondition,
)

/** 未確認の成長報酬 */
sealed interface GrowthReward {
    val id: String

    data class LevelUp(val level: GrowthLevel, val stage: ForestStage) : GrowthReward {
        override val id: String get() = levelRewardId(level.level)
    }

    data class StreakItem(val item: ForestItem) : GrowthReward {
        override val id: String get() = itemRewardId(item.id)
    }

    companion object {
        fun levelRewardId(level: Int) = "level:$level"
        fun itemRewardId(itemId: String) = "item:$itemId"
    }
}

/** 一度に通過した報酬のまとめ（仕様 8.4：最終到達レベルと新規解放内容をまとめて表示） */
data class GrowthCelebration(
    /** 到達した最終レベル（レベルアップがなければ null） */
    val level: GrowthLevel?,
    val stage: ForestStage?,
    /** 新しく見られる風景・アイテム（レベルアップで増えた風景と連続達成記念） */
    val newItems: List<ForestItem>,
    val rewardIds: Set<String>,
    /** 既存ユーザーの初回表示（過去分をまとめて案内する） */
    val isIntroduction: Boolean,
)

/** 現在の育成状態（学習履歴から毎回算出する） */
data class GrowthState(
    /** 確定区間（OPENを除く）の累計学習ミリ秒 */
    val confirmedMillis: Long,
    /** 計測中（OPEN）の区間を含めたときの増分ミリ秒（表示のみ・判定には使わない） */
    val provisionalMillis: Long,
    val level: GrowthLevel,
    val next: GrowthLevel?,
    val stage: ForestStage,
    val nextStage: ForestStage?,
    /** 確定区間で判定した最長連続達成日数 */
    val longestStreak: Int,
    val unlockedItems: List<ForestItem>,
) {
    /** 累計EXP：累計秒数を60で割って切り捨て */
    val exp: Long get() = confirmedMillis / 60_000L
    val confirmedSeconds: Long get() = confirmedMillis / 1000L
    val isMaxLevel: Boolean get() = next == null

    /** 次のレベルまでに必要な学習秒数（最大レベルでは 0） */
    val secondsToNext: Long
        get() = next?.let { (it.requiredExp * 60L - confirmedSeconds).coerceAtLeast(1L) } ?: 0L

    /** 現在レベル内の進捗（0..1） */
    val progress: Float
        get() {
            val n = next ?: return 1f
            val span = (n.requiredExp - level.requiredExp).coerceAtLeast(1L).toFloat()
            return ((confirmedMillis / 60_000f - level.requiredExp) / span).coerceIn(0f, 1f)
        }

    val unlockedIds: Set<String> get() = unlockedItems.mapTo(HashSet()) { it.id }

    fun isUnlocked(item: ForestItem) = item.id in unlockedIds
}
