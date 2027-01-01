package com.harugon.manalog.ui.mascot

import com.harugon.manalog.domain.logic.MascotHabit

/*
 * ともしびの「過ごし方」（本を読む・ノートを取る・お茶を飲む・うとうとする）と、さわられたときの演技。
 * どちらも、時刻と値の並び（[Keys]）で決めておく。動かす計算は [TomoshibiMotion]。
 */

/** 続けている過ごし方。[tracks] は「ふだん」の姿勢に足す量で、最初と最後の値をそろえてくり返す */
internal class Habit(
    val seconds: Float,
    val prop: TomoshibiProp,
    /** 止まった1枚の絵にするときの時刻 */
    val stillAt: Float,
    /** 合間に自分からするしぐさ */
    val breaks: List<Act>,
    /** 持ち物の動き（[TomoshibiPose.propPhase]） */
    val phase: Keys?,
    vararg val tracks: Pair<Int, Keys>,
) {
    fun addTo(pose: FloatArray, time: Float) {
        for ((channel, keys) in tracks) pose[channel] += keys.at(time)
    }
}

private fun flat(value: Float) = Keys(0f, value, 1f, value)

internal object Habits {
    /** 膝の上の本を読み、読み終わったらページをめくる */
    private val READ = Habit(
        12f, TomoshibiProp.BOOK, stillAt = 0.95f, breaks = listOf(TouchActs.GLANCE, Acts.STRETCH, TouchActs.NOD, TouchActs.GLANCE, Acts.WAVE),
        phase = Keys(0f, 0f, 8.7f, 0f, 9.5f, 1f, 12f, 1f),
        Ch.HOLD to flat(1f),
        Ch.SIT to flat(1f),
        Ch.STRETCH to flat(-0.035f),
        Ch.ARM_LEFT to flat(-88f),
        Ch.ARM_RIGHT to Keys(0f, -88f, 8.55f, -88f, 8.95f, -68f, 9.45f, -93f, 9.9f, -88f, 12f, -88f),
        Ch.EYE to flat(-0.26f),
        Ch.LOOK_X to Keys(
            0f, -0.6f, 1.9f, 0.6f, 2.25f, -0.6f, 4.1f, 0.6f, 4.45f, -0.6f, 6.3f, 0.6f, 6.65f, -0.6f, 8.4f, 0.6f, 9.4f, 0.4f, 9.8f, -0.6f, 11.6f, 0.4f, 12f, -0.6f,
        ),
        Ch.LOOK_Y to flat(-1f),
        Ch.LEAN to Keys(0f, 0f, 3f, 0.035f, 8.5f, 0.02f, 9f, -0.05f, 9.7f, 0f, 12f, 0f),
    )

    /** ノートに書いて、手を止めて考えて、また書く */
    private val WRITE = Habit(
        9f, TomoshibiProp.DESK, stillAt = 4.4f, breaks = listOf(TouchActs.NOD, TouchActs.GLANCE, Acts.STRETCH),
        phase = Keys(0f, 0f, 5.4f, 0.75f, 7.9f, 0.75f, 9f, 1f),
        Ch.HOLD to flat(1f),
        Ch.SIT to flat(1f),
        Ch.STRETCH to flat(-0.02f),
        Ch.ARM_LEFT to flat(-98f),
        Ch.ARM_RIGHT to scribble(rest = -98f, swing = 6f, until = 5.4f, thinking = -112f, again = 7.9f, end = 9f),
        Ch.EYE to Keys(0f, -0.24f, 5.4f, -0.24f, 5.8f, 0.04f, 7.5f, 0.04f, 7.9f, -0.24f, 9f, -0.24f),
        Ch.LOOK_X to Keys(0f, 0f, 1.8f, 0.5f, 2f, 0f, 3.7f, 0.5f, 3.9f, 0f, 5.4f, 0.4f, 5.9f, 0.55f, 7.4f, 0.55f, 7.9f, 0f, 9f, 0f),
        Ch.LOOK_Y to Keys(0f, -1f, 5.4f, -1f, 5.9f, 0.8f, 7.4f, 0.8f, 7.9f, -1f, 9f, -1f),
        Ch.LEAN to Keys(0f, 0.03f, 5.4f, 0.04f, 6f, 0.15f, 7.4f, 0.14f, 8f, 0.03f, 9f, 0.03f),
        Ch.MOUTH_WIDTH to Keys(0f, 0f, 5.4f, 0f, 5.9f, -0.35f, 7.4f, -0.35f, 7.8f, 0f, 9f, 0f),
    )

