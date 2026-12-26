package com.harugon.manalog.ui.mascot

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** 描画範囲の一辺（ともしびの座標）。炎の高さ約164に、光の輪と腕の余白を足した大きさ */
internal const val TOMOSHIBI_SPAN = 200f

/** 地面の位置（描画範囲の高さに対する割合） */
internal const val TOMOSHIBI_GROUND = 0.965f
private const val FOOT = 5f
private const val TWO_PI = (2 * PI).toFloat()

internal val FlameOrange = Color(0xFFF6A23D)
internal val FlameCore = Color(0xFFFFE7A4)
private val FlameTip = Color(0xFFF58B3A)
private val FlameBase = Color(0xFFFBB04C)
/** 虹色の先端の下端での体の色（体のグラデーションと同じ） */
private val RainbowEnd = Color(0xFFF69B3C)
private val FootColor = Color(0xFFDD7C28)
private val FaceDark = Color(0xFF4A2C12)
private val Tongue = Color(0xFFFF8A7A)
private val Cheek = Color(0xFFFF7A6B)
private val Gold = Color(0xFFFFC93C)
private val GoldDeep = Color(0xFFE39A16)
private val GoldLight = Color(0xFFFFF1B0)
private val Rainbow = listOf(
    Color(0xFFFF6B6B), Color(0xFFFFB24D), Color(0xFFFFE45C), Color(0xFF7BDB7B),
    Color(0xFF5EC8F2), Color(0xFF8C7BFF), Color(0xFFE77BE0), Color(0xFFFF6B6B),
)

/** レベルごとの炎の大きさ */
fun tomoshibiScale(level: Int): Float = when (level) {
    1 -> 0.6f
    2 -> 0.72f
    3 -> 0.86f
    else -> 1f
}

/** 描画に使う形とパス。毎フレーム描く画面では [drawTomoshibi] に同じものを渡して使い回す（同時に2つの場所から使わない） */
class TomoshibiSketch {
    internal val rig = TomoshibiRig()
    internal val body = Path()
    internal val part = Path()
    internal val clip = Path()
    private val cubic = FloatArray(8)

    /** ともしびの座標（上が正）の輪郭を、画面の向き（下が正）のパスにする */
    internal fun trace(loop: SplineLoop, into: Path = part): Path {
        into.reset()
        loop.cubic(0, cubic)
        into.moveTo(cubic[0], -cubic[1])
        for (i in 0 until loop.size) {
            loop.cubic(i, cubic)
            into.cubicTo(cubic[2], -cubic[3], cubic[4], -cubic[5], cubic[6], -cubic[7])
        }
        into.close()
        return into
    }
}

/**
 * ともしびを描く。DrawScope の範囲いっぱいに収まるよう縮尺を決める。
 * @param sleepyZ おやすみ中の「z」を描く処理（文字描画を使える画面だけ渡す）
 */
fun DrawScope.drawTomoshibi(
    pose: TomoshibiPose,
    sketch: TomoshibiSketch = TomoshibiSketch(),
    sleepyZ: (DrawScope.(Float) -> Unit)? = null,
) {
    val level = pose.level.coerceIn(1, 10)
    val unit = size.minDimension / TOMOSHIBI_SPAN
    val u = unit * tomoshibiScale(level)
    val cx = size.width / 2
    val ground = size.height * TOMOSHIBI_GROUND
    val orbit = pose.orbit
    val rig = sketch.rig
    rig.solve(pose)

    translate(cx, ground) {
        scale(u, u, pivot = Offset.Zero) {
            // 地面の影：跳ぶほど小さく薄くなる
            val near = 1f / (1f + pose.lift.coerceAtLeast(0f) / 45f)
            val shadow = Size(104f * near, 12f * near)
            drawOval(FaceDark.copy(alpha = 0.13f * near), Offset(-shadow.width / 2, -shadow.height / 2 - 1f), shadow)

            translate(top = -pose.lift.coerceAtLeast(-4f) - FOOT) {
                rotate(pose.tilt, pivot = Offset(0f, -40f)) {
                    drawLight(level, pose.glow, orbit)
                    drawFoot(-22f, pose.footLeft, pose.turn)
                    drawFoot(22f, pose.footRight, pose.turn)
                    drawPath(sketch.trace(rig.armLeft), FlameOrange)
                    drawPath(sketch.trace(rig.armRight), FlameOrange)
                    drawBody(sketch, level, orbit)
                    clipPath(sketch.body) { drawFace(sketch, pose, level) }
                    if (level >= 10) drawCrown(rig, pose, orbit)
                }
            }
        }
    }

    drawOrnaments(level, unit, orbit, -pose.lift * u)
    if (pose.snooze > 0.02f) sleepyZ?.invoke(this, pose.snoozePhase)
    if (pose.sparkle > 0.01f) {
        val wave = (sin(orbit * TWO_PI * 9) + 1) / 2
        drawSparkle(Offset(size.width * 0.1f, size.height * 0.27f), 6f * unit * (0.5f + wave) * pose.sparkle, FlameOrange.copy(alpha = (0.4f + 0.6f * wave) * pose.sparkle))
        drawSparkle(Offset(size.width * 0.91f, size.height * 0.36f), 5f * unit * (1.5f - wave) * pose.sparkle, FlameOrange.copy(alpha = (1f - 0.6f * wave) * pose.sparkle))
    }
}

