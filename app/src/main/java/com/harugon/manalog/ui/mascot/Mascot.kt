package com.harugon.manalog.ui.mascot

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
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
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.logic.MascotReactions
import com.harugon.manalog.ui.common.rememberHaptics
import com.harugon.manalog.ui.common.rememberReducedMotion
import com.harugon.manalog.ui.theme.LocalAccentColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** 落ち着いているときに描き直す間隔（約30コマ/秒）。ゆっくりした動きには足りて、電池を節約できる */
private const val REST_FRAME_NANOS = 30_000_000L

/**
 * 応援キャラクター「ともしび」。アプリアイコンの炎をもとにしたオリジナルキャラクター。
 * 息をする・まばたきする・よそ見をするほか、ときどき手をふったり、のびをしたりする（[TomoshibiMotion]）。
 * 画面の外にスクロールしたときや、アプリが裏にあるときは止まる。
 *
 * @param celebrateKey 値が変わるたびに、跳んで一回転する
 * @param pokeKey 値が変わるたびに、ぽよんと跳ねる（タップしたときの反応）
 * @param tickled true のとき、[pokeKey] の反応をくすぐったがる動きにする
 * @param speech 話しているひとこと。変わると口を動かす
 * @param animate false のときは静止画として描く（設定・アニメーション削減時）
 * @param calm true のときは、息とまばたきだけにする（集中しているときに気が散らないように）
 * @param walk 歩く速さと向き（-1=左, 1=右, 0=止まる）。描画のたびに読むので、変わっても再コンポーズしない
 * @param look 視線の向き（-1..1）
 * @param previewPose プレビュー・テスト用：姿勢を固定して描画する
 */
