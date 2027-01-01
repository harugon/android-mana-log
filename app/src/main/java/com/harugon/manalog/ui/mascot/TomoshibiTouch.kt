package com.harugon.manalog.ui.mascot

import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.InfiniteAnimationPolicy
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.harugon.manalog.domain.logic.HomeLife
import com.harugon.manalog.domain.logic.Idleness
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.logic.MascotTouch
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * ともしびと指のやりとり。
 *
 * - [FingerArea] が画面全体の指の位置を（操作の邪魔をせずに）見ていて、どの画面のともしびも指のほうを見る。
 * - [tomoshibiTouch] が、なでる・押さえる・持ち上げる・転がす・ハイタッチを見分ける。縦に動かしたときは画面のスクロールに譲る。
 */

/** 画面の中の、最後に指があった場所 */
@Stable
class FingerTracker {
    private var position = Offset.Unspecified
    private var until = 0L
    private var lastAt = SystemClock.uptimeMillis()
    private var pressed = false
    private var downAt = Offset.Zero
    private var scrolled = false

    // 変わったばかりの数字や、出てきたばかりのボタンなど、指のほかに気になるところ
    private var interest = Offset.Unspecified
    private var interestUntil = 0L

    // 返事のボタンの場所と、その持ち主
    private var answer = Offset.Unspecified
    private var answerOwner: Any? = null

    internal fun moved(to: Offset, down: Boolean, slop: Float = Float.MAX_VALUE) {
        position = to
        if (down && !pressed) {
            downAt = to
            scrolled = false
        } else if ((to - downAt).getDistance() > slop) scrolled = true
        pressed = down
        stir()
        until = if (down) Long.MAX_VALUE else SystemClock.uptimeMillis() + LINGER_MILLIS
    }

    /** いま気にしている場所（画面の座標）。指が先で、なければ、画面の中で変わったところ。しばらくたつと null */
    internal fun seen(): Offset? {
        val now = SystemClock.uptimeMillis()
        return position.takeIf { it != Offset.Unspecified && now < until } ?: interest.takeIf { it != Offset.Unspecified && now < interestUntil }
    }

    /** [at]（画面の座標）で何かが変わった。しばらくそちらを見る */
    internal fun notice(at: Offset) {
        interest = at
        interestUntil = SystemClock.uptimeMillis() + INTEREST_MILLIS
    }

    /** 返事のボタンの場所。ないときは null */
    internal val answerAt: Offset? get() = answer.takeIf { it != Offset.Unspecified }

    internal fun answers(owner: Any, at: Offset) {
        answerOwner = owner
        answer = at
    }

    internal fun answered(owner: Any) {
        if (answerOwner !== owner) return
        answerOwner = null
        answer = Offset.Unspecified
    }

    /** 画面を開いた・さわったなど、使っていることがわかったとき */
    internal fun stir() {
        lastAt = SystemClock.uptimeMillis()
    }

    /** どのくらいさわられていないか。アプリのどの画面でも同じ一匹の様子になるよう、画面をまたいで数える */
    internal fun idleness(pace: Idleness.Pace): Idleness =
        if (pressed) Idleness.AWAKE else Idleness.of(SystemClock.uptimeMillis() - lastAt, pace, scrolled)

    private companion object {
        /** 指を離したあとも、しばらくそちらを見ている */
        const val LINGER_MILLIS = 1_200L
        const val INTEREST_MILLIS = 1_500L
    }
}

internal val LocalFinger = staticCompositionLocalOf<FingerTracker?> { null }

/** この中のともしびは、指（やペン先）のほうを見る。タップやスクロールには影響しない */
@Composable
fun FingerArea(content: @Composable () -> Unit) {
    val finger = remember { FingerTracker() }
    val origin = remember { arrayOf(Offset.Zero) }
    // 別のアプリや画面を消した状態から戻ってきたら、起きて出迎える
    LifecycleResumeEffect(finger) {
        finger.stir()
        onPauseOrDispose { }
    }
    CompositionLocalProvider(LocalFinger provides finger) {
        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { origin[0] = it.positionInWindow() }
                .pointerInput(finger) {
                    awaitPointerEventScope {
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull() ?: continue
                            finger.moved(origin[0] + change.position, change.pressed, viewConfiguration.touchSlop)
                        }
                    }
                },
        ) { content() }
    }
}

/** [key] が変わると、どこにいるともしびも、しばらくここを見る（伸びた進捗や、選びなおした日など） */
@Composable
fun Modifier.tomoshibiNotices(key: Any?): Modifier {
    val finger = LocalFinger.current ?: return this
    val at = remember { arrayOf(Offset.Unspecified) }
    val first = remember { arrayOf(key) }
    LaunchedEffect(key) {
        if (key == first[0]) return@LaunchedEffect
        first[0] = key
        if (at[0] != Offset.Unspecified) finger.notice(at[0])
    }
    return onGloballyPositioned { if (!it.boundsInWindow().isEmpty) at[0] = it.boundsInWindow().center else at[0] = Offset.Unspecified }
}

