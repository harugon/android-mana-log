package com.harugon.manalog.ui.mascot

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harugon.manalog.domain.logic.MascotMood
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sin
import kotlin.random.Random

/** アプリアイコンと同じ炎の形（630px原画の座標） */
private const val FLAME = "M296,309C299,327 307,342 319,342C330,342 345,320 354,291" +
    "C375,311 401,340 401,370C401,415 360,442 315,454C280,434 239,400 239,365C239,330 265,309 296,309Z"
private const val CORE = "M321,354C330,363 344,382 344,400C344,420 330,430 315,434C300,425 292,412 292,395C292,375 310,362 321,354Z"
private const val CX = 320f
private const val CY = 372f
private const val SPAN = 200f // 炎（約163px）に表情の余白を足した描画範囲

private val FlameOrange = Color(0xFFF6A23D)
private val FlameCore = Color(0xFFFFE7A4)
private val FaceDark = Color(0xFF4A2C12)
private val Cheek = Color(0xFFFF7A6B)

/** システム設定で「アニメーションを削除」にしている場合は動かさない */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/**
 * 応援キャラクター「ともしび」。アプリアイコンの炎をもとにしたオリジナルキャラクター。
 * @param celebrateKey 値が変わるたびにお祝いのジャンプを再生する
 */
