package com.harugon.manalog.ui.mascot

import com.harugon.manalog.domain.logic.Bond
import com.harugon.manalog.domain.logic.Idleness
import com.harugon.manalog.domain.logic.Manner
import com.harugon.manalog.domain.logic.MascotHabit
import com.harugon.manalog.domain.logic.MascotMood
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * ともしびの「動き」。時刻を進めると姿勢（[TomoshibiPose]）が決まる計算だけを置く（画面にも Android にも依存しない）。
 *
 * - 大きな動きは「演技」（[Act]）として、ため → 動く → 行き過ぎる → 落ち着く の順に決めておく。
 * - 炎の先・小さな炎・腕は、体の動きをばねで追いかけて遅れて揺れる。
 * - 着地の衝撃は体のつぶれになり、弾みながら元に戻る。
 * - 表情や演技が途中で切り替わっても、いまの姿勢と勢いからなめらかにつながる。
 * - どこかへ動くときは、先に目がそちらを向き、体があとからついていく。
 */

/** 動かす値の一覧 */
internal object Ch {
    const val STRETCH = 0
    const val LEAN = 1
    const val TURN = 2
    const val TIP = 3
    const val REACH = 4
    const val LOBE = 5
    const val EYE = 6
    const val SMILE = 7
    const val EYE_SCALE = 8
    const val LOOK_X = 9
    const val LOOK_Y = 10
    const val MOUTH = 11
    const val MOUTH_SMILE = 12
    const val MOUTH_WIDTH = 13
    const val ARM_LEFT = 14
    const val ARM_RIGHT = 15
    const val SPARKLE = 16
    const val SNOOZE = 17
    /** 腕を体の前に回す・座る */
    const val HOLD = 18
    const val SIT = 19
    /** 転がる角度（度） */
    const val ROLL = 20
    /** ハイタッチの星の広がり */
    const val BURST = 21
    const val COUNT = 22
}

/** 描き直す間隔。見た目の動きが速いほど、細かく描く */
internal enum class Tempo(val minNanos: Long) {
    /** 息をしているだけ（約30コマ/秒） */
    REST(30_000_000L),

    /** まばたき・視線・手もとの動き（約60コマ/秒） */
    SMOOTH(15_000_000L),

    /** 跳ぶ・歩く・さわられている（画面の更新ごと。120Hz の画面では120コマ/秒） */
    FULL(0L);

    companion object {
        /** これより遅ければ、30コマ/秒でも1コマに0.5dp ほどしか動かない */
        const val SMOOTH_FROM = 16f
        const val FULL_FROM = 90f

        /** @param speed いちばん速く動いているところの、画面の上での速さ（dp/秒） */
        fun of(speed: Float): Tempo = when {
            speed < SMOOTH_FROM -> REST
            speed < FULL_FROM -> SMOOTH
            else -> FULL
        }
    }
}

/**
 * [to] までに、いちばん大きく動いたところの長さ（ともしびの座標）のめやす。描き直す間隔を決めるために使う。
 * 目や口は小さく目立ちにくいので、体より控えめに数える。
 */
internal fun TomoshibiPose.distanceTo(to: TomoshibiPose): Float {
    fun d(a: Float, b: Float) = abs(a - b)
    val turning = d(turn, to.turn).let { min(it, abs(TWO_PI - it)) }
    val rolling = d(roll, to.roll).let { min(it, abs(360f - it)) }
    val body = d(lift, to.lift) + d(shift, to.shift) + d(stretch, to.stretch) * 150f + d(lean, to.lean) * 60f + turning * 35f +
        (d(tilt, to.tilt) + rolling) * 1.8f + d(far, to.far) * 90f + d(sit, to.sit) * 12f
    val arms = max(d(armLeft, to.armLeft), d(armRight, to.armRight)) * 0.6f + d(hold, to.hold) * 20f
    val flame = max(d(tip, to.tip) * 24f + d(reach, to.reach) * 20f, d(lobe, to.lobe) * 15f)
    val face = max((d(eyeLeft, to.eyeLeft) + d(eyeSmile, to.eyeSmile) + d(mouthOpen, to.mouthOpen)) * 7f, (d(lookX, to.lookX) + d(lookY, to.lookY)) * 5f)
    val things = d(propScale, to.propScale) * 35f + d(propPhase, to.propPhase).let { if (it > 0.5f) 0f else it * 60f } + d(burst, to.burst) * 60f +
        d(stick, to.stick) * 50f + d(stickAngle, to.stickAngle)
    val steps = max(d(footLeft, to.footLeft), d(footRight, to.footRight))
    return maxOf(body, arms, maxOf(flame, face, maxOf(things, steps)))
}

/** 表情ごとの基本の姿勢 */
internal fun moodBase(mood: MascotMood): FloatArray = FloatArray(Ch.COUNT).also { c ->
    c[Ch.STRETCH] = 1f
    c[Ch.EYE] = 1f
    c[Ch.EYE_SCALE] = 1f
    c[Ch.MOUTH_SMILE] = 1f
    c[Ch.MOUTH_WIDTH] = 1f
    c[Ch.ARM_LEFT] = TomoshibiPose.REST_ARM
    c[Ch.ARM_RIGHT] = TomoshibiPose.REST_ARM
    when (mood) {
        MascotMood.IDLE -> Unit
        MascotMood.CHEER -> {
            c[Ch.EYE_SCALE] = 1.06f
            c[Ch.MOUTH] = 0.75f
            c[Ch.REACH] = 0.12f
            c[Ch.ARM_LEFT] = -12f
            c[Ch.ARM_RIGHT] = 42f
            c[Ch.SPARKLE] = 1f
        }
        MascotMood.CELEBRATE -> {
            c[Ch.STRETCH] = 1.02f
            c[Ch.EYE] = 0f
            c[Ch.SMILE] = 1f
            c[Ch.MOUTH] = 1f
            c[Ch.MOUTH_WIDTH] = 1.05f
            c[Ch.REACH] = 0.2f
            c[Ch.ARM_LEFT] = 46f
            c[Ch.ARM_RIGHT] = 46f
            c[Ch.SPARKLE] = 1f
        }
        MascotMood.SLEEPY -> {
            c[Ch.STRETCH] = 0.92f
            c[Ch.EYE] = 0f
            c[Ch.SMILE] = -1f
            c[Ch.MOUTH] = 0.26f
            c[Ch.MOUTH_SMILE] = -0.3f
            c[Ch.MOUTH_WIDTH] = 0.42f
            c[Ch.TIP] = 0.88f
            c[Ch.REACH] = -0.35f
            c[Ch.LOBE] = -0.25f
            c[Ch.ARM_LEFT] = -62f
            c[Ch.ARM_RIGHT] = -62f
            c[Ch.SNOOZE] = 1f
        }
    }
}

/** 手をふっている静止画（ウィジェットの朝のあいさつ） */
fun TomoshibiPose.Companion.waving(level: Int = 4): TomoshibiPose = still(MascotMood.IDLE, level).copy(
    armRight = 55f, lean = -0.13f, eyeLeft = 0f, eyeRight = 0f, eyeSmile = 1f, mouthOpen = 0.75f,
)

/** 止まった1枚の絵（ウィジェット・画像保存・アニメーションを使わない設定） */
fun TomoshibiPose.Companion.still(
    mood: MascotMood,
    level: Int = 4,
    orbit: Float = 0.1f,
    habit: MascotHabit? = null,
    radiance: Float = 0f,
): TomoshibiPose {
    if (habit == null) return poseOf(moodBase(mood), level).copy(orbit = orbit, radiance = radiance)
    val h = Habits.of(habit)
    val c = moodBase(MascotMood.IDLE)
    h.addTo(c, h.stillAt)
    return poseOf(c, level).copy(
        orbit = orbit, radiance = radiance,
        prop = h.prop, propScale = if (h.prop == TomoshibiProp.NONE) 0f else 1f, propPhase = h.phase?.at(h.stillAt) ?: 0f,
    )
}

private fun poseOf(c: FloatArray, level: Int) = TomoshibiPose(
    level = level,
    stretch = c[Ch.STRETCH],
    lean = c[Ch.LEAN],
    tip = bend(c[Ch.TIP]),
    reach = c[Ch.REACH],
    lobe = c[Ch.LOBE],
    turn = c[Ch.TURN],
    eyeLeft = c[Ch.EYE],
    eyeRight = c[Ch.EYE],
    eyeSmile = c[Ch.SMILE],
    eyeScale = c[Ch.EYE_SCALE],
    lookX = c[Ch.LOOK_X],
    lookY = c[Ch.LOOK_Y],
    mouthOpen = c[Ch.MOUTH],
    mouthSmile = c[Ch.MOUTH_SMILE],
    mouthWidth = c[Ch.MOUTH_WIDTH],
    armLeft = c[Ch.ARM_LEFT],
    armRight = c[Ch.ARM_RIGHT],
    sparkle = c[Ch.SPARKLE],
    snooze = c[Ch.SNOOZE],
    hold = c[Ch.HOLD],
    sit = c[Ch.SIT],
    roll = c[Ch.ROLL],
    burst = c[Ch.BURST],
)

