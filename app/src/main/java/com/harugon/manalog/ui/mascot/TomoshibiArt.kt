package com.harugon.manalog.ui.mascot

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import com.harugon.manalog.domain.logic.MascotMood
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** アプリアイコンと同じ炎の形（630px原画の座標） */
internal const val FLAME = "M296,309C299,327 307,342 319,342C330,342 345,320 354,291" +
    "C375,311 401,340 401,370C401,415 360,442 315,454C280,434 239,400 239,365C239,330 265,309 296,309Z"
internal const val CORE = "M321,354C330,363 344,382 344,400C344,420 330,430 315,434C300,425 292,412 292,395C292,375 310,362 321,354Z"
private const val CX = 320f
private const val CY = 372f
private const val BOTTOM = 454f
private const val SPAN = 200f // 炎（約163px）に表情の余白を足した描画範囲
private const val TWO_PI = (2 * PI).toFloat()

internal val FlameOrange = Color(0xFFF6A23D)
internal val FlameCore = Color(0xFFFFE7A4)
private val FaceDark = Color(0xFF4A2C12)
private val Cheek = Color(0xFFFF7A6B)
private val Gold = Color(0xFFFFC93C)
private val GoldDeep = Color(0xFFE39A16)
private val GoldLight = Color(0xFFFFF1B0)
private val Rainbow = listOf(
    Color(0xFFFF6B6B), Color(0xFFFFB24D), Color(0xFFFFE45C), Color(0xFF7BDB7B),
    Color(0xFF5EC8F2), Color(0xFF8C7BFF), Color(0xFFE77BE0), Color(0xFFFF6B6B),
)

/** パスは一度だけ解析して使い回す */
private object TomoshibiPaths {
    val flame: Path by lazy { PathParser().parsePathString(FLAME).toPath() }
    val core: Path by lazy { PathParser().parsePathString(CORE).toPath() }
    val crown: Path by lazy {
        Path().apply {
            moveTo(292f, 347f)
            lineTo(289f, 316f)
            lineTo(305f, 331f)
            lineTo(321f, 306f)
            lineTo(337f, 331f)
            lineTo(353f, 316f)
            lineTo(350f, 347f)
            close()
        }
    }
}

/**
 * ともしびの1コマ分の姿勢。アニメーションの値はすべてここに集め、描画は純粋な関数で行う
 * （画面・ウィジェット・画像保存で同じ絵を使うため）。
 */
data class TomoshibiPose(
    val mood: MascotMood,
    /** 成長段階（1〜10）。4 が従来の姿 */
    val level: Int = 4,
    /** 弾むリズム（0..1） */
    val bounce: Float = 0.25f,
    /** 炎のゆらぎ（0..1） */
    val flicker: Float = 0.5f,
    /** まばたき（1=開いている） */
    val blink: Float = 1f,
    /** お祝いのジャンプ（高さに対する割合、上が負） */
    val jump: Float = 0f,
    /** お祝いの回転（度） */
    val spin: Float = 0f,
    /** 装飾（光の粒・星・光の輪）のゆっくりした周期（0..1） */
    val orbit: Float = 0f,
    /** 歩くときの傾き（度） */
    val tilt: Float = 0f,
    /** 視線の向き（-1=左, 1=右） */
    val look: Float = 0f,
)

/** レベルごとの炎の大きさ（Lv.4 以降は従来の大きさ） */
fun tomoshibiScale(level: Int): Float = when (level) {
    1 -> 0.6f
    2 -> 0.72f
    3 -> 0.86f
    else -> 1f
}

/**
 * ともしびを描く。DrawScope の範囲いっぱいに収まるよう縮尺を決める。
 * @param sleepyZ おやすみ中の「z」を描く処理（文字描画を使える画面だけ渡す）
 */
