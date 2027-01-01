package com.harugon.manalog.ui.mascot

import androidx.compose.ui.geometry.CornerRadius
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** 描画範囲の一辺（ともしびの座標）。炎の高さ約164に、光の輪と腕の余白を足した大きさ */
internal const val TOMOSHIBI_SPAN = 200f

/** 地面の位置（描画範囲の高さに対する割合） */
internal const val TOMOSHIBI_GROUND = 0.965f
private const val FOOT = 5f
private const val TWO_PI = (2 * PI).toFloat()

/** 今日のがんばりが満ちたときの火の粉の数 */
private const val EMBERS = 8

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
private val ArmFront = Color(0xFFF08A2E)
private val FootSole = Color(0xFFF0A25C)
private val Paper = Color(0xFFFFFBEF)
private val PaperShade = Color(0xFFDCCFB4)
private val Ink = Color(0xFF6B7FA8)
private val BookGreen = Color(0xFF3B8C74)
private val BookGreenLight = Color(0xFF46A085)
private val BookGreenDark = Color(0xFF2C6E5A)
private val MugBlue = Color(0xFF6FA8DC)
private val MugRim = Color(0xFF8FC0EA)
private val Tea = Color(0xFF9C5F2E)
private val Wood = Color(0xFFC98F5A)
private val WoodDark = Color(0xFF9A6538)
private val PencilBlue = Color(0xFF4F7FD0)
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

    // 奥にいるときは、小さく、すこし上（遠くの地面）に見える
    val depth = 1f - 0.5f * pose.far
    translate(cx + pose.shift * u, ground - 46f * u * pose.far) {
        scale(u * depth, u * depth, pivot = Offset.Zero) {
            // 地面の影：跳ぶほど小さく薄くなる
            val near = 1f / (1f + pose.lift.coerceAtLeast(0f) / 45f)
            val shadow = Size((104f + 14f * pose.sit) * near, 12f * near)
            drawOval(FaceDark.copy(alpha = 0.13f * near), Offset(-shadow.width / 2, -shadow.height / 2 - 1f), shadow)

            translate(top = -pose.lift.coerceAtLeast(-4f) - FOOT) {
                drawLight(level, pose.glow, orbit, pose.radiance)
                rolled(rig, pose.roll) {
                    rotate(pose.tilt, pivot = Offset(0f, -40f)) {
                        if (pose.sit < 1f) {
                            drawFoot(-22f, pose.footLeft, pose.turn)
                            drawFoot(22f, pose.footRight, pose.turn)
                        }
                        // 体の前に回した腕は、持ち物の上に描く
                        val front = smooth((pose.hold - 0.3f) / 0.4f)
                        if (front < 1f) {
                            drawPath(sketch.trace(rig.armLeft), FlameOrange)
                            drawPath(sketch.trace(rig.armRight), FlameOrange)
                        }
                        drawBody(sketch, level, orbit)
                        clipPath(sketch.body) { drawFace(sketch, pose, level) }
                        if (level >= 10) drawCrown(rig, pose, orbit)
                        if (pose.sit > 0f) {
                            drawSittingFoot(-1f, pose)
                            drawSittingFoot(1f, pose)
                        }
                        if (pose.propScale > 0.01f) drawProp(rig, pose)
                        if (abs(pose.stick) > 0.01f) drawStick(if (pose.stick < 0f) rig.handLeft else rig.handRight, pose)
                        if (front > 0f) {
                            drawPath(sketch.trace(rig.armLeft), ArmFront, alpha = front)
                            drawPath(sketch.trace(rig.armRight), ArmFront, alpha = front)
                        }
                    }
                }
                if (pose.love > 0.01f) drawHearts(pose.love, orbit)
                if (pose.burst > 0.001f && pose.burst < 0.999f) drawBurst(rig, pose.burst, pose.burstSide)
            }
        }
    }

    if (pose.far < 0.02f) translate(left = pose.shift * u) {
        drawOrnaments(level, unit, orbit, -pose.lift * u)
        if (pose.snooze > 0.02f) sleepyZ?.invoke(this, pose.snoozePhase)
        if (pose.sparkle > 0.01f) {
            val wave = (sin(orbit * TWO_PI * 9) + 1) / 2
            drawSparkle(Offset(size.width * 0.1f, size.height * 0.27f), 6f * unit * (0.5f + wave) * pose.sparkle, FlameOrange.copy(alpha = (0.4f + 0.6f * wave) * pose.sparkle))
            drawSparkle(Offset(size.width * 0.91f, size.height * 0.36f), 5f * unit * (1.5f - wave) * pose.sparkle, FlameOrange.copy(alpha = (1f - 0.6f * wave) * pose.sparkle))
        }
    }
}