/** 腕は棒ほど傾けず、横へ上げる（下ろしたままの腕と見分けがつくように） */
private const val POINTING_ARM = 0.15f

/** [x]・[y] のほうを指す棒の角度（度。0=真横、上が正） */
internal fun pointAngle(x: Float, y: Float): Float = (atan2(y, abs(x)) * 180f / PI.toFloat()).coerceIn(-62f, 62f)

/** 止まった絵で、[x]・[y] のほうを指さす */
internal fun TomoshibiPose.pointing(x: Float, y: Float): TomoshibiPose {
    val arm = pointAngle(x, y) * POINTING_ARM
    return copy(
        armLeft = if (x < 0f) arm else armLeft,
        armRight = if (x < 0f) armRight else arm,
        stick = if (x < 0f) -1f else 1f,
        stickAngle = pointAngle(x, y),
        lean = lean + sign(x) * 0.12f,
        lookX = sign(x) * 0.7f,
        lookY = if (y < 0f) -0.6f else 0.6f,
    )
}

/** 炎の先の曲がりすぎを、急に止めずにおさえる */
private fun bend(a: Float): Float = a / sqrt(1f + a * a / 1.7f)

/** 時刻と値の並びを、途中で速さが急に変わらないようにつなぐ（単調な3次エルミート補間。両端は止まる） */
internal class Keys(vararg keys: Float) {
    private val n = keys.size / 2
    private val t = FloatArray(n) { keys[2 * it] }
    private val v = FloatArray(n) { keys[2 * it + 1] }
    private val m = FloatArray(n)

    init {
        for (i in 1 until n - 1) {
            val h0 = t[i] - t[i - 1]
            val h1 = t[i + 1] - t[i]
            val d0 = (v[i] - v[i - 1]) / h0
            val d1 = (v[i + 1] - v[i]) / h1
            // 山と谷では止まり、途中では前後の速さの調和平均にする
            m[i] = if (d0 * d1 <= 0f) 0f else 3 * (h0 + h1) / ((2 * h1 + h0) / d0 + (h1 + 2 * h0) / d1)
        }
    }

    fun at(time: Float): Float {
        if (time <= t[0]) return v[0]
        if (time >= t[n - 1]) return v[n - 1]
        var i = 0
        while (time > t[i + 1]) i++
        val h = t[i + 1] - t[i]
        val s = (time - t[i]) / h
        val s2 = s * s
        val s3 = s2 * s
        return (2 * s3 - 3 * s2 + 1) * v[i] + (s3 - 2 * s2 + s) * h * m[i] + (3 * s2 - 2 * s3) * v[i + 1] + (s3 - s2) * h * m[i + 1]
    }
}

/** ばね。[hz] は揺れの速さ、[damping] は1で行き過ぎず止まる */
internal class Spring(var value: Float, hz: Float, damping: Float) {
    var velocity = 0f
    private val k = (2 * PI.toFloat() * hz).let { it * it }
    private val c = 2 * damping * 2 * PI.toFloat() * hz

    fun step(target: Float, dt: Float) {
        velocity += ((target - value) * k - c * velocity) * dt
        value += velocity * dt
    }
}

/** 跳ねる：[at] 秒から [seconds] 秒間、[height] の高さまで（放物線） */
internal class Hop(val at: Float, val seconds: Float, val height: Float)

/**
 * 演技。[tracks] は基本の姿勢に足す量
 * @param keepsHabit 本やお茶を持ったまま演じる（false のときは、いったん片づける）
 * @param travel 横へ動く演技の進み具合（0..1）
 */
internal class Act(
    val seconds: Float,
    val hops: List<Hop>,
    vararg val tracks: Pair<Int, Keys>,
    val keepsHabit: Boolean = false,
    val travel: Keys? = null,
) {
    fun lift(t: Float): Float {
        for (h in hops) {
            val u = (t - h.at) / h.seconds
            if (u > 0f && u < 1f) return 4 * h.height * u * (1 - u)
        }
        return 0f
    }
}

internal object Acts {
    /** タップされて、ぽよんと跳ねる */
    val POKE = Act(
        0.75f, listOf(Hop(0.13f, 0.27f, 13f)),
        Ch.STRETCH to Keys(0f, 0f, 0.07f, -0.17f, 0.17f, 0.08f, 0.32f, 0f),
        Ch.LEAN to Keys(0f, 0f, 0.1f, 0.05f, 0.27f, 0.16f, 0.55f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.09f, -14f, 0.25f, 70f, 0.7f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.09f, -14f, 0.25f, 70f, 0.7f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.05f, 0.12f, 0.12f, -1f, 0.52f, -1f, 0.66f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.1f, 1f, 0.55f, 1f, 0.72f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.12f, 0.8f, 0.5f, 0.7f, 0.75f, 0f),
    )

    /** くすぐったがって、身をよじる */
    val TICKLE = Act(
        1.1f, listOf(Hop(0.34f, 0.16f, 5f), Hop(0.62f, 0.14f, 3f)),
        Ch.STRETCH to Keys(0f, 0f, 0.07f, -0.1f, 0.2f, 0.03f, 0.34f, -0.07f, 0.48f, 0.03f, 0.62f, -0.05f, 0.8f, 0f),
        Ch.LEAN to Keys(0f, 0f, 0.1f, 0.26f, 0.24f, -0.24f, 0.38f, 0.2f, 0.52f, -0.17f, 0.67f, 0.11f, 0.84f, -0.05f, 1.05f, 0f),
        Ch.TURN to Keys(0f, 0f, 0.1f, 0.24f, 0.24f, -0.24f, 0.38f, 0.2f, 0.52f, -0.18f, 0.67f, 0.1f, 0.9f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.1f, 62f, 0.24f, 10f, 0.38f, 58f, 0.52f, 10f, 0.68f, 40f, 1.05f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.1f, 10f, 0.24f, 62f, 0.38f, 10f, 0.52f, 56f, 0.68f, 8f, 1.05f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.07f, -1f, 0.9f, -1f, 1.05f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.07f, 1f, 0.9f, 1f, 1.1f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.08f, 1f, 0.85f, 0.9f, 1.1f, 0f),
    )

