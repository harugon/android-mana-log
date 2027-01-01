package com.harugon.manalog.domain.logic

/** しばらく画面にさわられていないときの、ともしびの様子 */
enum class Idleness {
    /** いつもどおり */
    AWAKE,

    /** まわりを眺める・のびをする */
    BORED,

    /** 座って、うとうとする */
    NAPPING,
    ;

    /**
     * 眺め始める・うとうとし始めるまでの時間。さわっていないだけで、画面は読まれていることがあるので、状況によって変える。
     */
    enum class Pace(val boredMillis: Long, val napMillis: Long) {
        /** ホームなど：ともしびと過ごしているところ */
        HOME(15_000, 45_000),

        /** 夜：眠くなるのが、すこし早い */
        EVENING(12_000, 30_000),

        /** グラフや設定など、文章や数字を読む画面。スクロールしたあとも。読むじゃまをせず、めったに眠らない */
        READING(45_000, 120_000),

        /** いっしょに勉強している・案内している：眠らない */
        NEVER(Long.MAX_VALUE, Long.MAX_VALUE),
    }

    companion object {
        /** @param scrolled 最後にしたのがスクロール（続きを読んでいるとみなす） */
        fun of(untouchedMillis: Long, pace: Pace = Pace.HOME, scrolled: Boolean = false): Idleness {
            val p = if (scrolled && pace != Pace.NEVER) Pace.READING else pace
            return when {
                untouchedMillis >= p.napMillis -> NAPPING
                untouchedMillis >= p.boredMillis -> BORED
                else -> AWAKE
            }
        }
    }
}
