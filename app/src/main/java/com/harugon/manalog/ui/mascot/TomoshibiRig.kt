package com.harugon.manalog.ui.mascot

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * ともしびの「形」。Android にも Compose にも依存しない計算だけを置く（単体テストで曲線のつながりを確かめるため）。
 *
 * 座標は足もとの中央を原点とし、x は右、h は上を正とする。炎の高さは約164。
 *
 * 輪郭はすべて、閉じた一様3次Bスプラインで描く。隣り合う3次ベジェは、つなぎ目で位置・向きだけでなく
 * 曲率も必ず一致する（C2 連続）ので、体を伸ばす・曲げるなど制御点をどう動かしても、角や急な折れ目が出ない。
 */

/** 閉じた一様3次Bスプライン。[x]・[y] は制御点 */
internal class SplineLoop(val size: Int) {
    val x = FloatArray(size)
    val y = FloatArray(size)

    /** 区間 [i] を3次ベジェにして [out] に書く（x0,y0, x1,y1, x2,y2, x3,y3） */
    fun cubic(i: Int, out: FloatArray) {
        val a = (i + size - 1) % size
        val c = (i + 1) % size
        val d = (i + 2) % size
        out[0] = (x[a] + 4 * x[i] + x[c]) / 6
        out[1] = (y[a] + 4 * y[i] + y[c]) / 6
        out[2] = (2 * x[i] + x[c]) / 3
        out[3] = (2 * y[i] + y[c]) / 3
        out[4] = (x[i] + 2 * x[c]) / 3
        out[5] = (y[i] + 2 * y[c]) / 3
        out[6] = (x[i] + 4 * x[c] + x[d]) / 6
        out[7] = (y[i] + 4 * y[c] + y[d]) / 6
    }
}

/** ともしびの持ち物。手の位置に合わせて描く */
enum class TomoshibiProp { NONE, BOOK, DESK, MUG }

/**
 * ともしびの1コマ分の姿勢。アニメーションの値はすべてここに集め、描画は純粋な関数で行う
 * （画面・ウィジェット・画像保存で同じ絵を使うため）。止まった絵は [still] で作る。
 */
data class TomoshibiPose(
    /** 成長段階（1〜10） */
    val level: Int = 4,
    /** 地面からの高さ */
    val lift: Float = 0f,
    /** 縦の伸び縮み（1=ふつう）。横幅は体積が変わらないように決まる */
    val stretch: Float = 1f,
    /** 体のしなり（足もとは動かず、上ほど大きく横へ動く） */
    val lean: Float = 0f,
    /** 体全体の傾き（度） */
    val tilt: Float = 0f,
    /** 息を吸ったときのおなかのふくらみ */
    val breath: Float = 0f,
    /** 炎の先の曲がり（ラジアン、正=右） */
    val tip: Float = 0f,
    /** 炎の先の伸び（0=ふつう） */
    val reach: Float = 0f,
    /** 左の小さな炎の曲がり（ラジアン、正=右） */
    val lobe: Float = 0f,
    /** 体の向き（ラジアン、正=右向き。2π で一回転） */
    val turn: Float = 0f,
    /** 目の開き（1=開いている） */
    val eyeLeft: Float = 1f,
    val eyeRight: Float = 1f,
    /** 閉じた目の形（1=にっこり、-1=すやすや） */
    val eyeSmile: Float = 0f,
    val eyeScale: Float = 1f,
    /** 視線（-1..1） */
    val lookX: Float = 0f,
    val lookY: Float = 0f,
    /** 口の開き（0..1）・口角（1=にっこり）・幅 */
    val mouthOpen: Float = 0f,
    val mouthSmile: Float = 1f,
    val mouthWidth: Float = 1f,
    /** 腕の角度（度。0=真横、正=上） */
    val armLeft: Float = REST_ARM,
    val armRight: Float = REST_ARM,
    /** 足を上げる高さ */
    val footLeft: Float = 0f,
    val footRight: Float = 0f,
    /** 装飾（光の粒・星・光の輪）のゆっくりした周期（0..1） */
    val orbit: Float = 0.1f,
    /** まわりの光の明るさ（0..1） */
    val glow: Float = 0.5f,
    /** 元気なときのきらめき（0=なし） */
    val sparkle: Float = 0f,
    /** 寝息の「z」の濃さと周期 */
    val snooze: Float = 0f,
    val snoozePhase: Float = 0.25f,
    /** いつもの場所からの横のずれ（右が正）。影も一緒に動く */
    val shift: Float = 0f,
    /** 転がったときの回転（度、右へ転がると正）。おなかの真ん中を軸に回る */
    val roll: Float = 0f,
    /** 遠さ（0=いつもの場所、1=奥にいて小さい、負=手前に出て大きい） */
    val far: Float = 0f,
    /** 腕を体の前に回している度合い（物を持つとき。0=体の横） */
    val hold: Float = 0f,
    /** 座って足を前に出している度合い */
    val sit: Float = 0f,
    /** 持ち物・その大きさ（0=持っていない）・持ち物の動き（ページをめくる、書き進める。0..1） */
    val prop: TomoshibiProp = TomoshibiProp.NONE,
    val propScale: Float = 0f,
    val propPhase: Float = 0f,
    /** 指し棒の伸び（0=持っていない。負=左手、正=右手）と、棒の角度（度。0=真横、正=上） */
    val stick: Float = 0f,
    val stickAngle: Float = -45f,
    /** うれしくてハートが出る度合い */
    val love: Float = 0f,
    /** ハイタッチの星が広がる進み具合（0=なし）と、手の側（-1=左、1=右） */
    val burst: Float = 0f,
    val burstSide: Float = 1f,
    /** 今日のがんばりで増える炎の輝き（0=ふつう） */
    val radiance: Float = 0f,
) {
    companion object {
        const val REST_ARM = -50f
    }
}