    /** しゃがんでから高く跳び、くるっと一回転して着地する */
    val CELEBRATE = Act(
        1.9f, listOf(Hop(0.24f, 0.64f, 60f), Hop(1.06f, 0.3f, 13f)),
        Ch.STRETCH to Keys(0f, 0f, 0.16f, -0.24f, 0.3f, 0.06f, 0.55f, 0f, 0.98f, 0f, 1.04f, -0.04f, 1.14f, 0f),
        Ch.TURN to Keys(0f, 0f, 0.18f, -0.3f, 0.8f, TWO_PI, 1.9f, TWO_PI),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.16f, -45f, 0.34f, 105f, 0.8f, 105f, 0.95f, 60f, 1.2f, 100f, 1.45f, 85f, 1.9f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.16f, -45f, 0.34f, 105f, 0.8f, 105f, 0.95f, 60f, 1.2f, 100f, 1.45f, 85f, 1.9f, 0f),
        Ch.REACH to Keys(0f, 0f, 0.16f, -0.25f, 0.4f, 0.25f, 0.9f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.12f, -1f, 1.6f, -1f, 1.8f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.12f, 1f, 1.6f, 1f, 1.85f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.14f, 0.1f, 0.3f, 1f, 1.5f, 1f, 1.9f, 0f),
        Ch.SPARKLE to Keys(0f, 0f, 0.4f, 1f, 1.5f, 1f, 1.9f, 0f),
    )

    /** 手をふる */
    val WAVE = Act(
        1.9f, emptyList(),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.16f, -14f, 0.42f, 104f, 0.62f, 70f, 0.82f, 106f, 1.02f, 70f, 1.22f, 104f, 1.45f, 84f, 1.9f, 0f),
        Ch.LEAN to Keys(0f, 0f, 0.16f, 0.05f, 0.5f, -0.13f, 1.3f, -0.12f, 1.8f, 0f),
        Ch.STRETCH to Keys(0f, 0f, 0.16f, -0.04f, 0.42f, 0.03f, 0.8f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.4f, 0f, 0.52f, -1f, 1.25f, -1f, 1.4f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.35f, 0f, 0.5f, 1f, 1.25f, 1f, 1.5f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.2f, 0f, 0.45f, 0.75f, 1.3f, 0.7f, 1.7f, 0f),
    )

    /** のびをする */
    val STRETCH = Act(
        2.4f, emptyList(),
        Ch.STRETCH to Keys(0f, 0f, 0.32f, -0.09f, 0.85f, 0.1f, 1.45f, 0.115f, 1.68f, -0.07f, 1.88f, 0.025f, 2.1f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.3f, -10f, 0.85f, 98f, 1.45f, 104f, 1.72f, -12f, 2f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.3f, -10f, 0.92f, 98f, 1.5f, 104f, 1.76f, -12f, 2.05f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.3f, 0f, 0.55f, -1f, 1.62f, -1f, 1.85f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.4f, 0.6f, 1.6f, 0.6f, 1.9f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.4f, 0f, 0.8f, 0.7f, 1.4f, 0.75f, 1.7f, 0f),
        Ch.MOUTH_WIDTH to Keys(0f, 0f, 0.7f, -0.35f, 1.4f, -0.35f, 1.8f, 0f),
        Ch.REACH to Keys(0f, 0f, 0.3f, -0.1f, 1.1f, 0.22f, 1.5f, 0.2f, 1.8f, 0f),
    )

    /** 左右に体をゆらす */
    val SWAY = Act(
        2.9f, emptyList(),
        Ch.LEAN to Keys(0f, 0f, 0.4f, 0.27f, 0.95f, -0.27f, 1.5f, 0.27f, 2.05f, -0.2f, 2.8f, 0f),
        Ch.STRETCH to Keys(0f, 0f, 0.4f, -0.03f, 0.68f, 0.02f, 0.95f, -0.03f, 1.22f, 0.02f, 1.5f, -0.03f, 1.77f, 0.02f, 2.05f, -0.02f, 2.5f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.4f, 8f, 0.95f, 44f, 1.5f, 8f, 2.05f, 40f, 2.8f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.4f, 44f, 0.95f, 8f, 1.5f, 44f, 2.05f, 8f, 2.8f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.15f, 0f, 0.3f, -1f, 2.2f, -1f, 2.4f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.3f, 1f, 2.2f, 1f, 2.5f, 0f),
    )

    /** きょろきょろする */
    val LOOK_AROUND = Act(
        2.7f, emptyList(),
        Ch.LOOK_X to Keys(0f, 0f, 0.14f, -0.9f, 0.95f, -0.9f, 1.15f, 0.9f, 2f, 0.9f, 2.25f, 0f),
        Ch.TURN to Keys(0f, 0f, 0.08f, 0f, 0.4f, -0.42f, 1f, -0.4f, 1.45f, 0.42f, 2.05f, 0.4f, 2.6f, 0f),
        Ch.LEAN to Keys(0f, 0f, 0.4f, -0.08f, 1f, -0.08f, 1.45f, 0.08f, 2.05f, 0.08f, 2.6f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.95f, 0f, 1.03f, -0.95f, 1.18f, 0f),
        Ch.STRETCH to Keys(0f, 0f, 0.3f, 0.025f, 1f, 0.02f, 1.15f, -0.02f, 1.45f, 0.025f, 2.1f, 0.02f, 2.6f, 0f),
    )

    /** 首をかしげる */
    val TILT = Act(
        1.9f, emptyList(),
        Ch.LEAN to Keys(0f, 0f, 0.1f, -0.04f, 0.42f, 0.34f, 1.2f, 0.31f, 1.75f, 0f),
        Ch.TURN to Keys(0f, 0f, 0.42f, 0.18f, 1.2f, 0.18f, 1.75f, 0f),
        Ch.LOOK_Y to Keys(0f, 0f, 0.3f, 0.5f, 1.2f, 0.5f, 1.6f, 0f),
        Ch.EYE_SCALE to Keys(0f, 0f, 0.35f, 0.07f, 1.2f, 0.07f, 1.7f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.45f, 34f, 1.2f, 32f, 1.75f, 0f),
    )

    /** 小さく2回跳ねる */
    val HOP = Act(
        1.35f, listOf(Hop(0.17f, 0.25f, 11f), Hop(0.56f, 0.24f, 10f)),
        Ch.STRETCH to Keys(0f, 0f, 0.1f, -0.11f, 0.2f, 0.04f, 0.42f, 0f, 0.5f, -0.05f, 0.6f, 0.03f, 0.8f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.1f, -10f, 0.28f, 62f, 0.46f, 24f, 0.66f, 62f, 0.9f, 30f, 1.3f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.1f, -10f, 0.28f, 62f, 0.46f, 24f, 0.66f, 62f, 0.9f, 30f, 1.3f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.1f, 0f, 0.2f, -1f, 0.95f, -1f, 1.1f, 0f),
        Ch.SMILE to Keys(0f, 0f, 0.18f, 1f, 0.95f, 1f, 1.2f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.2f, 0.6f, 0.95f, 0.55f, 1.3f, 0f),
    )

    /** 腕をふって応援する */
    val PUMP = Act(
        1.7f, listOf(Hop(0.26f, 0.2f, 6f), Hop(0.68f, 0.2f, 6f), Hop(1.1f, 0.2f, 7f)),
        Ch.STRETCH to Keys(0f, 0f, 0.2f, -0.08f, 0.34f, 0.03f, 0.6f, -0.06f, 0.76f, 0.03f, 1.02f, -0.06f, 1.18f, 0.03f, 1.4f, 0f),
        Ch.ARM_LEFT to Keys(0f, 0f, 0.2f, -20f, 0.36f, 66f, 0.6f, 0f, 0.78f, 66f, 1.02f, 0f, 1.2f, 68f, 1.7f, 0f),
        Ch.ARM_RIGHT to Keys(0f, 0f, 0.2f, -62f, 0.36f, 14f, 0.6f, -50f, 0.78f, 14f, 1.02f, -50f, 1.2f, 16f, 1.7f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 0.3f, 0.25f, 1.3f, 0.25f, 1.6f, 0f),
    )

    /** 深い寝息 */
    val SIGH = Act(
        3.6f, emptyList(),
        Ch.STRETCH to Keys(0f, 0f, 1.3f, 0.05f, 1.7f, 0.05f, 2.7f, -0.03f, 3.5f, 0f),
        Ch.MOUTH to Keys(0f, 0f, 1.2f, 0.16f, 1.8f, 0.18f, 2.8f, -0.12f, 3.5f, 0f),
        Ch.TIP to Keys(0f, 0f, 1.4f, -0.28f, 1.8f, -0.26f, 2.6f, 0.1f, 3.4f, 0f),
    )

    /** うっすら目を開けて、また眠る（夜にタップされたときも） */
    val DROWSY = Act(
        2.8f, emptyList(),
        Ch.STRETCH to Keys(0f, 0f, 0.09f, -0.07f, 0.26f, 0.05f, 0.5f, 0.03f, 1.5f, 0.02f, 2.6f, 0f),
        Ch.EYE to Keys(0f, 0f, 0.15f, 0f, 0.4f, 0.46f, 1f, 0.4f, 1.3f, 0.16f, 1.6f, 0.3f, 2.3f, 0f),
        Ch.SMILE to Keys(0f, 0f, 1.6f, 0f, 2.3f, 0f),
        Ch.TIP to Keys(0f, 0f, 0.3f, -0.4f, 1.2f, -0.3f, 2.6f, 0f),
        Ch.LOOK_X to Keys(0f, 0f, 0.5f, 0.3f, 1.3f, 0.3f, 2.2f, 0f),
    )

    val IDLE = listOf(WAVE, LOOK_AROUND, STRETCH, SWAY, TILT, HOP)
    val BORED = listOf(LOOK_AROUND, STRETCH, TILT)
    val CHEER = listOf(PUMP, HOP, WAVE, SWAY, PUMP)
    val PARTY = listOf(HOP, SWAY, PUMP)
    val SLEEP = listOf(SIGH, DROWSY, SIGH)
}

private const val TWO_PI = (2 * PI).toFloat()

/**
 * ともしびの動きを進める。[advance] に経過時間を渡すと [pose] が変わる。
 *
 * - [calm] のときは、息をする・まばたきする・[habit] を続けるだけにして、自分からは動かない（集中しているときなど）。
 * - [habit] を決めると、本を読む・お茶を飲むなどの過ごし方をくり返す。さわられたり、ほかの演技をしたりしているあいだは
 *   持ち物を片づけて、終わるとまた続きを始める。
 * - さわられたとき：[press]・[grab]・[pet]・[flick]・[highFive]。眠っているときは、起こしてしまわず寝ぼけて応える。
 */
class TomoshibiMotion(mood: MascotMood, seed: Int = 0) {
    var mood: MascotMood = mood
        set(value) {
            if (value == field) return
            switch {
                field = value
                base = moodBase(value)
            }
            nextActAt = time + 1.2f + random.nextFloat() * 2f
        }

    /** 続ける過ごし方（null=ふだんどおり）。うとうとしているあいだは、読むと DOZE になる */
    var habit: MascotHabit?
        get() = doing
        set(value) {
            plan = value
            settleDoing()
        }
    private var plan: MascotHabit? = null
    private var doing: MascotHabit? = null