/** おなかの真ん中を軸に転がす。いちばん低いところが、いつも地面につく */
private inline fun DrawScope.rolled(rig: TomoshibiRig, degrees: Float, draw: DrawScope.() -> Unit) {
    if (abs(sin(degrees * PI.toFloat() / 360f)) < 1e-3f) return draw()
    val a = degrees * PI.toFloat() / 180f
    var lowest = -1000f
    val loop = rig.body
    for (i in 0 until loop.size) lowest = max(lowest, loop.x[i] * sin(a) + (ROLL_AXIS - loop.y[i]) * cos(a) - ROLL_AXIS)
    translate(top = -lowest) { rotate(degrees, pivot = Offset(0f, -ROLL_AXIS)) { draw() } }
}

private const val ROLL_AXIS = 52f

/** 体のうしろの光：今日のがんばり・オーラ（Lv.10）・柔らかな光（Lv.3〜）・光の輪（Lv.8〜） */
private fun DrawScope.drawLight(level: Int, glow: Float, orbit: Float, radiance: Float) {
    if (radiance > 0.01f) {
        val c = Offset(0f, -70f)
        val r = 104f + 44f * radiance + 5f * glow
        drawCircle(
            Brush.radialGradient(
                0f to GoldLight.copy(alpha = 0.75f * radiance), 0.5f to FlameOrange.copy(alpha = 0.34f * radiance), 1f to FlameOrange.copy(alpha = 0f),
                center = c, radius = r,
            ),
            radius = r, center = c,
        )
        // 火の粉：がんばるほど増えて、ふわっと昇る
        val count = (radiance * EMBERS + 0.5f).toInt()
        for (i in 0 until count) {
            val t = (orbit * (2 + i % 2) + i * 0.618f) % 1f
            val x = (if (i % 2 == 0) -1f else 1f) * (52f + 9f * (i % 3)) + 7f * sin(t * TWO_PI + i)
            drawCircle(Gold.copy(alpha = 0.95f * sin(t * PI.toFloat())), 3.6f * (1f - 0.5f * t), Offset(x, -30f - 128f * t))
        }
    }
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

/** 座って前に出した足。足のうらが見える */
private fun DrawScope.drawSittingFoot(side: Float, pose: TomoshibiPose) {
    val s = smooth(pose.sit)
    val x = side * mix(22f, 31f, s) * (0.55f + 0.45f * abs(cos(pose.turn))) + sin(pose.turn) * 6f
    val foot = Size(mix(26f, 29f, s), mix(13f, 23f, s))
    val y = mix(-1.5f, -7f, s)
    drawOval(FootColor, Offset(x - foot.width / 2, y - foot.height / 2), foot, alpha = min(1f, 3f * pose.sit))
    drawOval(FootSole, Offset(x - 7.5f, y - 5.5f), Size(15f, 12f), alpha = s)
}

/** 持ち物。手の位置に合わせて描き、出し入れのときは大きさを変える */
private fun DrawScope.drawProp(rig: TomoshibiRig, pose: TomoshibiPose) {
    val x = (rig.handLeft[0] + rig.handRight[0]) / 2
    val y = -(rig.handLeft[1] + rig.handRight[1]) / 2
    val s = pose.propScale
    when (pose.prop) {
        TomoshibiProp.NONE -> Unit
        TomoshibiProp.BOOK -> translate(x, y) { scale(s, s, pivot = Offset.Zero) { drawBook(pose.propPhase) } }
        TomoshibiProp.MUG -> translate(x, y) { scale(s, s, pivot = Offset.Zero) { drawMug(pose.orbit) } }
        TomoshibiProp.DESK -> {
            scale(s, s, pivot = Offset.Zero) { drawDesk(pose.propPhase) }
            drawPencil(Offset(rig.handRight[0], -rig.handRight[1]), s)
        }
    }
}

/** 開いた本。こちらには表紙の外側が見える。[phase] でページが右から左へめくれる */
private fun DrawScope.drawBook(phase: Float) {
    val top = -17f
    val bottom = 17f
    // 紙の束は、表紙の上からすこしだけ見える
    for (side in -1..1 step 2) {
        val page = Path().apply {
            moveTo(0f, top + 2f)
            cubicTo(side * 12f, top - 7f, side * 28f, top - 7f, side * 39f, top - 3f)
            lineTo(side * 39f, bottom - 4f)
            lineTo(0f, bottom - 4f)
            close()
        }
        drawPath(page, Paper)
        drawPath(page, PaperShade, style = Stroke(1.2f))
    }
    if (phase > 0.001f && phase < 0.999f) {
        val a = phase * PI.toFloat()
        val w = cos(a) * 37f
        val up = sin(a) * 19f
        val leaf = Path().apply {
            moveTo(0f, top + 2f)
            cubicTo(w * 0.2f, top - 6f - up * 0.7f, w * 0.7f, top - 5f - up * 1.1f, w, top - 3f - up)
            lineTo(w, bottom - 6f - up)
            lineTo(0f, bottom - 6f)
            close()
        }
        drawPath(leaf, Color.White)
        drawPath(leaf, PaperShade, style = Stroke(1.2f))
    }
    for (side in -1..1 step 2) {
        val cover = Path().apply {
            moveTo(0f, top + 3f)
            lineTo(side * 38f, top - 1f)
            cubicTo(side * 41f, top - 1f, side * 43f, top + 1f, side * 43f, top + 4f)
            lineTo(side * 43f, bottom - 5f)
            cubicTo(side * 43f, bottom - 2f, side * 41f, bottom - 1f, side * 38f, bottom - 1f)
            lineTo(0f, bottom + 2f)
            close()
        }
        drawPath(cover, if (side < 0) BookGreen else BookGreenLight)
    }
    drawLine(BookGreenDark, Offset(0f, top + 3f), Offset(0f, bottom + 2f), strokeWidth = 4f)
    drawSparkle(Offset(21f, 1f), 8f, GoldLight)
}

/** 湯気の立つマグカップ */
private fun DrawScope.drawMug(orbit: Float) {
    val steam = Path()
    for (i in -1..1) {
        val t = (orbit * 4 + i * 0.31f + 1f) % 1f
        steam.reset()
        val x = i * 8f
        val y = -17f - 15f * t
        val bend = 4f * sin(orbit * TWO_PI * 5 + i * 2f)
        steam.moveTo(x, y)
        steam.cubicTo(x + bend, y - 5f, x - bend, y - 10f, x + bend * 0.5f, y - 15f)
        drawPath(steam, Color.White.copy(alpha = 0.75f * sin(t * PI.toFloat())), style = Stroke(3.2f, cap = StrokeCap.Round))
    }
    drawRoundRect(MugBlue, Offset(-19f, -14f), Size(38f, 32f), CornerRadius(9f, 9f))
    drawRect(MugBlue, Offset(-19f, -14f), Size(38f, 12f))
    drawOval(MugRim, Offset(-19f, -18f), Size(38f, 9f))
    drawOval(Tea, Offset(-15.5f, -16.4f), Size(31f, 6f))
    drawSparkle(Offset(0f, 5f), 7f, Color.White.copy(alpha = 0.9f))
}

/** 低い机と、書き進むノート */
private fun DrawScope.drawDesk(phase: Float) {
    for (side in -1..1 step 2) drawRoundRect(WoodDark, Offset(side * 60f - 5f, -18f), Size(10f, 21f), CornerRadius(3f, 3f))
    // 天板は、上の面がすこし見える
    val board = Path().apply {
        moveTo(-66f, -36f)
        lineTo(66f, -36f)
        lineTo(76f, -21f)
        lineTo(-76f, -21f)
        close()
    }
    drawPath(board, Wood)
    drawRoundRect(WoodDark, Offset(-76f, -22f), Size(152f, 8f), CornerRadius(3f, 3f))
    val note = Path().apply {
        moveTo(-27f, -35f)
        lineTo(27f, -35f)
        lineTo(32f, -23f)
        lineTo(-32f, -23f)
        close()
    }
    drawPath(note, Paper)
    drawLine(PaperShade, Offset(0f, -35f), Offset(0f, -23f), strokeWidth = 1.5f)
    // 右のページに、書いた行が増えていく
    for (row in 0 until 3) {
        val done = (phase * 3f - row).coerceIn(0f, 1f)
        val y = -32f + row * 3.4f
        drawLine(PaperShade, Offset(-26f, y), Offset(-5f, y), strokeWidth = 1.3f)
        if (done > 0f) drawLine(Ink, Offset(5f, y), Offset(5f + 20f * done, y), strokeWidth = 1.3f)
    }
}

/** グラフなどを指す棒。先の星が、指しているところに来る */
private fun DrawScope.drawStick(hand: FloatArray, pose: TomoshibiPose) {
    val s = abs(pose.stick)
    val a = pose.stickAngle * PI.toFloat() / 180f
    val way = Offset((if (pose.stick < 0f) -1f else 1f) * cos(a), -sin(a))
    val from = Offset(hand[0], -hand[1])
    val tip = from + way * (STICK * s)
    drawLine(PencilBlue, from - way * (9f * s), tip, strokeWidth = 5.5f * s, cap = StrokeCap.Round)
    drawSparkle(tip, 11f * s, Tongue)
}

/** 手から、指し棒の先まで */
private const val STICK = 50f

private fun DrawScope.drawPencil(hand: Offset, size: Float) {
    val tip = hand + Offset(-7f, 6f)
    val end = hand + Offset(11f * size, -25f * size)
    drawLine(PencilBlue, tip, end, strokeWidth = 5f * size, cap = StrokeCap.Round)
    drawCircle(Tongue, 3f * size, end)
}

/** なでられて、うれしいハート */
private fun DrawScope.drawHearts(love: Float, orbit: Float) {
    for (i in 0 until 4) {
        val t = (orbit * 5 + i * 0.25f) % 1f
        val side = if (i % 2 == 0) -1f else 1f
        val x = side * (54f + 8f * (i / 2)) + 5f * sin(t * TWO_PI + i)
        drawHeart(Offset(x, -96f - 62f * t), (6f + 2.5f * (i % 3)) * (0.6f + 0.4f * t), Cheek.copy(alpha = love * sin(t * PI.toFloat())))
    }
}

private fun DrawScope.drawHeart(c: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y + r)
        cubicTo(c.x - r * 1.9f, c.y - r * 0.2f, c.x - r * 1.0f, c.y - r * 1.5f, c.x, c.y - r * 0.45f)
        cubicTo(c.x + r * 1.0f, c.y - r * 1.5f, c.x + r * 1.9f, c.y - r * 0.2f, c.x, c.y + r)
        close()
    }
    drawPath(p, color)
}

