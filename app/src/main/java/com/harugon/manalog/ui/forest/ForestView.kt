package com.harugon.manalog.ui.forest

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.ui.mascot.Tomoshibi
import com.harugon.manalog.ui.common.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * ともしびが森を散歩する道のり。位置（幅に対する割合）と、そこで立ち止まる秒数。
 * 時刻 t（秒）から位置・歩く速さ・視線を決めるため、アニメーションの継ぎ目がない。
 */
internal object Wander {
    private data class Stop(val x: Float, val hold: Float)

    private val stops = listOf(Stop(0.3f, 3f), Stop(0.62f, 4f), Stop(0.46f, 2.5f), Stop(0.78f, 3.5f), Stop(0.2f, 3f))
    /** 横幅いっぱいを歩くのにかかる秒数 */
    private const val SECONDS_PER_WIDTH = 11f

    private val moves: List<Float> = stops.indices.map { i ->
        val next = stops[(i + 1) % stops.size]
        abs(next.x - stops[i].x) * SECONDS_PER_WIDTH
    }
    val period: Float = stops.sumOf { it.hold.toDouble() }.toFloat() + moves.sum()

    /** [walk] は歩く速さと向き（-1..1）。歩き始めと終わりはゆっくりになり、足どりもそれに合わせる */
    data class Frame(val x: Float, val walk: Float, val look: Float)

    fun at(t0: Float): Frame {
        var t = ((t0 % period) + period) % period
        for (i in stops.indices) {
            val s = stops[i]
            if (t < s.hold) {
                // 立ち止まっている間はきょろきょろする
                val look = if (t > s.hold * 0.4f && t < s.hold * 0.75f) (if (i % 2 == 0) 1f else -1f) * 0.8f else 0f
                return Frame(s.x, 0f, look)
            }
            t -= s.hold
            val m = moves[i]
            val next = stops[(i + 1) % stops.size]
            if (t < m) {
                val p = t / m
                val eased = p * p * (3 - 2 * p)
                val dir = if (next.x > s.x) 1f else -1f
                return Frame(s.x + (next.x - s.x) * eased, dir * 4 * p * (1 - p), dir * 0.6f)
            }
            t -= m
        }
        return Frame(stops[0].x, 0f, 0f)
    }
}

/**
 * 森の景色だけ（ともしびはいない）。空（静止）→ 雲・星（動く）→ 地上（静止）→ 草・生き物・光（動く）の順に重ねる。
 * 静止レイヤーは時刻を読まないので、動いている間も描き直さない。
 */
@Composable
fun ForestBackdrop(scene: ForestScene, still: Boolean, modifier: Modifier = Modifier) {
    val clock by rememberInfiniteTransition(label = "forest").animateFloat(
        initialValue = 0f, targetValue = FOREST_LOOP_SECONDS,
        animationSpec = infiniteRepeatable(tween((FOREST_LOOP_SECONDS * 1000).toInt(), easing = LinearEasing), RepeatMode.Restart),
        label = "ambient",
    )
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) { drawForestSky(scene) }
        Canvas(Modifier.matchParentSize()) { drawForestSkyAmbient(scene, if (still) FOREST_STILL_T else clock) }
        Canvas(Modifier.matchParentSize()) { drawForestLand(scene) }
        Canvas(Modifier.matchParentSize()) { drawForestGroundAmbient(scene, if (still) FOREST_STILL_T else clock) }
        // ダークモードでは森を少しだけ落ち着いた明るさにする
        if (dark) Canvas(Modifier.matchParentSize()) { drawRect(Color.Black.copy(alpha = 0.12f)) }
    }
}

/**
 * 学習の森。静止レイヤー（空・地面・植物）・動くレイヤー（雲・蝶・蛍など）・ともしびを重ねて描く。
 * 画面が表示されていないときは Compose のフレームが止まるため、アニメーションも止まる。
 *
 * @param animate false のとき（設定・アニメーション削減時）は静止画で描く
 * @param wander ともしびが森を散歩するか
 * @param onTomoshibiTap ともしびをタップしたとき（null ならタップ不可）
 */