    /** お茶をひと口飲んで、ほっとする */
    private val TEA = Habit(
        9f, TomoshibiProp.MUG, stillAt = 5.3f, breaks = listOf(Acts.STRETCH, TouchActs.GLANCE, TouchActs.SHOULDERS),
        phase = null,
        Ch.HOLD to flat(1f),
        Ch.SIT to flat(1f),
        Ch.STRETCH to Keys(0f, -0.03f, 1.7f, -0.03f, 3f, 0.01f, 4f, 0.01f, 5.2f, -0.08f, 7f, -0.03f, 9f, -0.03f),
        Ch.ARM_LEFT to Keys(0f, -85f, 1.6f, -85f, 2.5f, -117f, 3.9f, -117f, 4.8f, -85f, 9f, -85f),
        Ch.ARM_RIGHT to Keys(0f, -85f, 1.6f, -85f, 2.5f, -117f, 3.9f, -117f, 4.8f, -85f, 9f, -85f),
        Ch.EYE to Keys(0f, 0f, 1.9f, 0f, 2.5f, -1f, 6f, -1f, 6.35f, 0f, 9f, 0f),
        Ch.SMILE to Keys(0f, 0f, 2f, 0f, 2.7f, 0.8f, 5.9f, 0.9f, 6.4f, 0f, 9f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 4.7f, 0f, 5.1f, 0.34f, 5.7f, 0.24f, 6.3f, 0f, 9f, 0f),
        Ch.MOUTH_WIDTH to Keys(0f, 0f, 4.5f, 0f, 5f, -0.3f, 5.8f, -0.3f, 6.4f, 0f, 9f, 0f),
        Ch.LOOK_Y to flat(-0.3f),
        Ch.LEAN to Keys(0f, 0f, 5.2f, 0f, 6.8f, 0.05f, 8f, -0.03f, 9f, 0f),
    )

    /** こっくりこっくりして、はっと起きる */
    private val DOZE = Habit(
        7.2f, TomoshibiProp.NONE, stillAt = 4.6f, breaks = emptyList(),
        phase = null,
        Ch.SIT to flat(1f),
        Ch.ARM_LEFT to flat(-9f),
        Ch.ARM_RIGHT to flat(-9f),
        Ch.EYE to Keys(0f, -0.1f, 1.2f, -0.62f, 1.7f, -0.45f, 2.8f, -1f, 5.85f, -1f, 6.05f, 0.05f, 6.7f, 0f, 7.2f, -0.1f),
        Ch.SMILE to Keys(0f, 0f, 2.2f, 0f, 2.9f, -1f, 5.8f, -1f, 6f, 0f, 7.2f, 0f),
        Ch.LEAN to Keys(0f, 0f, 2.6f, 0.06f, 3.4f, 0.2f, 3.8f, 0.15f, 4.7f, 0.3f, 5.7f, 0.36f, 5.98f, -0.05f, 6.5f, 0f, 7.2f, 0f),
        Ch.STRETCH to Keys(0f, -0.03f, 4.6f, -0.08f, 5.7f, -0.09f, 5.98f, 0.05f, 6.5f, -0.03f, 7.2f, -0.03f),
        Ch.TIP to Keys(0f, 0.1f, 4f, 0.6f, 5.7f, 0.65f, 6.2f, 0.1f, 7.2f, 0.1f),
        Ch.REACH to Keys(0f, 0f, 4f, -0.28f, 5.7f, -0.3f, 6.1f, 0.1f, 7.2f, 0f),
        Ch.SNOOZE to Keys(0f, 0f, 3f, 0f, 3.7f, 1f, 5.4f, 1f, 5.9f, 0f, 7.2f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 3f, 0f, 3.8f, 0.24f, 5.7f, 0.26f, 5.95f, 0f, 7.2f, 0f),
        Ch.MOUTH_WIDTH to Keys(0f, 0f, 2.6f, 0f, 3.4f, -0.55f, 5.8f, -0.55f, 6.1f, 0f, 7.2f, 0f),
        Ch.MOUTH_SMILE to Keys(0f, 0f, 2.6f, 0f, 3.4f, -1.3f, 5.8f, -1.3f, 6.1f, 0f, 7.2f, 0f),
    )