/** 体のうしろの光：オーラ（Lv.10）・柔らかな光（Lv.3〜）・光の輪（Lv.8〜） */
private fun DrawScope.drawLight(level: Int, glow: Float, orbit: Float) {
    if (level >= 10) {
        val r = 104f * (0.85f + 0.15f * sin(orbit * TWO_PI * 2))
        val c = Offset(0f, -74f)
        drawCircle(
            Brush.radialGradient(
                listOf(Gold.copy(alpha = 0.55f), Color(0xFFFF9BD2).copy(alpha = 0.28f), Color(0xFF9B8CFF).copy(alpha = 0.12f), Color.Transparent),
                center = c, radius = r,
            ),
            radius = r, center = c,
        )
    }
    if (level >= 3) {
        val c = Offset(0f, -62f)
        drawCircle(Brush.radialGradient(listOf(FlameOrange.copy(alpha = 0.2f + 0.12f * glow), Color.Transparent), center = c, radius = 96f), radius = 96f, center = c)
    }
    if (level >= 8) {
        val y = -166f + sin(orbit * TWO_PI) * 3f
        val alpha = 0.75f + 0.25f * sin(orbit * TWO_PI * 3)
        val topLeft = Offset(-52f, y - 13f)
        val ring = Size(108f, 26f)
        drawOval(GoldLight.copy(alpha = 0.35f * alpha), topLeft, ring, style = Stroke(12f))
        drawOval(Gold.copy(alpha = alpha), topLeft, ring, style = Stroke(5f))
        val a = orbit * TWO_PI * 2
        drawSparkle(Offset(2f + cos(a) * 54f, y + sin(a) * 13f), 5f, Color.White.copy(alpha = 0.9f))
    }
}

private fun DrawScope.drawFoot(x: Float, lift: Float, turn: Float) {
    val at = x * (0.55f + 0.45f * abs(cos(turn))) + sin(turn) * 6f
    drawOval(FootColor, Offset(at - 13f, -8f - lift), Size(26f, 13f))
}

private fun DrawScope.drawBody(sketch: TomoshibiSketch, level: Int, orbit: Float) {
    val body = sketch.trace(sketch.rig.body, sketch.body)
    drawPath(body, Brush.verticalGradient(0f to FlameTip, 0.42f to FlameOrange, 1f to FlameBase, startY = -164f, endY = 0f))
    // 虹色の先端（Lv.7〜）
    if (level >= 7) {
        clipPath(body) {
            // 虹色がゆっくり流れる（周期で継ぎ目なく繰り返す）
            val shift = orbit * 120f
            drawRect(
                Brush.linearGradient(Rainbow, start = Offset(-70f + shift, -160f), end = Offset(50f + shift, -152f), tileMode = TileMode.Repeated),
                topLeft = Offset(-110f, -200f), size = Size(220f, 82f), alpha = 0.85f,
            )
            // 根もとは体の色に溶け込ませる
            drawRect(
                Brush.verticalGradient(listOf(RainbowEnd.copy(alpha = 0f), RainbowEnd), startY = -140f, endY = -118f),
                topLeft = Offset(-110f, -140f), size = Size(220f, 22f),
            )
        }
    }
    // 芯：Lv.6〜は金色に輝く
    val core = sketch.trace(sketch.rig.core)
    clipPath(body) {
        if (level >= 6) {
            drawPath(core, Brush.radialGradient(listOf(Color.White, GoldLight, Gold), center = Offset(0f, -48f), radius = 62f))
        } else {
            drawPath(core, FlameCore)
        }
    }
}