fun DrawScope.drawTomoshibi(pose: TomoshibiPose, sleepyZ: (DrawScope.(Float) -> Unit)? = null) {
    val level = pose.level.coerceIn(1, 10)
    val mood = pose.mood
    val unit = size.minDimension / SPAN
    val u = unit * tomoshibiScale(level)
    val cx = size.width / 2
    // 炎の底の位置はレベルによらず同じにする（小さい炎は地面に立ったまま小さくなる）
    val bottomY = size.height * 0.56f + (BOTTOM - CY) * unit
    val anchorY = bottomY - (BOTTOM - CY) * u

    val amp = when (mood) {
        MascotMood.CHEER, MascotMood.CELEBRATE -> 0.07f
        MascotMood.SLEEPY -> 0.015f
        MascotMood.IDLE -> 0.035f
    }
    val t = pose.bounce
    val bounce = -abs(sin(t * PI.toFloat())) * amp * size.height
    val squash = 1f + (if (mood == MascotMood.SLEEPY) sin(t * TWO_PI) * 0.03f else (pose.flicker - 0.5f) * 0.06f)
    val offsetY = bounce + pose.jump * size.height
    val orbit = pose.orbit

    // 原画座標 → キャンバス座標
    fun ox(v: Float) = (v - CX) * u + cx
    fun oy(v: Float) = (v - CY) * u + anchorY

    translate(top = offsetY) {
        rotate(pose.spin + pose.tilt, pivot = Offset(cx, bottomY - 60f * u)) {
            // オーラ（Lv.10）と柔らかな光（Lv.3〜）
            if (level >= 10) {
                val pulse = 0.85f + 0.15f * sin(orbit * TWO_PI * 2)
                drawCircle(
                    Brush.radialGradient(
                        listOf(Gold.copy(alpha = 0.55f), Color(0xFFFF9BD2).copy(alpha = 0.28f), Color(0xFF9B8CFF).copy(alpha = 0.12f), Color.Transparent),
                        center = Offset(ox(CX), oy(380f)), radius = 100f * u * pulse,
                    ),
                    radius = 100f * u * pulse, center = Offset(ox(CX), oy(380f)),
                )
            }
            if (level >= 3) {
                val glow = 0.22f + 0.1f * pose.flicker
                drawCircle(
                    Brush.radialGradient(listOf(FlameOrange.copy(alpha = glow), Color.Transparent), center = Offset(ox(CX), oy(392f)), radius = 88f * u),
                    radius = 88f * u, center = Offset(ox(CX), oy(392f)),
                )
            }
            // 光の輪（Lv.8〜）：頭の後ろに浮かぶ
            if (level >= 8) {
                val ringY = oy(285f) + sin(orbit * TWO_PI) * 3f * u
                val ringAlpha = 0.75f + 0.25f * sin(orbit * TWO_PI * 3)
                val topLeft = Offset(ox(CX + 2f) - 56f * u, ringY - 15f * u)
                val ringSize = Size(112f * u, 30f * u)
                drawOval(GoldLight.copy(alpha = 0.35f * ringAlpha), topLeft, ringSize, style = Stroke(12f * u))
                drawOval(Gold.copy(alpha = ringAlpha), topLeft, ringSize, style = Stroke(5f * u))
                // 輪の上を走るきらめき
                val a = orbit * TWO_PI * 2
                drawSparkle(Offset(ox(CX + 2f) + cos(a) * 56f * u, ringY + sin(a) * 15f * u), 5f * u, Color.White.copy(alpha = 0.9f))
            }
            scale(scaleX = 2f - squash, scaleY = squash, pivot = Offset(cx, bottomY)) {
                drawBody(u, ox(0f), oy(0f), level, mood, pose.blink, pose.look, orbit)
            }
        }
    }

    // 光の粒（Lv.5〜）と星の粒（Lv.9〜）：ゆっくり周回する
    if (level >= 5) {
        val center = Offset(cx, size.height * 0.55f + offsetY * 0.4f)
        val count = 6
        for (i in 0 until count) {
            val a = (orbit + i.toFloat() / count) * TWO_PI
            val r = Offset(cos(a) * size.width * 0.42f, sin(a) * size.height * 0.34f)
            val tw = 0.5f + 0.5f * sin(orbit * TWO_PI * 4 + i * 1.7f)
            val p = center + r
            drawCircle(FlameCore.copy(alpha = 0.25f * tw), radius = 7f * unit, center = p)
            drawCircle(FlameCore.copy(alpha = 0.6f + 0.4f * tw), radius = 2.8f * unit, center = p)
        }
    }
    if (level >= 9) {
        val center = Offset(cx, size.height * 0.5f + offsetY * 0.4f)
        val count = 5
        for (i in 0 until count) {
            val a = (-orbit * 1.5f + i.toFloat() / count) * TWO_PI
            val p = center + Offset(cos(a) * size.width * 0.36f, sin(a) * size.height * 0.4f)
            val tw = 0.5f + 0.5f * sin(orbit * TWO_PI * 5 + i * 2.3f)
            drawSparkle(p, (4f + 4f * tw) * unit, (if (i % 2 == 0) GoldLight else Color.White).copy(alpha = 0.55f + 0.45f * tw))
        }
    }

    if (mood == MascotMood.SLEEPY) sleepyZ?.invoke(this, t)
    if (mood == MascotMood.CHEER || mood == MascotMood.CELEBRATE) {
        val sparkle = (sin(t * TWO_PI) + 1) / 2
        drawSparkle(Offset(size.width * 0.13f, size.height * 0.3f), 5f * unit * (0.5f + sparkle), FlameOrange.copy(alpha = 0.4f + 0.6f * sparkle))
        drawSparkle(Offset(size.width * 0.88f, size.height * 0.48f), 4f * unit * (1.5f - sparkle), FlameOrange.copy(alpha = 1f - 0.6f * sparkle))
    }
}

