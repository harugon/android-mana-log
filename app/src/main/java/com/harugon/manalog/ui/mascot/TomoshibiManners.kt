package com.harugon.manalog.ui.mascot

import com.harugon.manalog.domain.logic.Bond

/** 話すとき・返事を待つときの身振りと、ともしびらしいくせ */
internal object Manners {
    /** うーん、と上を見て首をかしげる */
    val PONDER = Act(
        1.5f, emptyList(),
        Ch.LEAN to Keys(0f, 0f, 0.1f, -0.04f, 0.36f, 0.24f, 1f, 0.22f, 1.4f, 0f),
        Ch.TURN to Keys(0f, 0f, 0.36f, 0.16f, 1f, 0.16f, 1.4f, 0f),
        Ch.LOOK_X to Keys(0f, 0f, 0.2f, 0.55f, 1f, 0.5f, 1.25f, 0f),
        Ch.LOOK_Y to Keys(0f, 0f, 0.2f, 0.95f, 1f, 0.9f, 1.25f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.34f, 86f, 0.55f, 78f, 0.8f, 87f, 1.4f, 0f),
        // もう片方の手は下ろし、口は閉じる（元気な表情のときも、考えているように見えるように）
        Ch.ARM_LEFT to Keys(0f, 0f, 0.3f, -52f, 1f, -50f, 1.4f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.2f, -0.8f, 1f, -0.8f, 1.3f, 0f),
        Ch.MOUTH_WIDTH to Keys(0f, 0f, 0.25f, -0.5f, 1f, -0.5f, 1.3f, 0f),
        Ch.MOUTH_SMILE to Keys(0f, 0f, 0.25f, -0.7f, 1f, -0.7f, 1.3f, 0f),
        Ch.TIP to Keys(0f, 0f, 0.5f, 0.3f, 1f, 0.28f, 1.45f, 0f),
    )

    /** 本やカップを持ったまま、ちょっと考える */
    val PONDER_HOLDING = Act(
        1.4f, emptyList(),
        Ch.LEAN to Keys(0f, 0f, 0.35f, 0.14f, 0.95f, 0.13f, 1.35f, 0f),
        Ch.LOOK_X to Keys(0f, 0f, 0.2f, 0.5f, 0.95f, 0.45f, 1.2f, 0f),
        Ch.LOOK_Y to Keys(0f, 0f, 0.2f, 1.5f, 0.95f, 1.45f, 1.25f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.18f, 0.26f, 0.95f, 0.26f, 1.3f, 0f),
        Ch.MOUTH_WIDTH to Keys(0f, 0f, 0.25f, -0.4f, 0.95f, -0.4f, 1.25f, 0f),
        Ch.MOUTH_SMILE to Keys(0f, 0f, 0.25f, -0.5f, 0.95f, -0.5f, 1.25f, 0f),
        keepsHabit = true,
    )

    /** 両手を差し出し、顔をのぞきこんで「どう？」 */
    val ASK = Act(
        2.1f, emptyList(),
        Ch.STRETCH to Keys(0f, 0f, 0.1f, -0.06f, 0.28f, 0.04f, 0.6f, 0f),
        Ch.LEAN to Keys(0f, 0f, 0.1f, -0.05f, 0.4f, 0.2f, 1.5f, 0.17f, 2.05f, 0f),
        Ch.TURN to Keys(0f, 0f, 0.4f, 0.12f, 1.5f, 0.12f, 2.05f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.1f, -8f, 0.32f, 46f, 0.7f, 36f, 1.1f, 44f, 1.5f, 36f, 2.05f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.1f, -8f, 0.32f, 58f, 0.7f, 48f, 1.1f, 56f, 1.5f, 48f, 2.05f, 0f),
        Ch.EYE_SCALE to Keys(0f, 0f, 0.3f, 0.07f, 1.6f, 0.07f, 2.05f, 0f),
        Ch.LOOK_Y to Keys(0f, 0f, 0.3f, 0.3f, 1.5f, 0.3f, 2f, 0f),
    )