    /** しばらくさわられていないと、まわりを眺め、やがてうとうとする。さわられると、はっと気づいて続きに戻る */
    var idleness: Idleness = Idleness.AWAKE
        set(value) {
            if (value == field) return
            val napped = field == Idleness.NAPPING && doing == MascotHabit.DOZE && plan != MascotHabit.DOZE
            field = value
            settleDoing()
            if (value == Idleness.BORED) nextActAt = min(nextActAt, time + 1f)
            if (napped && !asleep && !touched && act == null) play(TouchActs.NOTICE)
        }

    private fun settleDoing() {
        val next = when {
            waiting && !calm -> null
            idleness == Idleness.NAPPING && !calm -> MascotHabit.DOZE
            else -> plan
        }
        if (next == doing) return
        switch {
            doing = next
            habitTime = 0f
        }
        nextActAt = max(nextActAt, time + 4f)
    }

    /**
     * 返事を待っている。していたことの手を止め、一歩近づいて、こちらと返事のボタン（[answerAt]）を見くらべる。
     * 待ち終えると、もとの過ごし方に戻る
     */
    var waiting = false
        set(value) {
            if (value == field) return
            field = value
            settleDoing()
            // 戻ったら、しばらくは落ち着いて続きをする
            nextActAt = time + if (value) 2.2f else 8f
        }

    /** 親しさ。しぐさの選び方が変わる */
    var bond = Bond.FRIEND

    var level = 4
    var calm = false
        set(value) {
            field = value
            settleDoing()
        }

    /** 歩く速さと向き（-1=左, 1=右, 0=止まっている）。画面の中での位置は、呼び出し側が動かす */
    var walk = 0f

    /** 視線を向けたい方向（-1..1） */
    var look = 0f

    /** 今日のがんばりで増える炎の輝き（0..1） */
    var radiance = 0f

    /** 自分で歩き回る範囲（ともしびの座標。0=その場にいる） */
    var roam = 0f

    /** 転がったり運ばれたりできる範囲（ともしびの座標）：左・右・上 */
    var roomLeft = 40f
    var roomRight = 40f
    var roomTop = 60f

    /** 落ちて地面についた回数（着地の手ごたえを鳴らすために数える） */
    var landings = 0
        private set

    /** 最後に地面についたのが、離されて落ちたとき（そのあとの小さな弾みではない）か */
    var firstLanding = false
        private set

    /** 1度でも時間を進めたか */
    var started = false
        private set

    var pose = TomoshibiPose.still(mood, level)
        private set

    /** 見た目の動きの速さ（ともしびの座標で1秒あたり）。速い動きが終わっても、すこしのあいだ余韻を残す */
    var haste = 0f
        private set

    /** 指に応えるときなど、次のコマを待たせない */
    private fun hurry() {
        haste = max(haste, HURRY)
    }

    /** 持ち上げられている・落ちている・押されている・なでられている */
    val touched: Boolean get() = held || falling || pressed || time < petUntil || abs(squish.value) > 0.01f

    val asleep: Boolean get() = mood == MascotMood.SLEEPY
    private val walking: Boolean get() = abs(walk) > 0.05f || abs(stride.value) > 0.02f || abs(auto.value) > 0.02f

    private val random = Random(seed)
    private var base = moodBase(mood)
    private val idleBase = moodBase(MascotMood.IDLE)
    private var time = 0f

    private var act: Act? = null
    private var actTime = 0f
    private var mirror = 1f
    private var lastIdle: Act? = null
    private var nextActAt = 2.5f + random.nextFloat() * 3f
    private var pokes = 0
    private var lastTickle: Act? = null

    /** 奥から駆けてきている・目を覚ます途中・跳んでいる途中（話しかけるのは、終わってから） */
    val busy: Boolean
        get() = coming > 0f || act === TouchActs.LEAP && actTime < TouchActs.LANDED || act === TouchActs.WAKE && actTime < 3.6f

    // 過ごし方と持ち物。持ち物は、いったん小さくなってから持ち替える
    private var habitOn = false
    private var habitTime = 0f
    private var prop = TomoshibiProp.NONE
    private var propGoal = 0f
    private var propPhase = 0f
    private val propSize = Spring(0f, 3.4f, 0.62f)

    // 表情・演技が切り替わったときの差。いまの姿勢から始めて、すぐに消えていく
    private val carry = Array(Ch.COUNT) { Spring(0f, 2.6f, 1f) }
    private val liftCarry = Spring(0f, 3f, 1f)

    private var breathPhase = 0f
    private var flicker = random.nextFloat() * 40f
    private var blinkAt = 1f + random.nextFloat() * 2f
    private var blinkAgain = false
    private var gaze = 0f
    private var gazeY = 0f
    private var gazeAt = 2f + random.nextFloat() * 2f

    // これから動く先など、しばらく見ている方向
    private var glanceX = 0f
    private var glanceY = 0f
    private var glanceUntil = -1f
    private var talkUntil = -1f
    private var talkFrom = 0f

    private val gazeX = Spring(0f, 4.5f, 1f)
    private val gazeV = Spring(0f, 4.5f, 1f)
    private val head = Spring(0f, 1.6f, 1f)
    private val stride = Spring(0f, 1.8f, 1f)
    private var steps = 0f

    /** 歩く速さに遅れてついてくる値。差が、歩き出しの前のめりと、止まるときの反動になる */
    private val momentum = Spring(0f, 0.9f, 1f)

    // 見つめる先（指の位置）
    private var watching = false
    private var watchX = 0f
    private var watchY = 0f
    private val attention = Spring(0f, 2.6f, 1f)

    // 指さしているもの
    private var pointing = false
    private var pointX = 0f
    private var pointY = 0f
    private val showing = Spring(0f, 2.2f, 1f)

    // 返事を待つ：近づいた度合いと、返事のボタンのある向き
    private val near = Spring(0f, 1.1f, 1f)
    private var answerX = 0.6f
    private var answerY = -0.8f

    /** 気づいて、ぴくっとする */
    private val perk = Spring(0f, 2.8f, 0.5f)
    private var watchedAt = -100f

    /** 続けてするつもりのしぐさ */
    private var upNext: Act? = null

    // いる場所：x はいつもの場所からの横のずれ、height は持ち上げられた高さ
    private val x = Spring(0f, 4.6f, 0.72f)
    private val height = Spring(0f, 4.6f, 0.72f)
    private var goal = 0f
    private var goAt = 0f
    private val auto = Spring(0f, 1.8f, 1f)
    private var rollFrom = 0f
    private var rollTo = 0f

    // さわられたとき
    private var pressed = false
    private var held = false
    private var falling = false
    private var bounced = false
    private var grabX = 0f
    private var grabH = 0f
    private var kick = 0f
    private val dangle = Spring(0f, 3f, 1f)
    private val swing = Spring(0f, 1.5f, 0.28f)
    private val squish = Spring(0f, 3.1f, 0.34f)
    private var petUntil = -1f
    private var petFrom = -1f
    private var petSide = 0f
    private val petting = Spring(0f, 2.4f, 1f)
    private val nestle = Spring(0f, 1.8f, 0.8f)
    private val love = Spring(0f, 1.3f, 1f)

    /** 奥から駆けてくる残り（1=奥、0=着いた） */
    private var coming = 0f
    private val bright = Spring(0f, 0.7f, 1f)

    // 遅れてついてくるところ
    private val tip = Spring(base[Ch.TIP], 2.3f, 0.36f)
    private val reach = Spring(base[Ch.REACH], 2.9f, 0.34f)
    private val lobe = Spring(base[Ch.LOBE], 3.3f, 0.3f)
    private val armLeft = Spring(base[Ch.ARM_LEFT], 4.6f, 0.5f)
    private val armRight = Spring(base[Ch.ARM_RIGHT], 4.2f, 0.5f)
    private val wobble = Spring(0f, 3.4f, 0.24f)
    private val speed = Spring(0f, 7f, 1f)
    private var lastLift = 0f
    private var lastX = 0f
    private var lastTurn = 0f

    /** タップされた */
    fun poke() {
        pokes++
        play(if (asleep) Acts.DROWSY else Acts.POKE, if (pokes % 2 == 0) -1f else 1f)
    }

    /** 続けてタップされて、くすぐったい。同じ反応は続けない */
    fun tickle() {
        pokes++
        val next = if (asleep) Acts.DROWSY else TouchActs.TICKLES.filter { it !== lastTickle }.let { it[random.nextInt(it.size)] }
        lastTickle = next
        play(next, if (pokes % 2 == 0) -1f else 1f)
    }

    /** お祝い */
    fun celebrate() = play(Acts.CELEBRATE, 1f)

    /** 眠っている姿から始めて、目を覚まし、のびをする（朝いちばんに会ったとき） */
    fun wake() {
        if (asleep) return
        play(TouchActs.WAKE)
        carry.forEach {
            it.value = 0f
            it.velocity = 0f
        }
        val from = target(0f)
        tip.value = from[Ch.TIP]
        reach.value = from[Ch.REACH]
        armLeft.value = from[Ch.ARM_LEFT]
        armRight.value = from[Ch.ARM_RIGHT]
    }