/** 炎の体・装飾・顔。(originX, originY) は原画の (0,0) の位置 */
private fun DrawScope.drawBody(u: Float, originX: Float, originY: Float, level: Int, mood: MascotMood, blink: Float, look: Float, orbit: Float) {
    val flame = TomoshibiPaths.flame
    val core = TomoshibiPaths.core
    translate(left = originX, top = originY) {
        scale(u, u, pivot = Offset.Zero) {
            drawPath(flame, FlameOrange)
            // 虹色の先端（Lv.7〜）
            if (level >= 7) {
                clipPath(flame) {
                    // 虹色がゆっくり流れる（周期で継ぎ目なく繰り返す）
                    val shift = orbit * 120f
                    drawRect(
                        Brush.linearGradient(
                            Rainbow, start = Offset(250f + shift, 292f), end = Offset(370f + shift, 300f),
                            tileMode = androidx.compose.ui.graphics.TileMode.Repeated,
                        ),
                        topLeft = Offset(230f, 280f), size = Size(180f, 60f), alpha = 0.85f,
                    )
                    drawRect(
                        Brush.verticalGradient(listOf(FlameOrange.copy(alpha = 0f), FlameOrange), startY = 318f, endY = 342f),
                        topLeft = Offset(230f, 318f), size = Size(180f, 24f),
                    )
                }
            }
            // 芯：Lv.6〜は金色に輝く
            if (level >= 6) {
                drawPath(core, Brush.radialGradient(listOf(Color.White, GoldLight, Gold), center = Offset(318f, 400f), radius = 44f))
            } else {
                drawPath(core, FlameCore)
            }
            // 黄金の冠（Lv.10）
            if (level >= 10) {
                val crown = TomoshibiPaths.crown
                drawPath(crown, Brush.verticalGradient(listOf(GoldLight, Gold, GoldDeep), startY = 306f, endY = 347f))
                drawPath(crown, GoldDeep, style = Stroke(2.5f, join = StrokeJoin.Round))
                drawRect(GoldDeep.copy(alpha = 0.55f), topLeft = Offset(292f, 339f), size = Size(58f, 4f))
                drawCircle(Color(0xFFFF5A7A), radius = 4.2f, center = Offset(321f, 326f))
                drawCircle(Color(0xFF5EC8F2), radius = 3f, center = Offset(304f, 339f))
                drawCircle(Color(0xFF7BDB7B), radius = 3f, center = Offset(338f, 339f))
                listOf(Offset(289f, 316f), Offset(321f, 306f), Offset(353f, 316f)).forEach { drawCircle(GoldLight, 3.2f, it) }
                val glint = (sin(orbit * TWO_PI * 2) + 1) / 2
                drawSparkle(Offset(341f, 318f), 5f + 4f * glint, Color.White.copy(alpha = 0.5f + 0.5f * glint))
            }
        }
    }
    drawFace(u, originX, originY, level, mood, blink, look)
}

