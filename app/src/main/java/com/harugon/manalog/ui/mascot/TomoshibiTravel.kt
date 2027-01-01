package com.harugon.manalog.ui.mascot

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.preferredFrameRate
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs

/*
 * ともしびの引っ越し。アプリの中のともしびは一匹だけに見えるように、画面を切り替えたとき、
 * 前の画面の居場所から次の画面の居場所まで、画面の上を跳んでいく（前の居場所が見えていなければ、端から歩いてくる）。
 *
 * 移動しているあいだは、次の画面のともしびの動きを [TravelLayer] がいちばん手前に描き、居場所のほうは描かない。
 * 表情や姿勢は前の画面のともしびから引き継ぐので、描く場所が替わっても見た目はつながる。
 *
 * 次の画面に居場所がないときは、近いほうの端へ駆けていく。戻ってくると、同じ端から帰ってくる。
 *
 * 画面の中でも、グラフの説明などのために別の場所へ出向くことがある（[Seat.guest]）。用が済むと、もとの居場所へ跳んで戻る。
 */

/**
 * 画面の中の、ともしびの居場所
 * @param guest 案内のために、画面の中で一時的に出向いている場所
 */
@Stable
internal class Seat(val controller: TomoshibiController, val screen: Any, val guest: Boolean = false) {
    /** 移動中や、次の画面へ行ったあとは描かない */
    var empty by mutableStateOf(false)
    var inView = false
    var placed = false

    /** ここへ向かっている途中の移動（着いたら null） */
    var coming: Trip? = null

    /** 描画範囲の左上（ともしびが横へずれていれば、その分も含む） */
    val at: Offset get() = controller.origin + Offset(controller.pose.shift * unit, 0f)
    val side: Float get() = controller.side
    private val unit: Float get() = side / TOMOSHIBI_SPAN * tomoshibiScale(controller.motion.level)
}

/**
 * 移動の1回分。[seconds] で着く
 * @param drift 移動を始めるときの勢い（px/秒）。跳んでいる途中で行き先が変わったとき、なめらかに曲がっていく
 * @param midair すでに空中にいる（しゃがむ時間を待たずに進み始める）
 * @param exit 画面の外へ駆けていくときの行き先（居場所へ移るときは null）
 */