    /** [side]（-1=左、1=右）の手でハイタッチする */
    fun highFive(side: Float) = play(if (asleep) Acts.DROWSY else TouchActs.HIGH_FIVE, if (side < 0) -1f else 1f)

    /** [direction]（-1=左、1=右）へ転がる。落ち着いたら、歩いて元の場所へ戻る */
    fun flick(direction: Float) {
        if (held || falling) return
        petUntil = -1f
        val side = if (direction < 0) -1f else 1f
        if (asleep) return play(Acts.DROWSY, side)
        rollFrom = x.value
        rollTo = (x.value + side * ROLL_DISTANCE).coerceIn(-roomLeft, roomRight)
        play(TouchActs.ROLL, side)
        goBackAfter(TouchActs.ROLL.seconds + 0.7f)
    }

    /** 奥から駆けてくる */
    fun arrive() {
        if (asleep) return
        coming = 1f
        nextActAt = time + ARRIVE_SECONDS + 0.1f
        lastIdle = null
    }

    /**
     * [toX]（負=左、正=右）・[toY]（正=上）のほうへ跳び移る。先に行き先を見てから跳ぶ。
     * 横への移動そのものは、呼び出し側が描く位置で表す
     * @param midair すでに跳んでいる途中なら true（しゃがみ直さず、空中で向きを変える）
     */
    fun leap(toX: Float, toY: Float = 0f, midair: Boolean = false) {
        play(TouchActs.LEAP, if (toX < 0) -1f else 1f, from = if (midair) TouchActs.LEAP_AT else 0f)
        glance(toX, toY, TouchActs.LEAP_AT + TouchActs.LEAP_FLIGHT)
    }

    /** [x]・[y]（右・上が正。長さは問わない）のほうを、[seconds] 秒のあいだ見る */
    fun glance(x: Float, y: Float, seconds: Float) {
        val far = sqrt(x * x + y * y)
        if (asleep || far < 1e-4f) return
        glanceX = x / far
        glanceY = y / far
        glanceUntil = time + seconds
    }

    /** [x]・[y]（右・上が正。長さは問わない）にあるものを指さして、ときどきこちらを見ながら説明する */
    fun point(x: Float, y: Float) {
        val far = sqrt(x * x + y * y)
        if (far < 1e-4f) return
        pointing = true
        pointX = x / far
        pointY = y / far
    }

    fun unpoint() {
        pointing = false
    }

    /** [other] のいまの姿勢を引き継ぐ。別の画面のともしびが、同じ一匹に見えるようにする */
    internal fun adopt(other: TomoshibiMotion) {
        if (!other.started) return
        val to = target(0f)
        for (i in 0 until Ch.COUNT) {
            var d = other.now[i] - to[i]
            if (i == Ch.BURST) continue
            if (i == Ch.TURN) d -= TWO_PI * round(d / TWO_PI)
            if (i == Ch.ROLL) d -= 360f * round(d / 360f)
            carry[i].value = d
            carry[i].velocity = 0f
        }
        liftCarry.value = other.lift
        liftCarry.velocity = other.rising
        lastLift = other.lift
        for ((mine, theirs) in listOf(
            tip to other.tip, reach to other.reach, lobe to other.lobe, armLeft to other.armLeft, armRight to other.armRight, bright to other.bright, propSize to other.propSize,
        )) {
            mine.value = theirs.value
            mine.velocity = theirs.velocity
        }
        prop = other.prop
        propPhase = other.propPhase
        // 指し棒は、持ったまま跳んでいく
        showing.value = other.showing.value
        showing.velocity = other.showing.velocity
        if (!pointing) {
            pointX = other.pointX
            pointY = other.pointY
        }
        near.value = other.near.value
        near.velocity = other.near.velocity
        // 同じことをしているなら、続きから（本のページやお茶の途中もつながる）
        if (doing == other.doing) habitTime = other.habitTime
        lastTurn = other.lastTurn
        lastX = other.lastX
        breathPhase = other.breathPhase
        flicker = other.flicker
        started = true
        advance(0.001f)
    }

    /** 押さえられて、ぷにっとつぶれる */
    fun press() {
        hurry()
        pressed = true
        hush()
    }

    fun unpress() {
        pressed = false
    }

    /** つまんで持ち上げる。[px]・[ph] は指の位置（足もとの元の場所を原点とし、右・上が正） */
    fun grab(px: Float, ph: Float) {
        hurry()
        pressed = false
        height.value += (act?.lift(actTime) ?: 0f) + liftCarry.value.coerceAtLeast(0f)
        liftCarry.value = 0f
        liftCarry.velocity = 0f
        switch {
            act = null
            held = true
            falling = false
        }
        kick = 1f
        grabX = px - x.value
        grabH = ph - height.value
        drag(px, ph)
    }

    /** 持ち上げたまま動かす */
    fun drag(px: Float, ph: Float) {
        if (!held) return
        val toX = within(px - grabX, -roomLeft, roomRight)
        val toH = within(ph - grabH, 0f, roomTop)
        kick = min(1f, kick + (abs(toX - dragX) + abs(toH - dragH)) * 0.012f)
        dragX = toX
        dragH = toH
    }

    private var dragX = 0f
    private var dragH = 0f

    /** 手を離す。落ちて、ぽよんと弾んで着地し、歩いて元の場所へ戻る */
    fun drop() {
        if (!held) return
        held = false
        falling = true
        bounced = false
        x.velocity = x.velocity.coerceIn(-260f, 260f)
        height.velocity = height.velocity.coerceIn(-300f, 260f)
    }

    /** なでられている。[side] は手のある側（-1..1）。なでているあいだ、くり返し呼ぶ */
    fun pet(side: Float, seconds: Float = 0.6f) {
        if (held || falling) return
        if (time > petUntil) {
            hurry()
            petFrom = time
            hush()
        }
        petUntil = time + seconds
        petSide = side.coerceIn(-1f, 1f)
        nextActAt = max(nextActAt, time + 2.5f)
    }

    /** 指など、気になるほうを見る（-1..1。右・上が正） */
    fun watch(toX: Float, toY: Float) {
        // しばらくぶりに何か動いたら、まず目が向いて、ぴくっとする
        if (!watching && time - watchedAt > 3f && !asleep && !calm) {
            hurry()
            perk.velocity += 14f
        }
        watching = true
        watchedAt = time
        watchX = toX.coerceIn(-1f, 1f)
        watchY = toY.coerceIn(-1f, 1f)
    }

    fun unwatch() {
        watching = false
    }

    /** 話しかけられて、どう答えようか考える。本などは、持ったまま考える */
    fun ponder() {
        if (!canGesture()) return
        play(if (habitOn && prop != TomoshibiProp.NONE) Manners.PONDER_HOLDING else Manners.PONDER, if (random.nextBoolean()) 1f else -1f)
    }

    /** 身振りをつけて話す。吹き出しが出るのと同時に呼ぶ */
    fun tell(characters: Int, gesture: Manner.Gesture) {
        talk(characters)
        if (!canGesture()) return
        when {
            gesture == Manner.Gesture.ASK -> play(Manners.ASK, if (answerX < 0f) -1f else 1f)
            habitOn && prop != TomoshibiProp.NONE -> play(TouchActs.GLANCE)
            gesture == Manner.Gesture.CHEER -> play(Manners.CHEER, if (random.nextBoolean()) 1f else -1f)
            else -> play(Manners.TELL, if (random.nextBoolean()) 1f else -1f)
        }
    }

    /** 話すときの身振りを始めてよいか。さわられた反応や着地は、見せ終わってからにする */
    private fun canGesture(): Boolean {
        if (asleep || calm || touched || pointing || coming > 0f || walking) return false
        val a = act ?: return true
        return a === lastIdle || a in Manners.ALL || a === Acts.POKE && actTime > POKED || a === TouchActs.LEAP && actTime > TouchActs.LANDED
    }

    /** 返事のボタンのある向き（右・上が正。長さは問わない） */
    fun answerAt(x: Float, y: Float) {
        val far = sqrt(x * x + y * y)
        if (far < 1e-4f) return
        answerX = x / far
        answerY = y / far
    }

    /** ひとことを話す。文字数に合わせて口を動かす */
    fun talk(characters: Int) {
        if (asleep || characters <= 0) return
        talkFrom = time
        talkUntil = time + (characters * 0.06f).coerceIn(0.5f, 2f)
        nextActAt = max(nextActAt, talkUntil + 2f)
    }

    /** 自分から始めた演技を、途中でやめる */
    private fun hush() {
        val a = act ?: return
        if (a === lastIdle) {
            keepFlying()
            switch { act = null }
        }
    }

    private fun goBackAfter(seconds: Float) {
        goal = 0f
        goAt = time + seconds
    }

    internal fun play(next: Act, side: Float = 1f, from: Float = 0f) {
        hurry()
        keepFlying()
        switch {
            act = next
            actTime = from
            mirror = side
        }
    }