/** 姿勢 → 輪郭。毎フレーム作り直さないよう、配列は使い回す */
internal class TomoshibiRig {
    val body = SplineLoop(BODY.size / 2)
    val core = SplineLoop(CORE.size / 2)
    val armLeft = SplineLoop(ARM.size / 2)
    val armRight = SplineLoop(ARM.size / 2)

    /** 直前の [place]・[placeOnFace] の結果 */
    var px = 0f
        private set
    var py = 0f
        private set

    /** 手の先の位置（持ち物を添える場所） */
    val handLeft = FloatArray(2)
    val handRight = FloatArray(2)

    /** 顔の向きによる横のつぶれ（1=正面、0=横や後ろで見えない） */
    var facing = 1f
        private set

    private var pose = TomoshibiPose()
    private var width = 1f
    private var cosTurn = 1f
    private var tuck = 0f

    fun solve(pose: TomoshibiPose) {
        this.pose = pose
        width = 1f / sqrt(pose.stretch.coerceAtLeast(0.3f))
        cosTurn = cos(pose.turn)
        tuck = (1f - cos(pose.roll * PI.toFloat() / 180f)) / 2
        for (i in 0 until body.size) {
            place(BODY[2 * i], BODY[2 * i + 1])
            body.x[i] = px
            body.y[i] = py
        }
        for (i in 0 until core.size) {
            placeOnFace(CORE[2 * i], CORE[2 * i + 1])
            core.x[i] = px
            core.y[i] = py
        }
        solveArm(armLeft, -1f, pose.armLeft, handLeft)
        solveArm(armRight, 1f, pose.armRight, handRight)
    }

    /** 体の上の点を、いまの姿勢の位置に動かす。なめらかな式だけを使うので、曲線のつながりは保たれる */
    fun place(x0: Float, h0: Float) {
        var x = x0
        var h = h0
        // 転がるあいだは、炎を丸めて玉になる
        if (h0 > TONGUE_H) h -= (h0 - TONGUE_H) * 0.6f * tuck
        // 炎の先（右の大きな炎と、左の小さな炎）。先へ行くほど少しずつ強く曲がる
        val right = smooth((x0 + 26f) / 14f)
        if (h0 > TONGUE_H && right > 0f) {
            val along = (h0 - TONGUE_H) / (BODY_HEIGHT - TONGUE_H)
            h += pose.reach * 0.45f * (h0 - TONGUE_H) * right
            val a = -pose.tip * along * sqrt(along) * right
            val dx = x - 14f
            val dh = h - 100f
            x = 14f + dx * cos(a) - dh * sin(a)
            h = 100f + dx * sin(a) + dh * cos(a)
            // 横や後ろを向くと、右寄りの炎が真ん中へ寄って見える
            x += (cosTurn - 1f) * 9f * smooth(along * 1.4f) * right
        }
        if (h0 > TONGUE_H && right < 1f) {
            val a = -pose.lobe * smooth((h0 - TONGUE_H) / 26f) * (1f - right)
            val dx = x + 44f
            val dh = h - 98f
            x = -44f + dx * cos(a) - dh * sin(a)
            h = 98f + dx * sin(a) + dh * cos(a)
        }
        // 息・伸び縮み・しなり
        val belly = (h - 46f) / 42f
        x *= width * (1f + pose.breath * exp(-belly * belly))
        h *= pose.stretch
        val up = (h / BODY_HEIGHT).coerceAtLeast(0f)
        x += pose.lean * 46f * up * up
        px = x
        py = h
    }

