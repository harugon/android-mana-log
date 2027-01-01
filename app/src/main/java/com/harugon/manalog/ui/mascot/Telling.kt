package com.harugon.manalog.ui.mascot

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.harugon.manalog.domain.logic.Manner
import kotlinx.coroutines.delay

/**
 * ともしびが話すところ。吹き出しと身振りを、同じ間合い（[Manner]）で進める。
 *
 * 気づく（目を向けて小さく跳ねる）→ 考える（首をかしげ、吹き出しは「…」）→ 話す（吹き出しがふくらむのと同時に、身振りと口）
 * → 待つ（聞いたときは、一歩近づいて返事を待つ）→ していたことに戻る。
 *
 * 読み上げには、間を置かずに本当の文を渡す（吹き出しの見た目だけを遅らせる）。
 */
@Stable
internal class Telling(line: String, hidden: Boolean) {
    /** 吹き出しに出している文 */
    var text by mutableStateOf(line)
        internal set

    internal val size = Animatable(if (hidden) 0f else 1f)

    /** 吹き出しの大きさ（0=まだ出ていない、1=ふつう） */
    val voice: () -> Float = { size.value }

    /** 話し終えた文と、そのなかで、ふれられた反応ではないもの */
    internal var said: String? = null
    internal var topic: String? = null
}

/**
 * @param line 話すこと
 * @param asks 返事を待つ（吹き出しの下に、返事のボタンがある）
 * @param quick ふれられた反応など、考えずにすぐ言う
 * @param still アニメーションを使わない
 * @param calm 集中しているあいだなど、静かに話す（考えるしぐさも身振りもしない）
 */
@Composable
internal fun rememberTelling(
    controller: TomoshibiController,
    line: String,
    still: Boolean,
    asks: Boolean = false,
    quick: Boolean = false,
    calm: Boolean = false,
): Telling {
    val telling = remember(controller) { Telling(line, hidden = !still && !calm) }
    LaunchedEffect(telling, line, asks, still, calm) { telling.tell(controller.motion, line, asks, quick, still, calm) }
    return telling
}

private suspend fun Telling.tell(motion: TomoshibiMotion, line: String, asks: Boolean, quick: Boolean, still: Boolean, calm: Boolean) {
    motion.waiting = false
    if (said != line) {
        if (still || calm) {
            text = line
            if (!still) motion.talk(line.length)
            size.snapTo(1f)
        } else {
            val first = said == null
            when {
                // この画面に来たところ：着地してから話し始める
                first -> arrive(motion)
                // 反応を言い終えて、さっきの話に戻るときは、考えなおさない
                quick || line == topic -> Unit
                else -> pause(Manner.NOTICE_MILLIS)
            }
            if (!quick && line != topic && (asks || !first)) {
                text = Manner.THINKING
                motion.ponder()
                if (first) size.animateTo(1f, POP)
                pause(Manner.thinkMillis(asks))
            }
            text = line
            motion.tell(line.length, Manner.gesture(line, asks))
            // ふくらみ始めた吹き出しが、身振りのいちばん大きいところで、ぽんと出きる
            if (size.value > PUFF) size.snapTo(PUFF)
            size.animateTo(1f, POP)
        }
        said = line
        if (!quick) topic = line
    }
    if (size.value < 1f) size.snapTo(1f)
    if (!asks || still || calm) return
    motion.waiting = true
    try {
        delay(Manner.PATIENCE_MILLIS)
    } finally {
        motion.waiting = false
    }
}

/** 跳んできたり駆けてきたりしているあいだは、話し始めない */
private suspend fun arrive(motion: TomoshibiMotion) {
    pause(Manner.ARRIVE_MILLIS)
    val start = withFrameNanos { it }
    while (motion.busy) if ((withFrameNanos { it } - start) / 1_000_000 > Manner.ARRIVE_LIMIT_MILLIS - Manner.ARRIVE_MILLIS) return
}

/** 画面のコマに合わせて待つ（画面テストでも、待ち終わってから次へ進むように） */
private suspend fun pause(millis: Int) {
    Animatable(0f).animateTo(1f, tween(millis, easing = LinearEasing))
}

private const val PUFF = 0.9f
private val POP = spring<Float>(dampingRatio = 0.5f, stiffness = 420f)