    /** 跳んでいる途中で演技が変わるとき、いまの高さと勢いを引き継ぐ */
    private fun keepFlying() {
        val a = act ?: return
        val lift = a.lift(actTime)
        if (lift <= 0f) return
        liftCarry.value += lift
        liftCarry.velocity += (lift - a.lift(actTime - STEP)) / STEP
    }

    /** 演技・表情・過ごし方を切り替える。切り替える前の姿勢との差と、体の動きの勢いを引き継ぐ */
    private inline fun switch(change: () -> Unit) {
        val before = target(0f)
        val past = aim(STEP)
        change()
        settleHabit()
        val after = target(0f)
        val afterPast = aim(STEP)
        for (i in MOVING) carry[i].velocity += ((before[i] - past[i]) - (after[i] - afterPast[i])) / STEP
        for (i in 0 until Ch.COUNT) {
            // 飛び散った星は、巻き戻さない
            if (i == Ch.BURST) continue
            var d = before[i] - after[i]
            // 回っている途中なら、近いほうへ戻す
            if (i == Ch.TURN) d -= TWO_PI * round(d / TWO_PI)
            if (i == Ch.ROLL) d -= 360f * round(d / 360f)
            carry[i].value += d
        }
    }

    /** いま、過ごし方を続けられるか */
    private fun canKeepHabit(): Boolean = habit != null && !asleep && !held && !falling && coming <= 0f && !walking &&
        abs(x.value) < 3f && act?.keepsHabit != false

    private fun settleHabit() {
        val on = canKeepHabit()
        if (on && !habitOn) habitTime = 0f
        habitOn = on
    }

    /** [dt] だけ演技と過ごし方を進めて、目標の姿勢を求める */
    private fun target(dt: Float, into: FloatArray = FloatArray(Ch.COUNT)): FloatArray {
        habit?.takeIf { habitOn }?.let { habitTime = (habitTime + dt) % Habits.of(it).seconds }
        if (act != null) actTime += dt
        return aim(0f, into)
    }

    /** 基本の姿勢に、過ごし方と演技を足した、[back] 秒前の目標 */
    private fun aim(back: Float, into: FloatArray = FloatArray(Ch.COUNT)): FloatArray {
        val daily = habit?.takeIf { habitOn }?.let(Habits::of)
        (if (daily != null) idleBase else base).copyInto(into)
        daily?.addTo(into, habitTime - back)
        val a = act ?: return into
        for ((channel, keys) in a.tracks) {
            val to = when {
                mirror > 0 -> channel
                channel == Ch.ARM_LEFT -> Ch.ARM_RIGHT
                channel == Ch.ARM_RIGHT -> Ch.ARM_LEFT
                else -> channel
            }
            val sign = if (mirror < 0 && channel in MIRRORED) -1f else 1f
            into[to] += keys.at(actTime - back) * sign
        }
        return into
    }

    fun advance(seconds: Float) {
        started = true
        val span = seconds.coerceIn(0f, 0.1f)
        var rest = span
        while (rest > 1e-5f) {
            val dt = min(rest, STEP)
            step(dt)
            rest -= dt
        }
        val before = pose
        pose = compose()
        if (span <= 0f) return
        haste = max(before.distanceTo(pose) / span, haste * exp(-span * CALM_DOWN))
        // まばたきは一瞬なので、始まる前から細かく描いておく
        if (time > blinkAt - 0.05f && time < blinkAt + BLINK_SECONDS) haste = max(haste, BLINK_HASTE)
        if (touched) hurry()
    }

    private val now = FloatArray(Ch.COUNT)
    private var lift = 0f
    private var rising = 0f
    private var talking = 0f
    private var blink = 1f
    private var pace = 0f

    private fun step(dt: Float) {
        time += dt

        // 演技の始まりと終わり
        act?.let { if (actTime >= it.seconds) switch { act = null } }
        if (act == null && time > nextActAt) chooseAct()
        if (canKeepHabit() != habitOn) switch {}

        target(dt, now)
        for (i in 0 until Ch.COUNT) {
            carry[i].step(0f, dt)
            now[i] += carry[i].value
        }

        // 息と炎のゆらめき
        breathPhase += dt * TWO_PI / if (asleep) 4.4f else if (mood == MascotMood.IDLE || habitOn) 3.3f else 2.3f
        flicker += dt * if (asleep) 0.5f else 1f
        val inhale = sin(breathPhase)
        now[Ch.STRETCH] += inhale * if (asleep) 0.026f else 0.016f
        val live = if (asleep) 0.5f else 1f
        now[Ch.TIP] += 0.1f * live * noise(flicker, 0f)
        now[Ch.REACH] += 0.09f * live * noise(flicker, 11f)
        now[Ch.LOBE] += 0.12f * live * noise(flicker, 23f)

        stepGaze(dt)
        stepTouch(dt)

        // まばたき：すばやく閉じて、少しゆっくり開く
        if (time > blinkAt + BLINK_SECONDS) {
            blinkAgain = !blinkAgain && random.nextFloat() < 0.18f
            blinkAt = time + if (blinkAgain) 0.09f else 1.8f + random.nextFloat() * 3f
        }
        val b = time - blinkAt
        blink = when {
            b <= 0f || b >= BLINK_SECONDS -> 1f
            b < 0.07f -> 1f - smooth(b / 0.07f)
            b < 0.1f -> 0f
            else -> smooth((b - 0.1f) / (BLINK_SECONDS - 0.1f))
        }

        // 話す口
        talking = if (time < talkUntil) {
            val edge = min(1f, min((time - talkFrom) / 0.12f, (talkUntil - time) / 0.15f))
            edge * (0.5f + 0.5f * sin((time - talkFrom) * 31f + 1.4f * sin((time - talkFrom) * 9f)))
        } else 0f

        stepProp(dt)
        stepPlace(dt)

        // 歩く：足を交互に出して、小さく弾む
        stride.step(walk, dt)
        val going = stride.value + auto.value
        val running = if (coming > 0f) min(1f, min(coming, 1f - coming) * 8f + 0.15f) else 0f
        // 返事を待つときは、一歩前へ出る
        near.step(if (waiting && !calm && !asleep && !touched) 1f else 0f, dt)
        pace = maxOf(abs(going).coerceAtMost(1f), running, (abs(near.velocity) * 0.45f).coerceAtMost(0.7f))
        steps += pace * dt * if (running > 0f) RUN_STEPS_PER_SECOND else STEPS_PER_SECOND
        val bounce = abs(sin(steps * PI.toFloat()))
        momentum.step(going, dt)
        now[Ch.LEAN] += going * 0.1f + (going - momentum.value) * 0.2f
        now[Ch.TURN] += going * 0.5f
        now[Ch.STRETCH] += (bounce - 0.55f) * 0.09f * pace

        // 高さ：着地の速さが、体のつぶれになる
        liftCarry.step(0f, dt)
        if (liftCarry.value < 0f) {
            liftCarry.value = 0f
            liftCarry.velocity = 0f
        }
        lift = ((act?.lift(actTime) ?: 0f) + liftCarry.value + height.value + bounce * (6f + 5f * running) * pace).coerceAtLeast(0f)
        val rise = (lift - lastLift) / dt
        rising = rise.coerceIn(-420f, 420f)
        if (lift <= 0.05f && lastLift > 0.05f) wobble.velocity += rise.coerceAtLeast(-420f) * IMPACT
        wobble.step(0f, dt)

        // 炎の先・小さな炎・腕は、体の動きに遅れてついてくる
        val sway = now[Ch.LEAN] * 46f
        val slide = (sway - lastX) / dt + going * 70f + if (held || falling) x.velocity.coerceIn(-260f, 260f) else 0f
        val spin = ((now[Ch.TURN] - lastTurn) / dt).coerceIn(-14f, 14f)
        lastX = sway
        lastTurn = now[Ch.TURN]
        lastLift = lift
        speed.step(rise.coerceIn(-420f, 420f), dt)
        val fall = -speed.value
        val swingArms = sin(steps * PI.toFloat()) * 20f * pace
        tip.step(now[Ch.TIP] - slide * 0.0026f - spin * 0.03f, dt)
        reach.step(now[Ch.REACH] + fall * 0.0011f, dt)
        lobe.step(now[Ch.LOBE] - slide * 0.0022f - spin * 0.012f, dt)
        // 物を持っている手は、ぶれさせない
        val loose = 1f - 0.8f * now[Ch.HOLD].coerceIn(0f, 1f)
        armLeft.step(now[Ch.ARM_LEFT] + (fall * 0.09f + swingArms) * loose, dt)
        armRight.step(now[Ch.ARM_RIGHT] + (fall * 0.09f - swingArms) * loose, dt)
        now[Ch.STRETCH] += wobble.value + squish.value + abs(fall) * 0.0004f
        bright.step(radiance.coerceIn(0f, 1f), dt)
    }