@Composable
fun ForestView(
    scene: ForestScene,
    level: Int,
    mood: MascotMood,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    wander: Boolean = true,
    celebrateKey: Int = 0,
    speech: String? = null,
    onTomoshibiTap: (() -> Unit)? = null,
    description: String? = null,
) {
    val still = rememberReducedMotion() || !animate
    BoxWithConstraints(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .then(
                if (description != null) {
                    Modifier.clearAndSetSemantics {
                        contentDescription = description
                        // 読み上げ中でも、ともしびに話しかけられるようにする
                        if (onTomoshibiTap != null) onClick(label = "ともしびに話しかける") { onTomoshibiTap(); true }
                    }
                } else Modifier
            ),
    ) {
        val heightPx = constraints.maxHeight.toFloat()
        val widthPx = constraints.maxWidth.toFloat()
        val density = LocalDensity.current
        val mascotSide = with(density) { (heightPx * ForestLayout.MASCOT_HEIGHT).toDp() }

        val infinite = rememberInfiniteTransition(label = "forest")
        val walkClock by infinite.animateFloat(
            initialValue = 0f, targetValue = Wander.period,
            animationSpec = infiniteRepeatable(tween((Wander.period * 1000).toInt(), easing = LinearEasing), RepeatMode.Restart),
            label = "wander",
        )
        ForestBackdrop(scene, still, Modifier.matchParentSize())

        val moving = wander && !still && mood != MascotMood.SLEEPY
        fun frame(): Wander.Frame = if (moving) Wander.at(walkClock) else Wander.Frame(0.5f, 0f, 0f)

        val sidePx = heightPx * ForestLayout.MASCOT_HEIGHT
        val mascotModifier = Modifier
            .offset {
                val x = widthPx * frame().x - sidePx / 2
                val y = heightPx * ForestLayout.GROUND_Y - sidePx * 0.97f
                IntOffset(x.roundToInt(), y.roundToInt())
            }
            .then(
                if (onTomoshibiTap != null) {
                    Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTomoshibiTap)
                } else Modifier
            )
        var shown by remember { mutableStateOf<String?>(null) }
        Box(mascotModifier) {
            Tomoshibi(
                mood = mood,
                celebrateKey = celebrateKey,
                size = mascotSide,
                level = level,
                animate = !still,
                walk = { frame().walk },
                look = { frame().look },
                seat = true,
                speech = shown,
            )
        }

        // 吹き出し（ともしびの頭上についていく）
        var bubbleKey by remember { mutableIntStateOf(0) }
        LaunchedEffect(speech, celebrateKey) {
            if (speech == null) return@LaunchedEffect
            shown = speech
            bubbleKey++
            delay(3500)
            shown = null
        }
        AnimatedVisibility(
            visible = shown != null,
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut(),
            modifier = Modifier.offset {
                val f = frame()
                val bubbleW = with(density) { 220.dp.toPx() }
                val x = (widthPx * f.x - bubbleW / 2).coerceIn(8f, widthPx - bubbleW - 8f)
                val y = heightPx * ForestLayout.GROUND_Y - sidePx * 1.05f - with(density) { 56.dp.toPx() }
                IntOffset(x.roundToInt(), y.coerceAtLeast(4f).roundToInt())
            },
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 2.dp,
                modifier = Modifier.widthIn(max = 220.dp),
            ) {
                Text(shown.orEmpty(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
    }
}

/** 図鑑・演出用のアイテムアイコン */
@Composable
fun ItemIcon(id: String, unlocked: Boolean, modifier: Modifier = Modifier, silhouette: Color = MaterialTheme.colorScheme.outlineVariant) {
    Canvas(modifier.size(56.dp)) { drawItemIcon(id, if (unlocked) null else silhouette) }
}