/** ハイタッチ：手のところから、星が飛び散る */
private fun DrawScope.drawBurst(rig: TomoshibiRig, t: Float, side: Float) {
    val hand = if (side < 0) rig.handLeft else rig.handRight
    val c = Offset(hand[0], -hand[1])
    val spread = 1f - (1f - t) * (1f - t) * (1f - t)
    val fade = 1f - t * t
    drawCircle(GoldLight.copy(alpha = 0.8f * (1f - t)), 8f + 30f * spread, c, style = Stroke(5f * (1f - t)))
    for (i in 0 until 9) {
        val a = i * TWO_PI / 9 + 0.3f
        val far = (if (i % 2 == 0) 50f else 34f) * spread + 6f
        // 飛び散ってから、すこし落ちる
        val p = c + Offset(cos(a) * far, sin(a) * far + 16f * t * t)
        drawSparkle(p, (if (i % 2 == 0) 11f else 7f) * (1f - 0.5f * t), (if (i % 3 == 0) Cheek else if (i % 3 == 1) Gold else GoldLight).copy(alpha = fade))
    }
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
    // ほっぺ（Lv.3〜で輝く。なでられると、だれでも赤くなる）
    val blush = (if (level >= 4) 0.5f else if (level >= 3) 0.4f else 0f) + 0.35f * pose.love
    if (blush > 0.01f) {
        val alpha = blush.coerceAtMost(0.8f)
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