    /** 合間のしぐさを選ぶ */
    private fun chooseAct() {
        if (calm || walking || touched || pointing || coming > 0f || attention.value > 0.3f || time < talkUntil) {
            nextActAt = time + 2f
            return
        }
        if (waiting && !asleep) return waitPatiently()
        upNext?.let {
            upNext = null
            if (!habitOn || it.keepsHabit) return start(it, rest())
        }
        // 歩き回れるときは、ときどき場所を変える
        if (roam > 0f && !asleep && habit == null && random.nextFloat() < 0.6f) {
            val side = if (x.value > 0f) -1f else 1f
            goal = (side * roam * (0.35f + 0.65f * random.nextFloat())).coerceIn(-roomLeft, roomRight)
            // 行き先を見てから、歩き出す
            goAt = time + LOOK_AHEAD
            nextActAt = goAt + abs(goal - x.value) / WALK_SPEED + 1.5f + random.nextFloat() * 2f
            return
        }
        val daily = habit?.takeIf { habitOn }?.let(Habits::of)
        val list = daily?.breaks ?: when {
            idleness == Idleness.BORED && !asleep -> Acts.BORED
            mood == MascotMood.IDLE -> Acts.IDLE + Manners.quirks(bond)
            mood == MascotMood.CHEER -> Acts.CHEER + Manners.quirks(bond)
            mood == MascotMood.CELEBRATE -> Acts.PARTY
            else -> Acts.SLEEP
        }
        if (list.isEmpty()) {
            nextActAt = time + 4f
            return
        }
        val choices = list.filter { it !== lastIdle }.ifEmpty { list }
        val chosen = choices[random.nextInt(choices.size)]
        // きょろきょろして、首をかしげる、のように、つながりのあるしぐさを続けることがある
        upNext = if (daily == null) Manners.next(chosen)?.takeIf { random.nextFloat() < 0.5f } else null
        start(chosen, if (upNext != null) 0.15f else rest())
    }

    private fun start(chosen: Act, pause: Float) {
        lastIdle = chosen
        play(chosen, if (random.nextBoolean()) 1f else -1f)
        nextActAt = time + chosen.seconds + pause
    }

    /** 次のしぐさまでの間 */
    private fun rest(): Float = when {
        habitOn -> 7f + random.nextFloat() * 7f
        mood == MascotMood.IDLE -> 4.5f + random.nextFloat() * 4f
        mood == MascotMood.SLEEPY -> 6f + random.nextFloat() * 5f
        else -> 2.5f + random.nextFloat() * 3f
    }

    /** 返事を待つ。ボタンのほうをちらっと見て、またこちらを見る。ときどき、そわそわする */
    private fun waitPatiently() {
        if (random.nextFloat() < 0.6f) {
            glance(answerX, answerY, 0.9f)
            nextActAt = time + 2.6f + random.nextFloat() * 1.8f
        } else {
            val choices = Manners.WAITING.filter { it !== lastIdle }
            start(choices[random.nextInt(choices.size)], 1.6f + random.nextFloat() * 1.6f)
        }
    }

    /** 視線：ときどきよそを見て、頭があとから向く。指があるときは、手もとから顔を上げて指を見る */
    private fun stepGaze(dt: Float) {
        if (time > gazeAt) {
            val away = !calm && random.nextFloat() < 0.5f
            gaze = if (away) (if (random.nextBoolean()) 1f else -1f) * (0.45f + random.nextFloat() * 0.4f) else 0f
            gazeY = if (away) random.nextFloat() * 0.8f - 0.3f else 0f
            gazeAt = time + if (away) 0.7f + random.nextFloat() * 1.1f else 2.4f + random.nextFloat() * 3f
        }
        val eager = watching && !asleep && !calm && act?.let { it === lastIdle } != false
        attention.step(if (eager) 1f else 0f, dt)
        val free = act == null && !asleep && !habitOn
        // 指さしているあいだは、グラフとこちらを交互に見る
        val showsIt = pointing && !asleep && time % SHOW_SECONDS < SHOW_SECONDS * 0.6f
        val glancing = time < glanceUntil && !asleep
        val way = heading()
        val wantX = when {
            eager -> watchX
            glancing -> glanceX
            pointing -> if (showsIt) pointX else 0f
            abs(look) > 0.05f -> look
            way != 0f -> way
            waiting -> 0f
            free -> gaze
            else -> 0f
        }
        val wantY = when {
            eager -> watchY
            glancing -> glanceY
            pointing -> if (showsIt) pointY else 0f
            way != 0f -> 0f
            waiting -> 0.15f
            free -> gazeY
            else -> 0f
        }
        gazeX.step(wantX, dt)
        gazeV.step(wantY, dt)
        head.step(wantX, dt)
        val a = attention.value.coerceIn(0f, 1f)
        now[Ch.LOOK_X] = now[Ch.LOOK_X] * (1f - a) + gazeX.value
        now[Ch.LOOK_Y] = now[Ch.LOOK_Y] * (1f - a) + gazeV.value
        now[Ch.EYE_SCALE] += 0.05f * a
        if (habitOn) now[Ch.EYE] = mix(now[Ch.EYE], 1f, a)
        now[Ch.TURN] += head.value * mix(0.24f, 0.4f, a)
        now[Ch.LEAN] += head.value * mix(0.03f, 0.1f, a)
        now[Ch.STRETCH] += gazeV.value * 0.02f * a

        // 気づいたとき：目が先に見開き、体があとから伸びる
        perk.step(0f, dt)
        now[Ch.EYE_SCALE] += 0.09f * perk.value
        now[Ch.STRETCH] += 0.035f * perk.value
        now[Ch.REACH] += 0.08f * perk.value

        // 指さす：近いほうの手で指し棒を持ち、体も少しそちらへ傾ける
        showing.step(if (pointing && act == null && !touched) 1f else 0f, dt)
        val p = showing.value.coerceIn(0f, 1f)
        if (p > 0.001f) {
            val arm = if (pointX < 0f) Ch.ARM_LEFT else Ch.ARM_RIGHT
            now[arm] = mix(now[arm], pointAngle(pointX, pointY) * POINTING_ARM + 4f * sin(time * 5f), p)
            now[Ch.LEAN] += sign(pointX) * 0.12f * p
        }
    }

    /** 歩いていく方向（これから歩き出すときも）。動かないときは0 */
    private fun heading(): Float {
        if (asleep || touched) return 0f
        if (abs(walk) > 0.05f) return walk.coerceIn(-1f, 1f) * WAY
        val far = goal - x.value
        val soon = act == null && time > goAt - LOOK_AHEAD && abs(far) > 6f
        return if (soon) sign(far) * WAY else 0f
    }

    /** 押される・持ち上げられる・なでられる */
    private fun stepTouch(dt: Float) {
        squish.step(if (pressed) -0.25f else 0f, dt)
        val squashed = (squish.value / -0.25f).coerceIn(0f, 1f)
        dangle.step(if (held || falling) 1f else 0f, dt)
        val hang = dangle.value.coerceIn(0f, 1f)
        petting.step(if (time < petUntil) 1f else 0f, dt)
        val cosy = petting.value.coerceIn(0f, 1f)
        nestle.step(if (time < petUntil) petSide else 0f, dt)
        love.step(if (time < petUntil && time - petFrom > 0.5f) 1f else 0f, dt)

        if (squashed > 0.001f) {
            // ほっぺまでつぶれて、目をぎゅっと閉じる
            now[Ch.EYE] = mix(now[Ch.EYE], 0f, squashed)
            if (!asleep) now[Ch.SMILE] = mix(now[Ch.SMILE], 1f, squashed)
            now[Ch.MOUTH_WIDTH] += 0.16f * squashed
            now[Ch.ARM_LEFT] += 30f * squashed * (1f - now[Ch.HOLD].coerceIn(0f, 1f))
            now[Ch.ARM_RIGHT] += 30f * squashed * (1f - now[Ch.HOLD].coerceIn(0f, 1f))
        }
        if (hang > 0.001f) {
            // 手足をばたばたさせる。じっと持たれていると、だんだん落ち着く
            kick = max(0f, kick - dt * 0.45f)
            val busy = if (asleep) 0f else (0.25f + 0.75f * kick) * hang
            val flap = sin(time * 27f)
            now[Ch.STRETCH] += 0.055f * hang
            if (!asleep) {
                now[Ch.ARM_LEFT] = mix(now[Ch.ARM_LEFT], 26f, hang) + flap * 34f * busy
                now[Ch.ARM_RIGHT] = mix(now[Ch.ARM_RIGHT], 26f, hang) - flap * 34f * busy
                now[Ch.EYE_SCALE] += 0.08f * hang
                now[Ch.MOUTH] = mix(now[Ch.MOUTH], 0.35f + 0.5f * kick, hang)
            }
        }
        if (cosy > 0.001f) {
            now[Ch.EYE] = mix(now[Ch.EYE], 0f, cosy)
            now[Ch.SMILE] = mix(now[Ch.SMILE], if (asleep) 0.5f else 1f, cosy)
            now[Ch.MOUTH] = mix(now[Ch.MOUTH], if (asleep) 0.12f else 0.3f, cosy)
            now[Ch.MOUTH_SMILE] = mix(now[Ch.MOUTH_SMILE], 1f, cosy)
            now[Ch.LEAN] += nestle.value * 0.17f
            now[Ch.TURN] += nestle.value * 0.16f
            now[Ch.STRETCH] += (0.02f * sin(time * 7f) - 0.03f) * cosy
            now[Ch.TIP] -= nestle.value * 0.35f
        }
        swing.step(if (held) (x.velocity * 0.055f).coerceIn(-26f, 26f) else 0f, dt)
    }

