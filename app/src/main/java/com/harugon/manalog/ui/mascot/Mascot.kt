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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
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
import kotlin.random.Random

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
 * 弾む・ゆらめく・まばたきするほか、成長段階（[level]）に応じた装飾（光の粒・光の輪・星・冠など）がゆっくり動く。
 * @param celebrateKey 値が変わるたびにお祝いのジャンプを再生する
 * @param animate false のときは静止画として描く（設定・アニメーション削減時）
 * @param tilt 歩くときの傾き（度）。描画時に読むので、毎フレーム変わっても再コンポーズしない
 * @param look 視線の向き（-1..1）
 */
@Composable
fun Tomoshibi(
    mood: MascotMood,
    celebrateKey: Int,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    level: Int = 4,
    animate: Boolean = true,
    /** プレビュー・テスト用：ジャンプの高さを固定して描画する */
    previewJump: Float? = null,
    /** プレビュー・テスト用：装飾の周期を固定して描画する */
    previewOrbit: Float? = null,
    tilt: () -> Float = { 0f },
    look: () -> Float = { 0f },
) {
    val still = rememberReducedMotion() || !animate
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
    val orbit by infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbit",
    )

    // まばたき
    var blink by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(still, mood) {
        if (still || mood == MascotMood.SLEEPY) return@LaunchedEffect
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
        if (celebrateKey == 0 || still) return@LaunchedEffect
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
        val pose = TomoshibiPose(
            mood = mood,
            level = level,
            bounce = if (still) 0.25f else phase,
            flicker = if (still) 0.5f else flicker,
            blink = blink,
            jump = previewJump ?: jump.value,
            spin = spin.value,
            orbit = previewOrbit ?: if (still) 0.1f else orbit,
            tilt = tilt(),
            look = look(),
        )
        drawTomoshibi(pose) { t ->
            listOf(0f, 0.33f, 0.66f).forEachIndexed { i, start ->
                val p = ((t + start) % 1f)
                val style = TextStyle(fontSize = (10 + i * 3).sp, fontWeight = FontWeight.Bold, color = zColor.copy(alpha = 1f - p))
                drawText(measurer, "z", topLeft = Offset(this.size.width * (0.72f + p * 0.15f), this.size.height * (0.32f - p * 0.3f)), style = style)
            }
        }
    }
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
    level: Int = 4,
    animate: Boolean = true,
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
        Tomoshibi(mood = mood, celebrateKey = celebrateKey, size = 92.dp, level = level, animate = animate)
        Spacer(Modifier.width(4.dp))
        SpeechBubble(message, aiGenerated, Modifier.weight(1f))
    }
}

@Composable
fun SpeechBubble(message: String, aiGenerated: Boolean, modifier: Modifier = Modifier) {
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