    /** 顔の上の点。体を丸い筒とみなして向きの分だけ回し込み、視線の側へ少しずらす */
    fun placeOnFace(x0: Float, h0: Float) {
        val at = asin((x0 / HEAD_RADIUS).coerceIn(-1f, 1f))
        val turned = at + wrap(pose.turn)
        val limit = PI.toFloat() / 2
        facing = (cos(turned) / cos(at)).coerceIn(0f, 1.2f)
        place(HEAD_RADIUS * sin(turned.coerceIn(-limit, limit)), h0)
    }

    /** 丸い手。根もとは体の後ろに隠れ、先がすこし上へ反る（体の前に回したときは、ひじが外へ丸く張る） */
    private fun solveArm(loop: SplineLoop, side: Float, degrees: Float, hand: FloatArray) {
        // 上げるほど肩も外へ持ち上がり、腕が体の後ろに隠れない
        val raise = smooth(degrees / 60f)
        val length = 1f + 0.18f * raise + 0.12f * pose.hold
        place(side * (62f + 5f * raise - 6f * pose.hold) * (0.35f + 0.65f * cosTurn * cosTurn), 50f + 12f * raise)
        val a = degrees * PI.toFloat() / 180f
        val ax = side * cos(a)
        val ay = sin(a)
        // 腕に垂直で、上を向く側
        val nx = -side * sin(a)
        val ny = cos(a)
        for (i in 0 until loop.size) {
            val u = ARM[2 * i] * length
            val v = ARM[2 * i + 1] + 0.006f * u * u
            loop.x[i] = px + ax * u + nx * v
            loop.y[i] = py + ay * u + ny * v
        }
        val tip = 30f * length
        hand[0] = px + ax * tip + nx * 0.006f * tip * tip
        hand[1] = py + ay * tip + ny * 0.006f * tip * tip
    }

    internal companion object {
        const val BODY_HEIGHT = 164f
        const val TONGUE_H = 96f
        const val HEAD_RADIUS = 72f
        const val EYE_DX = 25f
        const val EYE_H = 62f
        const val MOUTH_H = 45f
        const val CHEEK_DX = 40f
        const val CHEEK_H = 45f

        /**
         * 炎の体と、内側の明るいところの制御点（x, h の並び）。
         * 手で置いた下書きから、曲率半径の変わり方（dρ/ds）がいちばん穏やかになるよう数値最適化で求めた。
         */
        val BODY = floatArrayOf(
            0.0f, 1.4f, -40.4f, -2.7f, -66.4f, 21.7f, -72.1f, 53.7f, -65.6f, 81.7f, -54.6f, 105.0f, -47.9f, 117.7f, -40.4f, 122.7f,
            -30.4f, 111.6f, -19.5f, 102.7f, -5.2f, 112.9f, 4.1f, 129.9f, 11.8f, 146.7f, 21.1f, 167.8f, 29.8f, 160.2f, 32.7f, 151.9f,
            38.6f, 128.4f, 53.2f, 108.1f, 66.3f, 81.1f, 71.8f, 53.8f, 66.5f, 21.7f, 40.4f, -2.7f,
        )
        val CORE = floatArrayOf(
            0.0f, 13.0f, -25.0f, 13.0f, -43.9f, 26.0f, -51.8f, 50.5f, -43.0f, 71.9f, -28.0f, 82.9f, -8.3f, 91.1f, 3.8f, 101.9f,
            10.9f, 95.4f, 16.6f, 88.8f, 28.7f, 79.7f, 44.6f, 68.0f, 51.4f, 51.4f, 44.0f, 25.9f, 25.0f, 13.1f,
        )

        /** 腕（根もとからの長さ, 太さ方向） */
        private val ARM = floatArrayOf(
            -10f, 0f, -6f, 9f, 8f, 9.4f, 21f, 10.4f, 33f, 9f, 37f, 0f, 33f, -9f, 21f, -10.4f, 8f, -9.4f, -6f, -9f,
        )
    }
}

internal fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/** 0 から 1 へなめらかに変わる（両端で速さも加速度も0） */
internal fun smooth(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * c * (c * (c * 6 - 15) + 10)
}

/** 角度を -π..π に直す */
private fun wrap(a: Float): Float {
    val turn = (2 * PI).toFloat()
    var r = a % turn
    if (r > PI) r -= turn
    if (r < -PI) r += turn
    return r
}