    /** 持ち物を出し入れする */
    private fun stepProp(dt: Float) {
        val daily = habit?.takeIf { habitOn }?.let(Habits::of)
        val wanted = daily?.prop ?: TomoshibiProp.NONE
        if (prop != wanted && propSize.value < 0.04f) {
            prop = wanted
            propSize.value = 0f
            propSize.velocity = 0f
        }
        // 手を前に出してから、持ち物が出てくる
        propGoal = if (prop == wanted && prop != TomoshibiProp.NONE && now[Ch.HOLD] > 0.6f) 1f else 0f
        propSize.step(propGoal, dt)
        if (daily != null) propPhase = daily.phase?.at(habitTime) ?: 0f
    }

    /** いる場所：運ばれる・落ちる・転がる・歩いて戻る */
    private fun stepPlace(dt: Float) {
        val travel = act?.travel
        when {
            held -> {
                x.step(dragX, dt)
                height.step(dragH, dt)
                if (height.value < 0f) {
                    height.value = 0f
                    height.velocity = max(0f, height.velocity)
                }
            }
            falling -> {
                height.velocity -= GRAVITY * dt
                height.value += height.velocity * dt
                x.value += x.velocity * dt
                if (x.value < -roomLeft || x.value > roomRight) {
                    x.value = x.value.coerceIn(-roomLeft, roomRight)
                    x.velocity *= -0.4f
                }
                if (height.value <= 0f) land()
            }
            travel != null -> {
                x.value = mix(rollFrom, rollTo, travel.at(actTime))
                x.velocity = 0f
            }
            else -> {
                // 離したあとの勢いは、すぐに止まる
                x.velocity *= 1f - 9f * dt
                x.value += (x.velocity + auto.value * WALK_SPEED) * dt
            }
        }
        val free = !held && !falling && travel == null && !pressed && time > petUntil && time > goAt && act == null
        if (roam <= 0f || habit != null || asleep) goal = 0f
        val far = goal - x.value
        auto.step(if (free && abs(far) > 0.4f) (far * 0.06f).coerceIn(-1f, 1f) else 0f, dt)
        if (coming > 0f) {
            coming = max(0f, coming - dt / ARRIVE_SECONDS)
            if (coming == 0f) play(Manners.greeting(bond))
        }
    }

    private fun land() {
        height.value = 0f
        landings++
        firstLanding = !bounced
        val hit = -height.velocity
        if (!bounced && hit > 230f) {
            bounced = true
            height.velocity = min(hit * 0.3f, 170f)
            x.velocity *= 0.5f
            return
        }
        height.velocity = 0f
        x.velocity *= 0.4f
        switch { falling = false }
        play(if (asleep) Acts.DROWSY else TouchActs.LAND)
        goBackAfter(if (asleep) Acts.DROWSY.seconds else TouchActs.LAND.seconds + 0.3f)
    }

    private fun compose(): TomoshibiPose {
        val stepWave = sin(steps * PI.toFloat())
        val eye = (now[Ch.EYE] * blink).coerceIn(0f, 1.15f)
        val inhale = sin(breathPhase - 0.5f)
        val hold = now[Ch.HOLD].coerceIn(0f, 1f)
        val lowest = mix(-85f, -178f, hold)
        val flail = if (asleep) 0f else sin(time * 23f) * 7f * dangle.value.coerceIn(0f, 1f) * (0.25f + 0.75f * kick)
        return poseOf(now, level).copy(
            lift = lift,
            stretch = now[Ch.STRETCH].coerceIn(0.6f, 1.35f),
            tilt = stepWave * 3f * pace + swing.value,
            breath = 0.014f * inhale,
            tip = bend(tip.value),
            reach = reach.value.coerceIn(-0.5f, 0.7f),
            lobe = lobe.value.coerceIn(-0.45f, 0.45f),
            eyeLeft = eye,
            eyeRight = eye,
            eyeSmile = now[Ch.SMILE].coerceIn(-1f, 1f),
            lookX = now[Ch.LOOK_X].coerceIn(-1.2f, 1.2f),
            lookY = now[Ch.LOOK_Y].coerceIn(-1.2f, 1.2f),
            mouthOpen = max(now[Ch.MOUTH] * (1f - 0.75f * talkingWeight()), talking * 0.75f).coerceIn(0f, 1.05f),
            armLeft = armLeft.value.coerceIn(lowest, 66f),
            armRight = armRight.value.coerceIn(lowest, 66f),
            footLeft = max(0f, stepWave) * 8f * pace + flail,
            footRight = max(0f, -stepWave) * 8f * pace - flail,
            orbit = time / 9f % 1f,
            glow = 0.5f + 0.5f * noise(flicker, 11f),
            sparkle = now[Ch.SPARKLE].coerceIn(0f, 1f),
            snooze = now[Ch.SNOOZE].coerceIn(0f, 1f),
            snoozePhase = time / 2.8f % 1f,
            shift = x.value,
            far = smooth(coming) - NEAR * near.value.coerceIn(0f, 1f) * (1f - smooth(coming)),
            hold = hold,
            sit = now[Ch.SIT].coerceIn(0f, 1f),
            prop = prop,
            propScale = propSize.value.coerceIn(0f, 1.2f),
            propPhase = propPhase,
            stick = showing.value.coerceIn(0f, 1f) * if (pointX < 0f) -1f else 1f,
            stickAngle = pointAngle(pointX, pointY) + 5f * sin(time * 5f - 0.6f),
            love = love.value.coerceIn(0f, 1f),
            burst = now[Ch.BURST].coerceIn(0f, 1f),
            burstSide = mirror,
            radiance = bright.value.coerceIn(0f, 1f),
        )
    }

    private fun talkingWeight() = if (time < talkUntil) min(1f, min((time - talkFrom) / 0.12f, (talkUntil - time) / 0.15f)) else 0f

    private companion object {
        /** 計算の刻み。画面の更新の速さによらず、同じ動きになる */
        const val STEP = 1f / 240f
        const val BLINK_SECONDS = 0.24f
        const val STEPS_PER_SECOND = 2.6f
        const val RUN_STEPS_PER_SECOND = 4.6f
        const val IMPACT = 0.023f
        const val GRAVITY = 1300f
        const val WALK_SPEED = 48f
        const val ROLL_DISTANCE = 130f
        const val ARRIVE_SECONDS = 1.3f

        /** タップされて跳ねたあと、考え始めてよい時刻（[Manner.NOTICE_MILLIS] より早いこと） */
        const val POKED = 0.33f

        /** 返事を待つとき、手前へ出て大きく見える度合い */
        const val NEAR = 0.16f

        /** 歩き出す前に、行き先を見ておく時間と、見るときの目の向き */
        const val LOOK_AHEAD = 0.35f

        /** 指さしながら、ものとこちらを見くらべる周期 */
        const val SHOW_SECONDS = 4.2f
        const val WAY = 0.75f

        /** 動きの速さ（[haste]）：指に応えるとき・まばたきのとき・余韻の消える速さ */
        const val HURRY = 400f
        const val BLINK_HASTE = 60f
        const val CALM_DOWN = 7f

        /** 途中で切り替わったとき、勢いも引き継ぐところ（顔は、すぐ次の表情へ移る） */
        val MOVING = intArrayOf(Ch.STRETCH, Ch.LEAN, Ch.TURN, Ch.ARM_LEFT, Ch.ARM_RIGHT, Ch.ROLL)
        val MIRRORED = intArrayOf(Ch.LEAN, Ch.TURN, Ch.LOOK_X, Ch.ROLL)

        /** 範囲の外へ引っ張ると、だんだん重くなる */
        fun within(value: Float, from: Float, to: Float): Float = when {
            value < from -> from - (from - value) * 14f / (from - value + 28f)
            value > to -> to + (value - to) * 14f / (value - to + 28f)
            else -> value
        }.let { if (from == 0f) max(0f, it) else it }

        /** 周期のそろわない波を重ねた、くり返しの目立たないゆらぎ（およそ -1..1） */
        fun noise(t: Float, offset: Float): Float =
            0.5f * sin((t + offset) * 4.1f) + 0.32f * sin((t + offset) * 7.3f + 1.3f) + 0.18f * sin((t + offset) * 12.7f + 4f)
    }
}