internal class Trip(
    val from: Offset,
    val fromSide: Float,
    val to: Seat,
    val walking: Boolean,
    val direction: Float,
    private val drift: Offset = Offset.Zero,
    private val midair: Boolean = false,
    private val exit: Offset? = null,
) {
    val leaving: Boolean get() = exit != null

    var elapsed by mutableFloatStateOf(0f)
    private val launch: Float get() = if (midair) 0f else TouchActs.LEAP_AT
    val seconds: Float get() = if (leaving) EXIT_SECONDS else if (walking) WALK_SECONDS else LEAP_SECONDS - TouchActs.LEAP_AT + launch

    /** 足が離れているか */
    val flying: Boolean get() = !walking && elapsed > launch && elapsed < launch + TouchActs.LEAP_FLIGHT

    /** いまの描画範囲の左上と一辺。行き先はスクロールで動くことがあるので、毎回いまの位置を見る */
    val at: Offset get() = whereAt(elapsed)
    val side: Float get() = if (leaving) fromSide else fromSide + (to.side - fromSide) * progress

    /** いまの速さ（px/秒） */
    val velocity: Offset get() = if (flying) (whereAt(elapsed + 0.002f) - whereAt(elapsed - 0.002f)) / 0.004f else Offset.Zero

    private fun whereAt(time: Float): Offset {
        val straight = from + ((exit ?: to.at) - from) * progressAt(time)
        if (drift == Offset.Zero) return straight
        // 始まりの勢いを、着くまでに使いきる（3次エルミート補間）
        val t = ((time - launch) / TouchActs.LEAP_FLIGHT).coerceIn(0f, 1f)
        return straight + drift * (TouchActs.LEAP_FLIGHT * t * (1 - t) * (1 - t))
    }

    /** 進み具合（0..1）。跳ぶときは、足が離れているあいだだけ進む */
    val progress: Float get() = progressAt(elapsed)

    private fun progressAt(time: Float): Float = if (leaving) {
        // 向きを変えてから、だんだん速く駆けていく
        ((time - TURN_SECONDS) / (EXIT_SECONDS - TURN_SECONDS)).coerceIn(0f, 1f).let { it * it }
    } else if (walking) {
        val t = (time / WALK_SECONDS).coerceIn(0f, 1f)
        1f - (1f - t) * (1f - t)
    } else {
        smoothStep((time - launch) / TouchActs.LEAP_FLIGHT)
    }

    private fun smoothStep(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    private companion object {
        // 画面の切り替わり（フェード）が終わるまでは、手前に描き続ける
        const val LEAP_SECONDS = 0.8f
        const val WALK_SECONDS = 1.1f

        // 画面の切り替わりが終わる前に、端まで行く
        const val EXIT_SECONDS = 0.5f
        const val TURN_SECONDS = 0.08f
    }
}

@Stable
class TomoshibiTraveler {
    private val seats = ArrayList<Seat>()
    private var current: Seat? = null

    // いなくなったばかりの居場所
    private var left: Seat? = null
    private var leftAt = 0L

    /** 駆けていった端（-1=左、1=右、0=出かけていない） */
    private var outside = 0f

    /** アプリの画面全体が表に出ているか（ほかのアプリへ切り替えただけのときは、駆けていかない） */
    internal var host: Lifecycle? = null

    /** 次の画面のともしびが、自分で登場する（「できた！」画面など）。駆けていかない */
    internal var elsewhere = 0

    internal var trip by mutableStateOf<Trip?>(null)
        private set

    /** [seat] の位置が決まった。直前まで別の画面にいたなら、そこから移動してくる */
    internal fun settle(seat: Seat, windowWidth: Float) {
        seats += seat
        val gone = left?.takeIf { SystemClock.uptimeMillis() - leftAt < RECENT_MILLIS }
        // 案内先から次の案内先へ移るときは、もとの居場所ではなく、いままでいたところから向かう
        val before = gone?.takeIf { it.guest && seat.guest } ?: current ?: gone
        val home = current
        current = seat
        left = null
        val from = outside
        outside = 0f
        if (from != 0f && trip?.leaving != true && seat.inView) return comeBack(seat, from, windowWidth)
        if (before == null || before === seat || !before.placed) return
        if (before.screen === seat.screen && !seat.guest) return
        before.empty = true
        home?.empty = true
        if (seat.inView) head(before, seat, windowWidth) else trip = null
        home?.coming = null
    }

    /** [before] にいたともしびが、[seat] へ向かう */
    private fun head(before: Seat, seat: Seat, windowWidth: Float) {
        seat.controller.motion.adopt(before.controller.motion)
        seat.controller.pose = seat.controller.motion.pose
        seat.empty = true
        val side = seat.side
        // 移動の途中で、また画面が切り替わったときは、いまいるところから向かう
        val halfway = before.coming
        val next = if (halfway != null || before.inView) {
            val from = halfway?.at ?: before.at
            val go = seat.at - from
            val midair = halfway?.flying == true
            val moved = abs(go.x) + abs(go.y) > side * 0.25f
            // 同じ場所なら、跳ばずにそのまま居続ける
            if (moved || midair) seat.controller.motion.leap(go.x / side, -go.y / side, midair)
            Trip(from, halfway?.side ?: before.side, seat, walking = false, direction = 0f, drift = halfway?.velocity ?: Offset.Zero, midair = midair)
        } else {
            // 近いほうの端から、とことこ歩いてくる
            val fromLeft = seat.at.x + side / 2 < windowWidth / 2
            Trip(Offset(if (fromLeft) -side else windowWidth, seat.at.y), side, seat, walking = true, direction = if (fromLeft) 1f else -1f)
        }
        seat.coming = next
        trip = next
    }

    /** 出かけていた端から、歩いて帰ってくる */
    private fun comeBack(seat: Seat, from: Float, windowWidth: Float) {
        seat.empty = true
        val next = Trip(Offset(if (from < 0f) -seat.side else windowWidth, seat.at.y), seat.side, seat, walking = true, direction = -from)
        seat.coming = next
        trip = next
    }

    /** [seat] の画面が閉じ始めたら、行き先に居場所があるかを少し待って確かめ、なければ端へ駆けていく */
    internal suspend fun watch(seat: Seat, screen: Lifecycle, windowWidth: Float) {
        var shown = false
        screen.currentStateFlow.collectLatest { state ->
            if (state.isAtLeast(Lifecycle.State.RESUMED)) {
                shown = true
                stay(seat)
            } else if (shown && host?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true) {
                val start = withFrameNanos { it }
                while ((withFrameNanos { it } - start) / 1_000_000 < WAIT_MILLIS) Unit
                if (host?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true) depart(seat, windowWidth)
            }
        }
    }

    /** 近いほうの端へ駆けていく */
    internal fun depart(seat: Seat, windowWidth: Float) {
        if (current !== seat || !seat.placed || !seat.inView || seat.empty || elsewhere > 0) return
        val side = if (seat.at.x + seat.side / 2 < windowWidth / 2) -1f else 1f
        outside = side
        seat.empty = true
        val next = Trip(seat.at, seat.side, seat, walking = true, direction = side, exit = Offset(if (side < 0) -seat.side else windowWidth, seat.at.y))
        seat.coming = next
        trip = next
    }

    /** 戻る操作を途中でやめたときなど、まだこの画面にいることになった */
    private fun stay(seat: Seat) {
        if (current !== seat || seat.coming?.leaving != true) return
        outside = 0f
        seat.empty = false
        seat.coming = null
        trip = null
    }

    internal fun leave(seat: Seat) {
        seats -= seat
        if (trip?.to === seat) trip = null
        if (current !== seat) return
        // 戻る操作を途中でやめたときなど、前の画面が残っていれば、そこにいることにする
        val back = seats.lastOrNull()
        current = back
        back?.empty = false
        back?.coming = null
        // 案内が終わったら、見えているあいだに、もとの居場所へ跳んで戻る
        if (seat.guest && back != null && back.placed && back.inView && seat.inView) head(seat, back, 0f)
        if ((current == null || seat.guest) && seat.placed) {
            left = seat
            leftAt = SystemClock.uptimeMillis()
        }
    }

    internal fun arrived(done: Trip) {
        // 駆けていったあとは、どこにもいない（戻ってくるまで、もとの居場所も空けておく）
        if (done.leaving) {
            if (trip === done) trip = null
            return
        }
        done.to.empty = false
        done.to.coming = null
        if (trip === done) trip = null
    }

    /** 歩いてくるあいだの足どり */
    internal fun walkOf(seat: Seat): Float = trip?.takeIf { it.to === seat && it.walking }?.let { if (it.leaving) it.direction else it.direction * (1f - it.progress * it.progress) } ?: 0f

    private companion object {
        const val RECENT_MILLIS = 1_000L
        const val WAIT_MILLIS = 120L
    }
}

internal val LocalTraveler = staticCompositionLocalOf<TomoshibiTraveler?> { null }

/** この中の画面を行き来するとき、ともしびが居場所から居場所へ移動する */
@Composable
fun TravelLayer(modifier: Modifier = Modifier, contentAlignment: Alignment = Alignment.TopStart, content: @Composable BoxScope.() -> Unit) {
    val traveler = remember { TomoshibiTraveler() }
    traveler.host = LocalLifecycleOwner.current.lifecycle
    val origin = remember { arrayOf(Offset.Zero) }
    val sketch = remember { TomoshibiSketch() }
    CompositionLocalProvider(LocalTraveler provides traveler) {
        Box(modifier.onGloballyPositioned { origin[0] = it.positionInWindow() }, contentAlignment = contentAlignment) {
            content()
            val trip = traveler.trip
            if (trip != null) {
                LaunchedEffect(trip) {
                    val start = withFrameNanos { it }
                    while (trip.elapsed < trip.seconds) withFrameNanos { trip.elapsed = (it - start) / 1e9f }
                    traveler.arrived(trip)
                }
                Canvas(Modifier.matchParentSize().preferredFrameRate(FrameRateCategory.High).graphicsLayer()) { drawTraveler(trip, origin[0], sketch) }
            }
        }
    }
}

/** この画面のともしびは、移ってくるのではなく、自分で登場する */
@Composable
internal fun TomoshibiAppearsHere() {
    val traveler = LocalTraveler.current ?: return
    DisposableEffect(traveler) {
        traveler.elsewhere++
        onDispose { traveler.elsewhere-- }
    }
}

private fun DrawScope.drawTraveler(trip: Trip, origin: Offset, sketch: TomoshibiSketch) {
    val at = trip.at - origin
    val side = trip.side
    if (side <= 0f) return
    inset(at.x, at.y, size.width - at.x - side, size.height - at.y - side) {
        // 横のずれは、位置のほうに含めてある
        drawTomoshibi(trip.to.controller.pose.copy(shift = 0f), sketch)
    }
}