private fun DrawScope.drawFace(u: Float, originX: Float, originY: Float, level: Int, mood: MascotMood, blink: Float, look: Float) {
    fun x(v: Float) = v * u + originX
    fun y(v: Float) = v * u + originY
    val eyeY = y(392f)
    val eyeDx = 27f * u
    val eyeW = 12f * u
    val eyeH = 15f * u
    val lookDx = look.coerceIn(-1f, 1f) * 3.5f * u
    val stroke = Stroke(width = 4.5f * u, cap = StrokeCap.Round)
    listOf(x(CX) - eyeDx, x(CX) + eyeDx).forEach { ex0 ->
        val ex = ex0 + lookDx
        when (mood) {
            MascotMood.SLEEPY -> drawArc(FaceDark, 20f, 140f, false, Offset(ex - eyeW / 2, eyeY - eyeH / 2), Size(eyeW, eyeH * 0.8f), style = stroke)
            MascotMood.CELEBRATE -> drawArc(FaceDark, 200f, 140f, false, Offset(ex - eyeW / 2, eyeY - eyeH / 3), Size(eyeW, eyeH * 0.8f), style = stroke)
            else -> {
                val h = eyeH * blink
                drawRoundRect(FaceDark, Offset(ex - eyeW / 2, eyeY - h / 2), Size(eyeW, h), CornerRadius(eyeW / 2))
                if (blink > 0.5f) drawCircle(Color.White, radius = 2.6f * u, center = Offset(ex + 2f * u + lookDx * 0.3f, eyeY - 3.5f * u))
            }
        }
    }
    // ほっぺ（Lv.3〜で輝く）
    if (level >= 3) {
        val cheekAlpha = if (level >= 4) 0.45f else 0.38f
        drawOval(Cheek.copy(alpha = cheekAlpha), Offset(x(CX) - 52f * u, y(408f)), Size(16f * u, 9f * u))
        drawOval(Cheek.copy(alpha = cheekAlpha), Offset(x(CX) + 36f * u, y(408f)), Size(16f * u, 9f * u))
        drawCircle(Color.White.copy(alpha = 0.5f), radius = 1.8f * u, center = Offset(x(CX) - 47f * u, y(410f)))
        drawCircle(Color.White.copy(alpha = 0.5f), radius = 1.8f * u, center = Offset(x(CX) + 41f * u, y(410f)))
    }
    // 口
    val mouthTop = y(405f)
    val mx = x(CX) + lookDx * 0.6f
    when (mood) {
        MascotMood.CHEER, MascotMood.CELEBRATE -> {
            val p = Path().apply {
                moveTo(mx - 11f * u, mouthTop)
                quadraticTo(mx, mouthTop + 22f * u, mx + 11f * u, mouthTop)
                close()
            }
            drawPath(p, FaceDark)
        }
        MascotMood.SLEEPY -> drawCircle(FaceDark, radius = 3.5f * u, center = Offset(mx, mouthTop + 6f * u))
        MascotMood.IDLE -> drawArc(FaceDark, 20f, 140f, false, Offset(mx - 9f * u, mouthTop - 4f * u), Size(18f * u, 13f * u), style = Stroke(4f * u, cap = StrokeCap.Round))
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