/** ここに返事のボタンがある。返事を待つともしびが、ときどきこちらを見る */
@Composable
internal fun Modifier.tomoshibiAwaits(): Modifier {
    val finger = LocalFinger.current ?: return this
    val owner = remember { Any() }
    DisposableEffect(finger) { onDispose { finger.answered(owner) } }
    return onGloballyPositioned { finger.answers(owner, it.boundsInWindow().center) }
}

/** ともしびの動きを、画面の部品の外から扱うためのもの */
@Stable
class TomoshibiController internal constructor(mood: MascotMood, level: Int) {
    internal val motion = TomoshibiMotion(mood, seed = Random.nextInt())
    internal var pose by mutableStateOf(TomoshibiPose.still(mood, level))

    /** 描画範囲の左上（画面の座標）と一辺の長さ */
    internal var origin = Offset.Zero
    internal var side = 0f

    /** 速く動いているあいだは true。画面に高い更新の速さ（120Hz など）を頼む */
    internal var brisk by mutableStateOf(false)
    private var briskUntil = 0L

    /** 描き直す間隔を決める。[sizeDp] は描画範囲の一辺、[now] はコマの時刻 */
    internal fun tempo(sizeDp: Float, now: Long): Tempo {
        val tempo = Tempo.of(motion.haste * sizeDp / TOMOSHIBI_SPAN * tomoshibiScale(motion.level))
        // 画面の速さが何度も切り替わらないよう、しばらく続ける
        if (tempo == Tempo.FULL) briskUntil = now + BRISK_NANOS
        brisk = now < briskUntil
        return tempo
    }

    /** 画面の座標を、ともしびの座標（いつもの足もとが原点、右・上が正）にする */
    internal fun toBody(window: Offset): Offset {
        val u = side / TOMOSHIBI_SPAN * tomoshibiScale(motion.level)
        if (u <= 0f) return Offset.Zero
        return Offset((window.x - origin.x - side / 2) / u, (origin.y + side * TOMOSHIBI_GROUND - window.y) / u)
    }

    /** 指や、画面の中で変わったところを見る。近いほどしっかり向く。返事のボタンの向きも覚えておく */
    internal fun follow(finger: FingerTracker?) {
        if (side <= 0f) return motion.unwatch()
        finger?.answerAt?.let { at -> fromEyes(at).let { motion.answerAt(it.x, it.y) } }
        val at = finger?.seen() ?: return motion.unwatch()
        val (dx, dy) = fromEyes(at)
        val far = sqrt(dx * dx + dy * dy) / LOOK_DISTANCE
        val k = 1f / (LOOK_DISTANCE * sqrt(1f + far * far))
        motion.watch(dx * k, dy * k)
    }

    /** 目から見た [window] の向きと遠さ（右・上が正） */
    private fun fromEyes(window: Offset): Offset {
        val p = toBody(window)
        return Offset(p.x - motion.pose.shift, p.y - motion.pose.lift - TomoshibiRig.EYE_H)
    }

    /** 登場する。描き始める前に最初の姿にしておくので、いつもの姿が一瞬見えることはない */
    internal suspend fun enter(entrance: HomeLife.Entrance) {
        when (entrance) {
            HomeLife.Entrance.NONE -> return
            HomeLife.Entrance.WAKE -> motion.wake()
            HomeLife.Entrance.RUN_UP -> motion.arrive()
        }
        // 画面テストでは動きが進まないので、いつもの姿のままにする
        if (coroutineContext[InfiniteAnimationPolicy] != null) return
        motion.advance(0.001f)
        pose = motion.pose
    }

    private companion object {
        const val LOOK_DISTANCE = 120f
        const val BRISK_NANOS = 500_000_000L
    }
}

@Composable
fun rememberTomoshibiController(mood: MascotMood, level: Int = 4): TomoshibiController = remember { TomoshibiController(mood, level) }

/**
 * ともしびにさわる操作。
 *
 * - タップ：[onTap]。手のあたりをタップするとハイタッチ
 * - 長押し：ぷにっとつぶれ、そのまま動かすと持ち上がる。離すと落ちて着地する
 * - 横になぞる：なでる。すばやくはじくと転がる
 * - 縦になぞる：何もしない（画面のスクロールになる）
 *
 * @param lively false のとき（アニメーションを使わない設定）は、タップだけを受け付ける
 */
@Composable
internal fun Modifier.tomoshibiTouch(
    controller: TomoshibiController,
    lively: Boolean,
    onTap: () -> Unit,
    onTouch: (MascotTouch) -> Unit,
): Modifier {
    val tap by rememberUpdatedState(onTap)
    val touch by rememberUpdatedState(onTouch)
    val origin = remember { arrayOf(Offset.Zero) }
    return onGloballyPositioned { origin[0] = it.positionInWindow() }
        .pointerInput(controller, lively) {
            detectTomoshibiTouch(controller, lively, place = { controller.toBody(origin[0] + it) }, onTap = { tap() }, onTouch = { touch(it) })
        }
}