    /** 片手を上げて、わくわくしながらハイタッチを待つ */
    private val OFFER = Habit(
        1.5f, TomoshibiProp.NONE, stillAt = 0.75f, breaks = emptyList(),
        phase = null,
        Ch.ARM_RIGHT to Keys(0f, 104f, 0.75f, 115f, 1.5f, 104f),
        Ch.ARM_LEFT to flat(14f),
        Ch.LEAN to Keys(0f, -0.07f, 0.75f, -0.11f, 1.5f, -0.07f),
        Ch.STRETCH to Keys(0f, -0.03f, 0.75f, 0.03f, 1.5f, -0.03f),
        Ch.EYE_SCALE to flat(0.07f),
        Ch.MOUTH to flat(0.75f),
        Ch.REACH to flat(0.12f),
        Ch.SPARKLE to flat(1f),
    )

    fun of(habit: MascotHabit): Habit = when (habit) {
        MascotHabit.READ -> READ
        MascotHabit.WRITE -> WRITE
        MascotHabit.TEA -> TEA
        MascotHabit.DOZE -> DOZE
        MascotHabit.OFFER -> OFFER
    }

    /** 鉛筆を細かく動かして書く → 手を止めて考える → また書く */
    private fun scribble(rest: Float, swing: Float, until: Float, thinking: Float, again: Float, end: Float): Keys {
        val keys = ArrayList<Float>()
        fun write(from: Float, to: Float) {
            var t = from + STROKE
            var up = true
            while (t < to - STROKE) {
                keys += t
                keys += rest + if (up) swing else -swing * 0.5f
                up = !up
                t += STROKE
            }
            keys += to
            keys += rest
        }
        keys += 0f
        keys += rest
        write(0f, until)
        keys += until + 0.5f
        keys += thinking
        keys += again - 0.45f
        keys += thinking
        keys += again
        keys += rest
        write(again, end)
        return Keys(*keys.toFloatArray())
    }

    private const val STROKE = 0.17f
}

/** さわられたとき・過ごしている合間の演技 */
internal object TouchActs {
    /** 手もとから顔を上げて、にっこりこちらを見る */
    val GLANCE = Act(
        2f, emptyList(),
        Ch.LOOK_Y to Keys(0f, 0f, 0.25f, 1.1f, 1.5f, 1.1f, 1.9f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.2f, 0.26f, 0.7f, 0.26f, 0.85f, -0.74f, 1.35f, -0.74f, 1.55f, 0.1f, 1.95f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.6f, 0f, 0.85f, 1f, 1.35f, 1f, 1.6f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.4f, 0f, 0.8f, 0.5f, 1.35f, 0.45f, 1.7f, 0f),
        Ch.STRETCH to Keys(0f, 0f, 0.12f, -0.03f, 0.35f, 0.045f, 1.4f, 0.03f, 1.9f, 0f),
        Ch.LEAN to Keys(0f, 0f, 0.4f, 0.08f, 1.4f, 0.07f, 1.9f, 0f),
        keepsHabit = true,
    )

    /** うとうとしていて、はっと気づいてこちらを見る */
    val NOTICE = Act(
        1.4f, emptyList(),
        Ch.STRETCH to Keys(0f, 0f, 0.1f, 0.09f, 0.3f, -0.03f, 0.5f, 0.01f, 0.8f, 0f),
        Ch.EYE_SCALE to Keys(0f, 0f, 0.1f, 0.1f, 0.6f, 0.08f, 1.1f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.12f, 50f, 0.4f, 20f, 0.9f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.12f, 50f, 0.4f, 20f, 0.9f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.12f, 0.45f, 0.5f, 0.3f, 1f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.6f, 0f, 0.8f, 0.7f, 1.1f, 0.7f, 1.35f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.6f, 0f, 0.75f, -1f, 1.05f, -1f, 1.3f, 0f),
    )

    /** ふむふむと、2回うなずく */
    val NOD = Act(
        1.5f, emptyList(),
        Ch.STRETCH to Keys(0f, 0f, 0.2f, -0.06f, 0.45f, 0.02f, 0.7f, -0.055f, 1f, 0.01f, 1.4f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.15f, -0.74f, 0.9f, -0.74f, 1.1f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.15f, 0.8f, 0.9f, 0.8f, 1.2f, 0f),
        keepsHabit = true,
    )

