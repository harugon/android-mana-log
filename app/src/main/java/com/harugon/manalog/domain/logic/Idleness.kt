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

    companion object {
        // 端末の画面が自動で消えるまで（多くは30秒〜1分）に見られる長さにする
        const val BORED_MILLIS = 12_000L
        const val NAP_MILLIS = 25_000L

        fun of(untouchedMillis: Long): Idleness = when {
            untouchedMillis >= NAP_MILLIS -> NAPPING
            untouchedMillis >= BORED_MILLIS -> BORED
            else -> AWAKE
        }
    }
}