@Composable
fun Tomoshibi(
    mood: MascotMood,
    celebrateKey: Int,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    /** プレビュー・テスト用：ジャンプの高さを固定して描画する */
    previewJump: Float? = null,
) {
    val reduced = rememberReducedMotion()
    val flame = remember { PathParser().parsePathString(FLAME).toPath() }
    val core = remember { PathParser().parsePathString(CORE).toPath() }
    val measurer = rememberTextMeasurer()
    val zColor = MaterialTheme.colorScheme.onSurfaceVariant

    val infinite = rememberInfiniteTransition(label = "tomoshibi")
    val period = when (mood) {
        MascotMood.CHEER, MascotMood.CELEBRATE -> 700
        MascotMood.SLEEPY -> 2600
        MascotMood.IDLE -> 1500
    }
    val phase by infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(period, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    val flicker by infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(430, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "flicker",
    )
    val t = if (reduced) 0.25f else phase
    val f = if (reduced) 0.5f else flicker

    // まばたき
    var blink by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(reduced, mood) {
        if (reduced || mood == MascotMood.SLEEPY) return@LaunchedEffect
        while (isActive) {
            delay(Random.nextLong(2200, 4800))
            blink = 0.1f
            delay(110)
            blink = 1f
        }
    }

    // お祝いのジャンプと回転
    val jump = remember { Animatable(0f) }
    val spin = remember { Animatable(0f) }
    LaunchedEffect(celebrateKey) {
        if (celebrateKey == 0 || reduced) return@LaunchedEffect
        launch {
            jump.animateTo(-0.32f, tween(220, easing = FastOutSlowInEasing))
            jump.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
        }
        launch {
            spin.animateTo(360f, tween(650, easing = FastOutSlowInEasing))
            spin.snapTo(0f)
        }
    }

    Canvas(modifier.size(size)) {
        val unit = this.size.minDimension / SPAN
        val amp = when (mood) {
            MascotMood.CHEER, MascotMood.CELEBRATE -> 0.07f
            MascotMood.SLEEPY -> 0.015f
            MascotMood.IDLE -> 0.035f
        }
        val bounce = -kotlin.math.abs(sin(t * Math.PI.toFloat())) * amp * this.size.height
        val squash = 1f + (if (mood == MascotMood.SLEEPY) sin(t * 2 * Math.PI.toFloat()) * 0.03f else (f - 0.5f) * 0.06f)
        val offsetY = bounce + (previewJump ?: jump.value) * this.size.height

        translate(top = offsetY) {
            rotate(spin.value, pivot = Offset(this.size.width / 2, this.size.height * 0.62f)) {
                scale(scaleX = 2f - squash, scaleY = squash, pivot = Offset(this.size.width / 2, this.size.height * 0.92f)) {
                    drawFace(flame, core, unit, mood, blink)
                }
            }
        }
        if (mood == MascotMood.SLEEPY) {
            val zs = listOf(0f, 0.33f, 0.66f)
            zs.forEachIndexed { i, start ->
                val p = ((t + start) % 1f)
                val style = TextStyle(fontSize = (10 + i * 3).sp, fontWeight = FontWeight.Bold, color = zColor.copy(alpha = 1f - p))
                drawText(measurer, "z", topLeft = Offset(this.size.width * (0.72f + p * 0.15f), this.size.height * (0.32f - p * 0.3f)), style = style)
            }
        }
        if (mood == MascotMood.CHEER || mood == MascotMood.CELEBRATE) {
            // きらめき
            val sparkle = (sin(t * 2 * Math.PI.toFloat()) + 1) / 2
            drawSparkle(Offset(this.size.width * 0.13f, this.size.height * 0.3f), 5.dp.toPx() * (0.5f + sparkle), FlameOrange.copy(alpha = 0.4f + 0.6f * sparkle))
            drawSparkle(Offset(this.size.width * 0.88f, this.size.height * 0.48f), 4.dp.toPx() * (1.5f - sparkle), FlameOrange.copy(alpha = 1f - 0.6f * sparkle))
        }
    }
}

private fun DrawScope.drawFace(flame: Path, core: Path, unit: Float, mood: MascotMood, blink: Float) {
    // 原画座標 → キャンバス座標
    fun x(v: Float) = (v - CX) * unit + size.width / 2
    fun y(v: Float) = (v - CY) * unit + size.height * 0.56f
    translate(left = size.width / 2 - CX * unit, top = size.height * 0.56f - CY * unit) {
        scale(unit, unit, pivot = Offset.Zero) {
            drawPath(flame, FlameOrange)
            drawPath(core, FlameCore)
        }
    }
    val eyeY = y(392f)
    val eyeDx = 27f * unit
    val eyeW = 12f * unit
    val eyeH = 15f * unit
    val stroke = Stroke(width = 4.5f * unit, cap = StrokeCap.Round)
    listOf(x(CX) - eyeDx, x(CX) + eyeDx).forEach { ex ->
        when {
            mood == MascotMood.SLEEPY -> drawArc(FaceDark, 20f, 140f, false, Offset(ex - eyeW / 2, eyeY - eyeH / 2), Size(eyeW, eyeH * 0.8f), style = stroke)
            mood == MascotMood.CELEBRATE -> drawArc(FaceDark, 200f, 140f, false, Offset(ex - eyeW / 2, eyeY - eyeH / 3), Size(eyeW, eyeH * 0.8f), style = stroke)
            else -> {
                val h = eyeH * blink
                drawRoundRect(FaceDark, Offset(ex - eyeW / 2, eyeY - h / 2), Size(eyeW, h), CornerRadius(eyeW / 2))
                if (blink > 0.5f) drawCircle(Color.White, radius = 2.6f * unit, center = Offset(ex + 2f * unit, eyeY - 3.5f * unit))
            }
        }
    }
    // ほっぺ
    drawOval(Cheek.copy(alpha = 0.45f), Offset(x(CX) - 52f * unit, y(408f)), Size(16f * unit, 9f * unit))
    drawOval(Cheek.copy(alpha = 0.45f), Offset(x(CX) + 36f * unit, y(408f)), Size(16f * unit, 9f * unit))
    // 口
    val mouthTop = y(405f)
    when (mood) {
        MascotMood.CHEER, MascotMood.CELEBRATE -> {
            val p = Path().apply {
                moveTo(x(CX) - 11f * unit, mouthTop)
                quadraticTo(x(CX), mouthTop + 22f * unit, x(CX) + 11f * unit, mouthTop)
                close()
            }
            drawPath(p, FaceDark)
        }
        MascotMood.SLEEPY -> drawCircle(FaceDark, radius = 3.5f * unit, center = Offset(x(CX), mouthTop + 6f * unit))
        MascotMood.IDLE -> drawArc(FaceDark, 20f, 140f, false, Offset(x(CX) - 9f * unit, mouthTop - 4f * unit), Size(18f * unit, 13f * unit), style = Stroke(4f * unit, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawSparkle(center: Offset, r: Float, color: Color) {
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

/** 紙吹雪（お祝い）。trigger が変わるたびに再生 */
@Composable
fun ConfettiOverlay(
    trigger: Int,
    modifier: Modifier = Modifier,
    /** プレビュー・テスト用：経過時間を固定して描画する */
    previewElapsedMillis: Long? = null,
) {
    val reduced = rememberReducedMotion()
    val colors = listOf(Color(0xFF27865D), FlameOrange, FlameCore, Color(0xFFB8DFCA), Color(0xFFFF7A6B), Color(0xFF6FB7E9))
    fun spawn(seed: Int): List<Particle> {
        val rnd = Random(seed)
        return List(90) {
            Particle(
                x = 0.5f + (rnd.nextFloat() - 0.5f) * 0.2f,
                vx = (rnd.nextFloat() - 0.5f) * 1.4f,
                vy = -(0.9f + rnd.nextFloat() * 0.9f),
                rot = rnd.nextFloat() * 360f,
                vr = (rnd.nextFloat() - 0.5f) * 720f,
                color = colors[it % colors.size],
                w = 6f + rnd.nextFloat() * 6f,
                h = 3f + rnd.nextFloat() * 4f,
            )
        }
    }
    var particles by remember { mutableStateOf<List<Particle>>(emptyList()) }
    var elapsed by remember { mutableLongStateOf(0L) }
    if (previewElapsedMillis != null) {
        particles = remember(trigger) { spawn(trigger) }
        elapsed = previewElapsedMillis
    }
    LaunchedEffect(trigger) {
        if (trigger == 0 || reduced || previewElapsedMillis != null) return@LaunchedEffect
        particles = spawn(trigger)
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (isActive) {
            val now = androidx.compose.runtime.withFrameNanos { it }
            elapsed = (now - start) / 1_000_000
            if (elapsed > 2600) break
        }
        particles = emptyList()
    }
    if (particles.isEmpty()) return
    Canvas(modifier.fillMaxSize().clearAndSetSemantics { }) {
        val sec = elapsed / 1000f
        val d = density
        particles.forEach { p ->
            val px = (p.x + p.vx * sec * 0.5f) * size.width
            val py = size.height * 0.28f + (p.vy * sec + 1.1f * sec * sec) * size.height * 0.5f
            val alpha = (1f - (sec - 1.8f).coerceAtLeast(0f) / 0.8f).coerceIn(0f, 1f)
            rotate(p.rot + p.vr * sec, pivot = Offset(px, py)) {
                drawRect(p.color.copy(alpha = alpha), Offset(px, py), Size(p.w * d, p.h * d))
            }
        }
    }
}

private data class Particle(
    val x: Float, val vx: Float, val vy: Float, val rot: Float, val vr: Float,
    val color: Color, val w: Float, val h: Float,
)

/** ホームに表示する「ともしび」と吹き出し */
@Composable
fun MascotCard(
    message: String,
    mood: MascotMood,
    aiGenerated: Boolean,
    celebrateKey: Int,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTap,
            )
            .clearAndSetSemantics {
                contentDescription = "ともしび：$message"
                role = Role.Button
                liveRegion = LiveRegionMode.Polite
                onClick(label = "別のひとことを聞く") { onTap(); true }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tomoshibi(mood = mood, celebrateKey = celebrateKey, size = 92.dp)
        Spacer(Modifier.width(4.dp))
        SpeechBubble(message, aiGenerated, Modifier.weight(1f))
    }
}

@Composable
private fun SpeechBubble(message: String, aiGenerated: Boolean, modifier: Modifier = Modifier) {
    val bubble = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(modifier) {
        Canvas(Modifier.size(14.dp, 18.dp).align(Alignment.CenterStart)) {
            val p = Path().apply {
                moveTo(size.width, 0f)
                lineTo(0f, size.height / 2)
                lineTo(size.width, size.height)
                close()
            }
            drawPath(p, bubble)
        }
        Surface(
            color = bubble,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.padding(start = 12.dp).fillMaxWidth(),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                AnimatedContent(
                    targetState = message,
                    transitionSpec = { (fadeIn() + slideInVertically { it / 3 }) togetherWith fadeOut() },
                    label = "cheer",
                ) { text ->
                    Text(text, style = MaterialTheme.typography.bodyLarge)
                }
                if (aiGenerated) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(4.dp))
                        Text("Gemini Nano（端末内）が作ったひとこと", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