private fun DrawScope.drawFace(sketch: TomoshibiSketch, pose: TomoshibiPose, level: Int) {
    val rig = sketch.rig
    // ほっぺ（Lv.3〜で輝く）
    if (level >= 3) {
        val alpha = if (level >= 4) 0.5f else 0.4f
        for (side in -1..1 step 2) {
            rig.placeOnFace(side * TomoshibiRig.CHEEK_DX + pose.lookX * 2.5f, TomoshibiRig.CHEEK_H + pose.lookY * 2f)
            val w = 17f * rig.facing.coerceAtMost(1f)
            if (w > 2f) drawOval(Cheek.copy(alpha = alpha), Offset(rig.px - w / 2, -rig.py - 5.5f), Size(w, 11f))
        }
    }
    drawEye(sketch, -TomoshibiRig.EYE_DX, pose, pose.eyeLeft)
    drawEye(sketch, TomoshibiRig.EYE_DX, pose, pose.eyeRight)
    drawMouth(sketch, pose)
}

/** これより横を向いた目・口は描かない */
private const val MIN_FACING = 0.12f

/** 閉じた目・口の線の太さ */
private const val LINE = 5f

/** 閉じた目・口の線。両端は丸く、途中につなぎ目のない1本の3次ベジェにする */
private fun Path.arc(x: Float, y: Float, half: Float, arch: Float) {
    moveTo(x - half, y)
    cubicTo(x - half * 0.5f, y - arch, x + half * 0.5f, y - arch, x + half, y)
}

private fun DrawScope.drawEye(sketch: TomoshibiSketch, dx: Float, pose: TomoshibiPose, open: Float) {
    val rig = sketch.rig
    rig.placeOnFace(dx + pose.lookX * 4f, TomoshibiRig.EYE_H + pose.lookY * 4f)
    val f = rig.facing
    if (f <= MIN_FACING) return
    val s = pose.eyeScale
    val x = rig.px
    val y = -rig.py
    // 目を閉じていくと、だ円が線と同じ厚みになったところで弧に変わり、そこから曲がり始める
    val height = 25f * open
    if (height <= LINE) {
        val bend = 1f - (height / LINE).coerceAtLeast(0f)
        sketch.part.reset()
        sketch.part.arc(x, y + 3.2f * pose.eyeSmile * bend, 8.4f * s * f, 9.5f * pose.eyeSmile * bend)
        drawPath(sketch.part, FaceDark, style = Stroke(LINE * s, cap = StrokeCap.Round))
        return
    }
    val w = 17.6f * s * f
    val h = height * s
    drawOval(FaceDark, Offset(x - w / 2, y - h / 2), Size(w, h))
    // 瞳の光：まぶたと一緒に閉じる
    val shine = ((open - 0.35f) / 0.4f).coerceIn(0f, 1f) * s
    if (shine > 0f) {
        drawCircle(Color.White, 3.9f * shine, Offset(x + (2.4f + pose.lookX) * f * s, y - 5f * open * s))
        drawCircle(Color.White.copy(alpha = 0.75f), 1.7f * shine, Offset(x - (2.6f - pose.lookX) * f * s, y + 5.4f * open * s))
    }
}