private enum class First { TAP, RUB, GIVE_UP }

private suspend fun PointerInputScope.detectTomoshibiTouch(
    controller: TomoshibiController,
    lively: Boolean,
    place: (Offset) -> Offset,
    onTap: () -> Unit,
    onTouch: (MascotTouch) -> Unit,
) {
    val motion = controller.motion
    awaitEachGesture {
        val down = awaitFirstDown()
        val start = place(down.position)
        if (!hits(motion, start)) return@awaitEachGesture
        down.consume()
        val slop = viewConfiguration.touchSlop

        val first = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            var result: First? = null
            while (result == null) {
                val change = next(down.id)
                val moved = change?.position?.minus(down.position) ?: Offset.Zero
                result = when {
                    change == null || change.isConsumed -> First.GIVE_UP
                    change.changedToUp() -> First.TAP.also { change.consume() }
                    abs(moved.x) > slop && abs(moved.x) > abs(moved.y) && lively -> First.RUB.also { change.consume() }
                    moved.getDistance() > slop -> First.GIVE_UP
                    else -> null
                }
            }
            result
        }
        when (first) {
            First.GIVE_UP -> Unit
            First.TAP -> {
                val x = start.x - motion.pose.shift
                if (lively && abs(x) > ARM_FROM && start.y in ARM_HEIGHT) {
                    motion.highFive(x)
                    onTouch(MascotTouch.HIGH_FIVE)
                } else {
                    onTap()
                }
            }
            First.RUB -> rub(motion, down, place, onTouch)
            null -> if (lively) lift(motion, down, place, onTouch) else waitForUp(down.id)
        }
    }
}

/** なでる。すばやく横へはじいたときは、転がす */
private suspend fun AwaitPointerEventScope.rub(motion: TomoshibiMotion, down: PointerInputChange, place: (Offset) -> Offset, onTouch: (MascotTouch) -> Unit) {
    var last = down
    var cosy = false
    while (true) {
        val change = next(down.id)
        if (change == null || change.isConsumed) return
        change.consume()
        val moved = change.position.x - down.position.x
        if (!change.pressed) {
            val quick = change.uptimeMillis - down.uptimeMillis < FLICK_MILLIS
            if (quick && abs(place(change.position).x - place(down.position).x) > FLICK_DISTANCE) {
                motion.flick(moved)
                onTouch(MascotTouch.ROLL)
            }
            return
        }
        // はじくのか、なでるのかは、すこし待ってから決める
        if (change.uptimeMillis - down.uptimeMillis >= FLICK_MILLIS && change.position != last.position) {
            motion.pet((place(change.position).x - motion.pose.shift) / PET_WIDTH)
            if (!cosy && change.uptimeMillis - down.uptimeMillis >= COSY_MILLIS) {
                cosy = true
                onTouch(MascotTouch.PET)
            }
        }
        last = change
    }
}

/** 押さえてつぶし、そのまま動かすと持ち上げる。途中で操作が取り消されても、必ず手を離す */
private suspend fun AwaitPointerEventScope.lift(motion: TomoshibiMotion, down: PointerInputChange, place: (Offset) -> Offset, onTouch: (MascotTouch) -> Unit) {
    var lifted = false
    motion.press()
    onTouch(MascotTouch.SQUISH)
    try {
        while (true) {
            val change = next(down.id) ?: return
            // 取り消されたときの知らせは消費済みで届くので、changedToUp では気づけない
            change.consume()
            if (!change.pressed) return
            val p = place(change.position)
            if (!lifted && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                lifted = true
                motion.grab(p.x, p.y)
                onTouch(MascotTouch.LIFT)
            }
            if (lifted) motion.drag(p.x, p.y)
        }
    } finally {
        if (lifted) motion.drop() else motion.unpress()
    }
}

private suspend fun AwaitPointerEventScope.waitForUp(id: PointerId) {
    while (true) {
        val change = next(id) ?: return
        change.consume()
        if (!change.pressed) return
    }
}

private suspend fun AwaitPointerEventScope.next(id: PointerId): PointerInputChange? =
    awaitPointerEvent().changes.firstOrNull { it.id == id }

/** ともしびにさわっているか。小さいころでもさわりやすいよう、体のまわりまで含める */
private fun hits(motion: TomoshibiMotion, at: Offset): Boolean {
    val s = tomoshibiScale(motion.level)
    return abs(at.x - motion.pose.shift) * s <= TOMOSHIBI_SPAN / 2 && (at.y - motion.pose.lift) * s in -12f..TOMOSHIBI_SPAN
}

/** 手のあたり（ハイタッチになる範囲） */
private const val ARM_FROM = 58f
private val ARM_HEIGHT = 8f..125f

/** これより短い時間で離したら、はじいたとみなす */
private const val FLICK_MILLIS = 240L
private const val FLICK_DISTANCE = 34f

/** なで続けて、うっとりするまで */
private const val COSY_MILLIS = 700L
private const val PET_WIDTH = 60f
