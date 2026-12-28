package com.harugon.manalog.ui.mascot

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import kotlin.math.abs

/*
 * ともしびの引っ越し。アプリの中のともしびは一匹だけに見えるように、画面を切り替えたとき、
 * 前の画面の居場所から次の画面の居場所まで、画面の上を跳んでいく（前の居場所が見えていなければ、端から歩いてくる）。
 *
 * 移動しているあいだは、次の画面のともしびの動きを [TravelLayer] がいちばん手前に描き、居場所のほうは描かない。
 * 表情や姿勢は前の画面のともしびから引き継ぐので、描く場所が替わっても見た目はつながる。
 */

/** 画面の中の、ともしびの居場所 */
@Stable
internal class Seat(val controller: TomoshibiController, val screen: Any) {
    /** 移動中や、次の画面へ行ったあとは描かない */
    var empty by mutableStateOf(false)
    var inView = false
    var placed = false

    /** 描画範囲の左上（ともしびが横へずれていれば、その分も含む） */
    val at: Offset get() = controller.origin + Offset(controller.pose.shift * unit, 0f)
    val side: Float get() = controller.side
    private val unit: Float get() = side / TOMOSHIBI_SPAN * tomoshibiScale(controller.motion.level)
}

/** 移動の1回分。[seconds] で着く */
internal class Trip(val from: Offset, val fromSide: Float, val to: Seat, val walking: Boolean, val direction: Float) {
    var elapsed by mutableFloatStateOf(0f)
    val seconds: Float get() = if (walking) WALK_SECONDS else LEAP_SECONDS

    /** 進み具合（0..1）。跳ぶときは、足が離れているあいだだけ進む */
    val progress: Float
        get() = if (walking) {
            val t = (elapsed / WALK_SECONDS).coerceIn(0f, 1f)
            1f - (1f - t) * (1f - t)
        } else {
            smoothStep((elapsed - TouchActs.LEAP_AT) / TouchActs.LEAP_FLIGHT)
        }

    private fun smoothStep(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    private companion object {
        // 画面の切り替わり（フェード）が終わるまでは、手前に描き続ける
        const val LEAP_SECONDS = 0.8f
        const val WALK_SECONDS = 1.1f
    }
}

@Stable
class TomoshibiTraveler {
    private val seats = ArrayList<Seat>()
    private var current: Seat? = null

    // いなくなったばかりの居場所
    private var left: Seat? = null
    private var leftAt = 0L

    internal var trip by mutableStateOf<Trip?>(null)
        private set

    /** [seat] の位置が決まった。直前まで別の画面にいたなら、そこから移動してくる */
    internal fun settle(seat: Seat, windowWidth: Float) {
        seats += seat
        val before = current ?: left?.takeIf { SystemClock.uptimeMillis() - leftAt < RECENT_MILLIS }
        current = seat
        left = null
        if (before == null || before === seat || before.screen === seat.screen || !before.placed) return
        before.empty = true
        if (!seat.inView) return
        seat.controller.motion.adopt(before.controller.motion)
        seat.controller.pose = seat.controller.motion.pose
        seat.empty = true
        val side = seat.side
        trip = if (before.inView) {
            val dx = seat.at.x - before.at.x
            val moved = abs(dx) + abs(seat.at.y - before.at.y) > side * 0.25f
            // 同じ場所なら、跳ばずにそのまま居続ける
            if (moved) seat.controller.motion.leap(dx / side)
            Trip(before.at, before.side, seat, walking = false, direction = 0f)
        } else {
            // 近いほうの端から、とことこ歩いてくる
            val fromLeft = seat.at.x + side / 2 < windowWidth / 2
            Trip(Offset(if (fromLeft) -side else windowWidth, seat.at.y), side, seat, walking = true, direction = if (fromLeft) 1f else -1f)
        }
    }

    internal fun leave(seat: Seat) {
        seats -= seat
        if (trip?.to === seat) trip = null
        if (current !== seat) return
        // 戻る操作を途中でやめたときなど、前の画面が残っていれば、そこにいることにする
        current = seats.lastOrNull()?.also { it.empty = false }
        if (current == null && seat.placed) {
            left = seat
            leftAt = SystemClock.uptimeMillis()
        }
    }

    internal fun arrived(done: Trip) {
        done.to.empty = false
        if (trip === done) trip = null
    }

    /** 歩いてくるあいだの足どり */
    internal fun walkOf(seat: Seat): Float = trip?.takeIf { it.to === seat && it.walking }?.let { it.direction * (1f - it.progress * it.progress) } ?: 0f

    private companion object {
        const val RECENT_MILLIS = 1_000L
    }
}

internal val LocalTraveler = staticCompositionLocalOf<TomoshibiTraveler?> { null }

/** この中の画面を行き来するとき、ともしびが居場所から居場所へ移動する */
@Composable
fun TravelLayer(modifier: Modifier = Modifier, contentAlignment: Alignment = Alignment.TopStart, content: @Composable BoxScope.() -> Unit) {
    val traveler = remember { TomoshibiTraveler() }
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
                Canvas(Modifier.matchParentSize()) { drawTraveler(trip, origin[0], sketch) }
            }
        }
    }
}

private fun DrawScope.drawTraveler(trip: Trip, origin: Offset, sketch: TomoshibiSketch) {
    val p = trip.progress
    // 行き先はスクロールで動くことがあるので、毎回いまの位置を見る
    val at = trip.from + (trip.to.at - trip.from) * p - origin
    val side = trip.fromSide + (trip.to.side - trip.fromSide) * p
    if (side <= 0f) return
    inset(at.x, at.y, size.width - at.x - side, size.height - at.y - side) {
        // 横のずれは、位置のほうに含めてある
        drawTomoshibi(trip.to.controller.pose.copy(shift = 0f), sketch)
    }
}