/** 口：にっこりした線の、下くちびるだけが丸く下がって開く */
private fun DrawScope.drawMouth(sketch: TomoshibiSketch, pose: TomoshibiPose) {
    val rig = sketch.rig
    rig.placeOnFace(pose.lookX * 3f, TomoshibiRig.MOUTH_H + pose.lookY * 2.5f)
    if (rig.facing <= MIN_FACING) return
    val open = pose.mouthOpen.coerceIn(0f, 1.2f)
    val half = mix(7.4f, 11.5f, open) * pose.mouthWidth * rig.facing
    val sag = 6.6f * pose.mouthSmile * (1f - 0.45f * open)
    val x = rig.px
    val y = -rig.py - 2f * pose.mouthSmile
    val drop = sag + 22f * open
    val mouth = sketch.clip
    mouth.reset()
    mouth.moveTo(x - half, y)
    mouth.cubicTo(x - half * 0.5f, y + sag, x + half * 0.5f, y + sag, x + half, y)
    mouth.cubicTo(x + half * mix(0.5f, 0.86f, open), y + drop, x - half * mix(0.5f, 0.86f, open), y + drop, x - half, y)
    mouth.close()
    drawPath(mouth, FaceDark, style = Stroke(LINE * 0.94f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    if (open < 0.02f) return
    drawPath(mouth, FaceDark)
    if (open > 0.3f) {
        val w = half * 1.5f
        clipPath(mouth) { drawOval(Tongue, Offset(x - w / 2, y + drop * 0.75f - 7f * open), Size(w, 16f)) }
    }
}

/** 黄金の冠（Lv.10）：2つの炎のあいだに、ちょこんとのせる */
private fun DrawScope.drawCrown(rig: TomoshibiRig, pose: TomoshibiPose, orbit: Float) {
    rig.place(-14f, 103f)
    val x = rig.px
    val y = -rig.py
    translate(x, y) {
        rotate(-7f + pose.lean * 14f, pivot = Offset.Zero) {
            val crown = Path().apply {
                moveTo(-25f, 5f)
                lineTo(-28f, -24f)
                lineTo(-14f, -10f)
                lineTo(0f, -32f)
                lineTo(14f, -10f)
                lineTo(28f, -24f)
                lineTo(25f, 5f)
                close()
            }
            drawPath(crown, GoldDeep, style = Stroke(6f, join = StrokeJoin.Round))
            drawPath(crown, Gold, style = Stroke(2.5f, join = StrokeJoin.Round))
            drawPath(crown, Brush.verticalGradient(listOf(GoldLight, Gold, GoldDeep), startY = -32f, endY = 8f))
            drawRect(GoldDeep.copy(alpha = 0.55f), topLeft = Offset(-25f, -2f), size = Size(50f, 3.5f))
            drawCircle(Color(0xFFFF5A7A), radius = 4f, center = Offset(0f, -12f))
            drawCircle(Color(0xFF5EC8F2), radius = 2.8f, center = Offset(-15f, -3f))
            drawCircle(Color(0xFF7BDB7B), radius = 2.8f, center = Offset(15f, -3f))
            drawCircle(GoldLight, 3.4f, Offset(-28f, -24f))
            drawCircle(GoldLight, 3.4f, Offset(0f, -32f))
            drawCircle(GoldLight, 3.4f, Offset(28f, -24f))
            val glint = (sin(orbit * TWO_PI * 2) + 1) / 2
            drawSparkle(Offset(18f, -20f), 5f + 4f * glint, Color.White.copy(alpha = 0.5f + 0.5f * glint))
        }
    }
}

/** 光の粒（Lv.5〜）と星の粒（Lv.9〜）：ゆっくり周回する */
private fun DrawScope.drawOrnaments(level: Int, unit: Float, orbit: Float, lift: Float) {
    if (level >= 5) {
        val center = Offset(size.width / 2, size.height * 0.55f + lift * 0.4f)
        val count = 6
        for (i in 0 until count) {
            val a = (orbit + i.toFloat() / count) * TWO_PI
            val p = center + Offset(cos(a) * size.width * 0.44f, sin(a) * size.height * 0.34f)
            val tw = 0.5f + 0.5f * sin(orbit * TWO_PI * 4 + i * 1.7f)
            drawCircle(FlameCore.copy(alpha = 0.25f * tw), radius = 7f * unit, center = p)
            drawCircle(FlameCore.copy(alpha = 0.6f + 0.4f * tw), radius = 2.8f * unit, center = p)
        }
    }
    if (level >= 9) {
        val center = Offset(size.width / 2, size.height * 0.5f + lift * 0.4f)
        val count = 5
        for (i in 0 until count) {
            val a = (-orbit * 2 + i.toFloat() / count) * TWO_PI
            val p = center + Offset(cos(a) * size.width * 0.4f, sin(a) * size.height * 0.4f)
            val tw = 0.5f + 0.5f * sin(orbit * TWO_PI * 5 + i * 2.3f)
            drawSparkle(p, (4f + 4f * tw) * unit, (if (i % 2 == 0) GoldLight else Color.White).copy(alpha = 0.55f + 0.45f * tw))
        }
    }
}

/** 4方向に伸びるきらめき */
fun DrawScope.drawSparkle(center: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(center.x, center.y - r)
        quadraticTo(center.x, center.y, center.x + r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + r)
        quadraticTo(center.x, center.y, center.x - r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - r)
        close()
    }
    drawPath(p, color)
}