@Composable
fun Tomoshibi(
    mood: MascotMood,
    celebrateKey: Int,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    level: Int = 4,
    animate: Boolean = true,
    calm: Boolean = false,
    walk: () -> Float = { 0f },
    look: () -> Float = { 0f },
    pokeKey: Int = 0,
    tickled: Boolean = false,
    speech: String? = null,
    previewPose: TomoshibiPose? = null,
) {
    val still = rememberReducedMotion() || !animate || previewPose != null
    val motion = remember { TomoshibiMotion(mood, seed = Random.nextInt()) }
    val sketch = remember { TomoshibiSketch() }
    var pose by remember { mutableStateOf(TomoshibiPose.still(mood, level)) }
    var inView by remember { mutableStateOf(true) }
    val currentWalk by rememberUpdatedState(walk)
    val currentLook by rememberUpdatedState(look)

    LaunchedEffect(still, inView, mood, level, calm) {
        motion.mood = mood
        motion.level = level
        motion.calm = calm
        if (still || !motion.started) pose = TomoshibiPose.still(mood, level)
        if (still || !inView) return@LaunchedEffect
        var last = -1L
        while (true) {
            // 終わりのない動きなので、テストでは自動で止まるほうの関数を使う
            withInfiniteAnimationFrameNanos { now ->
                if (last < 0) last = now
                val elapsed = now - last
                if (!motion.resting || elapsed >= REST_FRAME_NANOS) {
                    motion.walk = currentWalk()
                    motion.look = currentLook()
                    motion.advance(elapsed / 1e9f)
                    pose = motion.pose
                    last = now
                }
            }
        }
    }
    LaunchedEffect(speech) {
        if (speech != null && !still) motion.talk(speech.length)
    }
    LaunchedEffect(pokeKey) {
        if (pokeKey == 0 || still) return@LaunchedEffect
        if (tickled) motion.tickle() else motion.poke()
    }
    LaunchedEffect(celebrateKey) {
        if (celebrateKey != 0 && !still) motion.celebrate()
    }

    val measurer = rememberTextMeasurer()
    val zColor = MaterialTheme.colorScheme.onSurfaceVariant
    val zs = remember(measurer) {
        listOf(10, 13, 16).map { measurer.measure("z", TextStyle(fontSize = it.sp, fontWeight = FontWeight.Bold)) }
    }
    Canvas(
        modifier
            .size(size)
            .onGloballyPositioned { inView = !it.boundsInWindow().isEmpty },
    ) {
        val shown = previewPose ?: pose
        drawTomoshibi(shown, sketch) { t ->
            // 寝息：ゆらゆら昇りながら、ふわっと出てふわっと消える
            zs.forEachIndexed { i, z ->
                val p = (t + i * 0.33f) % 1f
                val x = 0.78f + p * 0.1f + 0.025f * sin(p * 9f)
                drawText(
                    z, color = zColor, alpha = shown.snooze * sin(p * PI.toFloat()),
                    topLeft = Offset(this.size.width * x, this.size.height * (0.3f - p * 0.3f)),
                )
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
    val colors = listOf(Color(0xFF7CC795), FlameOrange, FlameCore, Color(0xFFBFE6C6), Color(0xFFFF9A8B), Color(0xFF8CCBEB))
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

/** 続けてタップしたときのひとことを表示しておく時間 */
private const val REACTION_MILLIS = 3_500L

/**
 * 「ともしび」と吹き出し（ホーム・初期設定・勉強タイマー）。
 * タップすると小さく跳ねて [onTap] を呼ぶ（別のひとことを聞く）。続けてタップすると、くすぐったがって
 * 専用のひとことを返し、[MascotReactions.SPIN_AT] 回でくるっと回る。
 * @param calm 自分からは大きく動かない（[Tomoshibi] の calm）
 */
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
    size: Dp = 92.dp,
    tapLabel: String = "別のひとことを聞く",
    calm: Boolean = false,
) {
    val haptics = rememberHaptics()
    val reduced = rememberReducedMotion()
    var pokeKey by remember { mutableIntStateOf(0) }
    var spinKey by remember { mutableIntStateOf(0) }
    var combo by remember { mutableIntStateOf(0) }
    var lastTapAt by remember { mutableStateOf<Long?>(null) }
    var reaction by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(reaction) {
        if (reaction != null) {
            delay(REACTION_MILLIS)
            reaction = null
        }
    }
    val handleTap: () -> Unit = {
        val now = SystemClock.uptimeMillis()
        combo = MascotReactions.nextCombo(combo, lastTapAt, now)
        lastTapAt = now
        pokeKey++
        if (MascotReactions.shouldSpin(combo, mood)) {
            spinKey++
            haptics.celebrate(still = reduced || !animate)
        } else {
            haptics.tap()
        }
        val line = MascotReactions.line(combo, mood)
        reaction = line
        if (line == null) onTap()
    }
    val shown = reaction ?: message
    Row(
        modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = handleTap,
            )
            .clearAndSetSemantics {
                contentDescription = "ともしび：$shown"
                role = Role.Button
                liveRegion = LiveRegionMode.Polite
                onClick(label = tapLabel) { handleTap(); true }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tomoshibi(
            mood = mood,
            celebrateKey = celebrateKey + spinKey,
            size = size,
            level = level,
            animate = animate,
            calm = calm,
            pokeKey = pokeKey,
            tickled = combo >= MascotReactions.TICKLE_FROM,
            speech = shown,
        )
        Spacer(Modifier.width(4.dp))
        SpeechBubble(shown, aiGenerated && reaction == null, Modifier.weight(1f))
    }
}

/** 吹き出しの改行：小さい「ょ」や「。」を行の先頭に置かず、端末が対応していれば文節で折り返す */
internal val PhraseLineBreak = LineBreak(LineBreak.Strategy.Simple, LineBreak.Strictness.Strict, LineBreak.WordBreak.Phrase)

@Composable
fun SpeechBubble(message: String, aiGenerated: Boolean, modifier: Modifier = Modifier) {
    val accents = LocalAccentColors.current
    val bubble = accents.bubble
    Box(modifier) {
        // しっぽ：先が丸く、ともしびのほうへふわっと曲がる形
        Canvas(Modifier.size(16.dp, 22.dp).align(Alignment.CenterStart)) {
            val w = size.width
            val h = size.height
            val p = Path().apply {
                moveTo(w, 0f)
                quadraticTo(w * 0.72f, h * 0.42f, w * 0.12f, h * 0.5f)
                quadraticTo(0f, h * 0.54f, w * 0.12f, h * 0.62f)
                quadraticTo(w * 0.6f, h * 0.8f, w, h)
                close()
            }
            drawPath(p, bubble)
        }
        Surface(
            color = bubble,
            contentColor = accents.onBubble,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.padding(start = 12.dp).fillMaxWidth(),
        ) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                AnimatedContent(
                    targetState = message,
                    transitionSpec = { (fadeIn() + slideInVertically { it / 3 }) togetherWith fadeOut() },
                    label = "cheer",
                ) { text ->
                    Text(text, style = MaterialTheme.typography.bodyLarge.copy(lineBreak = PhraseLineBreak))
                }
                if (aiGenerated) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(4.dp))
                        Text("Gemini Nano（端末内）が作ったひとこと", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