    /** 肩をぐるっと回す */
    val SHOULDERS = Act(
        2.6f, emptyList(),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.35f, 60f, 0.75f, 10f, 1.15f, 62f, 1.55f, 10f, 2f, 50f, 2.5f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.35f, 10f, 0.75f, 60f, 1.15f, 10f, 1.55f, 62f, 2f, 20f, 2.5f, 0f),
        Ch.LEAN to Keys(0f, 0f, 0.35f, 0.12f, 0.75f, -0.12f, 1.15f, 0.12f, 1.55f, -0.12f, 2.1f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.3f, -1f, 2f, -1f, 2.3f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.4f, 0.8f, 2f, 0.8f, 2.4f, 0f),
    )

    /** くすぐったくて、ぴょこぴょこ跳ねる */
    val TICKLE_BOUNCE = Act(
        1.2f, listOf(Hop(0.1f, 0.22f, 9f), Hop(0.4f, 0.22f, 10f), Hop(0.7f, 0.2f, 7f)),
        Ch.STRETCH to Keys(0f, 0f, 0.07f, -0.1f, 0.2f, 0.04f, 0.37f, -0.07f, 0.5f, 0.04f, 0.67f, -0.06f, 0.8f, 0.02f, 1f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.07f, -12f, 0.2f, 74f, 0.36f, 20f, 0.5f, 76f, 0.66f, 20f, 0.8f, 66f, 1.15f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.07f, -12f, 0.2f, 74f, 0.36f, 20f, 0.5f, 76f, 0.66f, 20f, 0.8f, 66f, 1.15f, 0f),
        Ch.TURN to Keys(0f, 0f, 0.2f, 0.3f, 0.5f, -0.3f, 0.8f, 0.18f, 1.1f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.07f, -1f, 0.95f, -1f, 1.1f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.07f, 1f, 0.95f, 1f, 1.15f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.08f, 1f, 0.9f, 0.9f, 1.15f, 0f),
    )

    /** おなかを抱えて、笑いころげる */
    val TICKLE_BELLY = Act(
        1.7f, emptyList(),
        Ch.HOLD to Keys(0f, 0f, 0.2f, 1f, 1.3f, 1f, 1.55f, 0f),
        Ch.SIT to Keys(0f, 0f, 0.2f, 1f, 1.3f, 1f, 1.6f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.2f, -88f, 1.3f, -88f, 1.65f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.2f, -96f, 1.3f, -96f, 1.65f, 0f),
        Ch.STRETCH to Keys(
            0f, 0f, 0.12f, -0.1f, 0.26f, -0.02f, 0.4f, -0.1f, 0.54f, -0.02f, 0.68f, -0.1f, 0.82f, -0.02f, 0.96f, -0.09f, 1.1f, -0.02f, 1.24f, -0.06f, 1.5f, 0f,
        ),
        Ch.LEAN to Keys(0f, 0f, 0.25f, -0.16f, 0.6f, 0.14f, 0.95f, -0.12f, 1.25f, 0.06f, 1.6f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.08f, -1f, 1.4f, -1f, 1.6f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.08f, 1f, 1.4f, 1f, 1.65f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.1f, 1f, 1.3f, 0.95f, 1.65f, 0f),
    )

    val TICKLES = listOf(Acts.TICKLE, TICKLE_BOUNCE, TICKLE_BELLY)

    /** パチン！とハイタッチして、星が飛び散る */
    val HIGH_FIVE = Act(
        1.1f, listOf(Hop(0.08f, 0.26f, 14f)),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.13f, 116f, 0.34f, 118f, 0.62f, 96f, 1.05f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.15f, 40f, 0.5f, 34f, 1.05f, 0f),
        Ch.STRETCH to Keys(0f, 0f, 0.06f, -0.11f, 0.16f, 0.08f, 0.4f, 0f),
        Ch.LEAN to Keys(0f, 0f, 0.14f, 0.16f, 0.4f, 0.1f, 0.95f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.1f, 0f, 0.17f, -1f, 0.8f, -1f, 0.95f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.16f, 1f, 0.8f, 1f, 1.05f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.14f, 1f, 0.7f, 0.85f, 1.05f, 0f),
        Ch.BURST to Keys(0f, 0f, 0.14f, 0f, 0.95f, 1f),
    )

    /** ころころ転がって、もとの向きで止まる */
    val ROLL = Act(
        1.3f, emptyList(),
        Ch.ROLL to Keys(0f, 0f, 0.16f, -12f, 0.98f, 372f, 1.22f, 360f),
        Ch.STRETCH to Keys(0f, 0f, 0.14f, -0.12f, 0.36f, -0.1f, 0.85f, -0.1f, 1.02f, 0.05f, 1.25f, 0f),
        Ch.REACH to Keys(0f, 0f, 0.3f, -0.4f, 0.8f, -0.4f, 1.1f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.3f, 40f, 0.85f, 40f, 1.25f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.3f, 40f, 0.85f, 40f, 1.25f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.16f, -1f, 1.02f, -1f, 1.2f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.16f, 1f, 1.02f, 1f, 1.25f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.2f, 0.9f, 1f, 0.8f, 1.28f, 0f),
        travel = Keys(0f, 0f, 0.14f, 0f, 1.02f, 1f, 1.3f, 1f),
    )

    /** 地面を離れる時刻と、跳んでいる長さ（画面から画面への移動） */
    const val LEAP_AT = 0.12f
    const val LEAP_FLIGHT = 0.46f

    /** 着地して、つぶれた体が戻ったころ */
    const val LANDED = LEAP_AT + LEAP_FLIGHT + 0.03f

    /** 別の場所へ、ぴょーんと跳び移る */
    val LEAP = Act(
        1.1f, listOf(Hop(LEAP_AT, LEAP_FLIGHT, 74f)),
        Ch.STRETCH to Keys(0f, 0f, 0.09f, -0.17f, 0.2f, 0.1f, 0.4f, 0.02f, 0.58f, 0f),
        Ch.LEAN to Keys(0f, 0f, 0.09f, -0.06f, 0.26f, 0.2f, 0.58f, 0.04f, 0.95f, 0f),
        Ch.TURN to Keys(0f, 0f, 0.09f, 0.1f, 0.26f, 0.5f, 0.5f, 0.42f, 0.9f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.09f, -20f, 0.24f, 104f, 0.5f, 88f, 0.62f, 40f, 1.05f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.09f, -20f, 0.24f, 104f, 0.5f, 88f, 0.62f, 40f, 1.05f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.1f, 0f, 0.22f, 0.8f, 0.7f, 0.7f, 1.05f, 0f),
    )

    /** ぽよんと着地して、ばんざい */
    val LAND = Act(
        1.3f, emptyList(),
        Ch.ARM_LEFT to Keys(0f, 40f, 0.12f, 6f, 0.4f, 96f, 0.8f, 88f, 1.25f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 40f, 0.12f, 6f, 0.4f, 96f, 0.8f, 88f, 1.25f, 0f),
        Ch.EYE to Keys(0f, -1f, 0.95f, -1f, 1.15f, 0f),
        Ch.SMILE to Keys(0f, 1f, 0.95f, 1f, 1.25f, 0f),
        Ch.MOUTH to Keys(0f, 0.3f, 0.35f, 0.9f, 0.85f, 0.8f, 1.25f, 0f),
    )

    /** 目を覚まして、大きなあくびとのびをする */
    val WAKE = Act(
        4.4f, emptyList(),
        Ch.SNOOZE to Keys(0f, 1f, 0.6f, 1f, 1.1f, 0f),
        Ch.EYE to Keys(0f, -1f, 1.1f, -1f, 1.45f, -0.5f, 1.7f, -0.85f, 1.95f, -0.45f, 2.3f, -1f, 3.5f, -1f, 3.8f, 0f),
        Ch.SMILE to Keys(0f, -1f, 1.2f, -1f, 2f, 0f, 2.5f, 0.6f, 3.5f, 0.7f, 3.9f, 0f),
        Ch.STRETCH to Keys(0f, -0.08f, 1.2f, -0.08f, 1.6f, -0.03f, 2.2f, -0.12f, 2.75f, 0.1f, 3.25f, 0.115f, 3.5f, -0.07f, 3.75f, 0.02f, 4.1f, 0f),
        Ch.ARM_LEFT to Keys(0f, -12f, 1.9f, -12f, 2.75f, 98f, 3.25f, 104f, 3.55f, -12f, 3.9f, 0f),
        Ch.ARM_RIGHT to Keys(0f, -12f, 1.9f, -12f, 2.85f, 98f, 3.3f, 104f, 3.6f, -12f, 3.95f, 0f),
        Ch.MOUTH to Keys(0f, 0.2f, 1.3f, 0f, 2.1f, 0f, 2.6f, 0.85f, 3.1f, 0.9f, 3.5f, 0f),
        Ch.MOUTH_WIDTH to Keys(0f, -0.55f, 1.3f, -0.4f, 3.2f, -0.35f, 3.6f, 0f),
        Ch.MOUTH_SMILE to Keys(0f, -1.3f, 1.4f, -0.6f, 2.4f, 0f),
        Ch.TIP to Keys(0f, 0.8f, 1.2f, 0.75f, 2f, 0.2f, 2.8f, 0f),
        Ch.REACH to Keys(0f, -0.35f, 1.4f, -0.3f, 2.3f, -0.1f, 3f, 0.22f, 3.6f, 0f),
    )
}