    /** 片手をつき上げて、ぴょんと跳ねる */
    val CHEER = Act(
        1.5f, listOf(Hop(0.1f, 0.26f, 12f)),
        Ch.STRETCH to Keys(0f, 0f, 0.07f, -0.12f, 0.18f, 0.06f, 0.36f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.07f, -14f, 0.22f, 112f, 0.7f, 104f, 1.4f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.07f, -10f, 0.24f, 30f, 0.7f, 22f, 1.3f, 0f),
        Ch.LEAN to Keys(0f, 0f, 0.24f, -0.1f, 0.8f, -0.08f, 1.4f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.1f, 0f, 0.2f, -1f, 0.75f, -1f, 0.95f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.18f, 1f, 0.75f, 1f, 1.05f, 0f),
    )

    /** 片手を上げて、うなずきながら話す */
    val TELL = Act(
        1.9f, emptyList(),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.1f, -8f, 0.3f, 74f, 0.6f, 56f, 0.9f, 72f, 1.2f, 58f, 1.8f, 0f),
        Ch.STRETCH to Keys(0f, 0f, 0.1f, -0.04f, 0.28f, 0.03f, 0.55f, -0.025f, 0.85f, 0.015f, 1.1f, -0.015f, 1.5f, 0f),
        Ch.LEAN to Keys(0f, 0f, 0.3f, 0.1f, 1.2f, 0.08f, 1.8f, 0f),
        Ch.TURN to Keys(0f, 0f, 0.3f, 0.1f, 1.2f, 0.1f, 1.8f, 0f),
    )

    /** 返事を待ちながら、体を左右にゆらす */
    private val ROCK = Act(
        2.6f, emptyList(),
        Ch.LEAN to Keys(0f, 0f, 0.5f, 0.12f, 1.1f, -0.12f, 1.7f, 0.1f, 2.4f, 0f),
        Ch.STRETCH to Keys(0f, 0f, 0.25f, 0.015f, 0.5f, -0.015f, 0.8f, 0.015f, 1.1f, -0.015f, 1.4f, 0.015f, 1.7f, -0.01f, 2.3f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.5f, 6f, 1.1f, 18f, 1.7f, 6f, 2.4f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.5f, 18f, 1.1f, 6f, 1.7f, 18f, 2.4f, 0f),
    )

    /** 照れて、目をそらしてから、ちらっとこちらを見る */
    private val SHY = Act(
        2.8f, emptyList(),
        Ch.TURN to Keys(0f, 0f, 0.4f, 0.4f, 1.5f, 0.42f, 2.1f, 0.1f, 2.7f, 0f),
        Ch.LOOK_X to Keys(0f, 0f, 0.3f, 0.8f, 1.4f, 0.8f, 1.6f, -0.5f, 2.2f, -0.4f, 2.6f, 0f),
        Ch.LOOK_Y to Keys(0f, 0f, 0.3f, -0.5f, 1.4f, -0.5f, 1.7f, 0.2f, 2.5f, 0f),
        Ch.LEAN to Keys(0f, 0f, 0.4f, 0.14f, 1.5f, 0.14f, 2.5f, 0f),
        Ch.STRETCH to Keys(0f, 0f, 0.4f, -0.05f, 1.5f, -0.05f, 2f, 0.01f, 2.6f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.4f, 24f, 0.8f, 14f, 1.2f, 24f, 2.5f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.4f, 24f, 0.8f, 32f, 1.2f, 24f, 2.5f, 0f),
        Ch.MOUTH_WIDTH to Keys(0f, 0f, 0.4f, -0.3f, 2.1f, -0.3f, 2.6f, 0f),
    )

    /** 鼻歌をうたう：目を閉じて、拍に合わせてゆれる */
    private val HUM = Act(
        4f, emptyList(),
        Ch.LEAN to Keys(0f, 0f, 0.5f, 0.16f, 1f, -0.16f, 1.5f, 0.16f, 2f, -0.16f, 2.5f, 0.16f, 3f, -0.12f, 3.8f, 0f),
        Ch.STRETCH to Keys(
            0f, 0f, 0.25f, 0.025f, 0.5f, -0.02f, 0.75f, 0.025f, 1f, -0.02f, 1.25f, 0.025f, 1.5f, -0.02f, 1.75f, 0.025f, 2f, -0.02f, 2.25f, 0.025f, 2.5f, -0.02f, 2.75f, 0.02f, 3.1f, 0f,
        ),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.5f, 12f, 1f, 32f, 1.5f, 12f, 2f, 32f, 2.5f, 12f, 3f, 26f, 3.8f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.5f, 32f, 1f, 12f, 1.5f, 32f, 2f, 12f, 2.5f, 32f, 3f, 10f, 3.8f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.2f, 0f, 0.4f, -1f, 3f, -1f, 3.3f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.4f, 1f, 3f, 1f, 3.5f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.5f, 0.3f, 0.75f, 0.1f, 1f, 0.3f, 1.25f, 0.1f, 1.5f, 0.36f, 2f, 0.28f, 2.25f, 0.08f, 2.5f, 0.3f, 3.2f, 0f),
        Ch.MOUTH_WIDTH to Keys(0f, 0f, 0.5f, -0.5f, 2.8f, -0.5f, 3.4f, 0f),
    )

    /** 炎の先をふるふるっとふって、形をととのえ、得意そうにする */
    private val PREEN = Act(
        2.6f, emptyList(),
        Ch.TIP to Keys(0f, 0f, 0.25f, 0.7f, 0.42f, -0.7f, 0.59f, 0.6f, 0.76f, -0.5f, 0.95f, 0.2f, 1.2f, 0f),
        Ch.REACH to Keys(0f, 0f, 0.3f, -0.15f, 0.9f, -0.1f, 1.3f, 0.28f, 2f, 0.22f, 2.5f, 0f),
        Ch.LEAN to Keys(0f, 0f, 0.25f, -0.07f, 0.42f, 0.07f, 0.59f, -0.06f, 0.76f, 0.05f, 1f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.15f, -1f, 0.95f, -1f, 1.1f, 0f, 1.35f, 0f, 1.5f, -1f, 2.1f, -1f, 2.3f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.15f, 0f, 1.2f, 0f, 1.5f, 1f, 2.1f, 1f, 2.5f, 0f),
        Ch.STRETCH to Keys(0f, 0f, 0.2f, -0.05f, 0.95f, -0.03f, 1.4f, 0.05f, 2f, 0.04f, 2.5f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 1f, 0f, 1.45f, 34f, 2f, 32f, 2.5f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 1f, 0f, 1.45f, 34f, 2f, 32f, 2.5f, 0f),
    )

    /** 両手を大きく広げて、飛びつくように出迎える */
    private val WELCOME = Act(
        1.9f, listOf(Hop(0.14f, 0.3f, 20f)),
        Ch.STRETCH to Keys(0f, 0f, 0.1f, -0.15f, 0.24f, 0.08f, 0.46f, -0.02f, 0.7f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.1f, -14f, 0.28f, 90f, 1.1f, 80f, 1.8f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.1f, -14f, 0.28f, 90f, 1.1f, 80f, 1.8f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.14f, 0f, 0.24f, -1f, 1.2f, -1f, 1.4f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.2f, 1f, 1.2f, 1f, 1.6f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.22f, 0.95f, 1.1f, 0.85f, 1.6f, 0f),
        Ch.SPARKLE to Keys(0f, 0f, 0.3f, 1f, 1.2f, 1f, 1.8f, 0f),
    )

    /** 話すための身振り（次のひとことが来たら、途中で切り替えてよい） */
    val ALL = listOf(PONDER, PONDER_HOLDING, ASK, CHEER, TELL)

    val WAITING = listOf(ROCK, Acts.TILT)

    private val NEW = listOf(SHY)
    private val FRIEND = listOf(PREEN, HUM)
    private val PARTNER = listOf(HUM, PREEN, SHY)

    /** ともしびらしいくせ。親しくなるほど、くつろいだところを見せる */
    fun quirks(bond: Bond): List<Act> = when (bond) {
        Bond.NEW -> NEW
        Bond.FRIEND -> FRIEND
        Bond.PARTNER -> PARTNER
    }

    /** 駆け寄ってきたときの、あいさつ */
    fun greeting(bond: Bond): Act = when (bond) {
        Bond.NEW -> Acts.HOP
        Bond.FRIEND -> Acts.WAVE
        Bond.PARTNER -> WELCOME
    }

    /** 続けてすると自然なしぐさ */
    fun next(act: Act): Act? = when (act) {
        Acts.LOOK_AROUND -> Acts.TILT
        Acts.STRETCH -> PREEN
        Acts.SWAY -> HUM
        Acts.WAVE -> SHY
        else -> null
    }
}
