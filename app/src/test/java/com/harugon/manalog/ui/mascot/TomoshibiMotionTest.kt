package com.harugon.manalog.ui.mascot

import com.harugon.manalog.domain.logic.Bond
import com.harugon.manalog.domain.logic.Idleness
import com.harugon.manalog.domain.logic.Manner
import com.harugon.manalog.domain.logic.MascotHabit
import com.harugon.manalog.domain.logic.MascotMood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.IEEErem
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/** ともしびの形と動きの確認。見た目のなめらかさを、数値で保証できる範囲で確かめる */
class TomoshibiMotionTest {

    private val frame = 1f / 60f

    /** すべての表情で、自分からの動き・タップ・くすぐり・お祝い・歩きを混ぜて動かし、1コマごとに調べる */
    private fun play(seconds: Float = 16f, check: (MascotMood, Float, TomoshibiPose) -> Unit) {
        for (mood in MascotMood.entries) {
            val motion = TomoshibiMotion(mood, seed = mood.ordinal)
            var t = 0f
            var i = 0
            while (t < seconds) {
                when (i) {
                    60 -> motion.poke()
                    75, 90, 100, 112 -> motion.tickle() // 動いている途中で割り込む
                    150, 170 -> motion.celebrate()
                    300 -> motion.walk = 1f
                    360 -> motion.walk = -1f
                    420 -> motion.walk = 0f
                    440 -> motion.talk(24)
                }
                motion.advance(frame)
                check(mood, t, motion.pose)
                t += frame
                i++
            }
        }
    }

    /** すべての過ごし方の途中で、なでる・つぶす・持ち上げる・落とす・転がす・ハイタッチ・駆け寄るを混ぜて動かす */
    private fun touch(seconds: Float = 24f, check: (String, Float, TomoshibiPose) -> Unit) {
        val cases = MascotHabit.entries.map { MascotMood.IDLE to it } + (MascotMood.IDLE to null) + (MascotMood.CELEBRATE to MascotHabit.OFFER) + (MascotMood.SLEEPY to MascotHabit.READ)
        cases.forEachIndexed { index, (mood, habit) ->
            val motion = TomoshibiMotion(mood, seed = 40 + index)
            motion.habit = habit
            var t = 0f
            var i = 0
            while (t < seconds) {
                when (i) {
                    120 -> motion.press()
                    160 -> motion.unpress()
                    in 200..260 -> motion.pet(if (i % 40 < 20) 1f else -1f)
                    300 -> motion.press()
                    330 -> motion.grab(10f, 70f)
                    in 331..400 -> motion.drag(10f + 90f * kotlin.math.sin(i * 0.2f), 70f + (i - 330) * 2f)
                    401 -> motion.drop()
                    415 -> motion.grab(0f, 40f) // 落ちている途中でつかむ
                    430 -> motion.drop()
                    620 -> motion.flick(1f)
                    650 -> motion.highFive(-1f)
                    760 -> motion.flick(-1f)
                    900 -> motion.watch(1f, 0.8f)
                    960 -> motion.watch(-1f, -1f)
                    1000 -> motion.unwatch()
                    1010 -> motion.habit = MascotHabit.TEA
                    1100 -> motion.habit = habit
                    1160 -> motion.arrive()
                    1270 -> motion.play(TouchActs.WAKE)
                }
                motion.advance(frame)
                check("$mood/$habit", t, motion.pose)
                t += frame
                i++
            }
            assertEquals("元の場所へ戻ること（$mood/$habit）", 0f, motion.pose.shift, 1f)
            assertEquals(0f, motion.pose.lift, 14f)
        }
    }

    @Test
    fun outlineKeepsCurvatureContinuousInEveryPose() {
        val rig = TomoshibiRig()
        val a = FloatArray(8)
        val b = FloatArray(8)
        val check = { mood: Any, t: Float, pose: TomoshibiPose ->
            rig.solve(pose)
            for (loop in listOf(rig.body, rig.core, rig.armLeft, rig.armRight)) {
                for (i in 0 until loop.size) {
                    loop.cubic(i, a)
                    loop.cubic((i + 1) % loop.size, b)
                    // 終わりと始まりの、位置・1階微分・2階微分がそろう → 向きも曲率もつながる
                    for (k in 0..1) {
                        val at = "$mood t=$t 点$i"
                        assertEquals(at, a[6 + k], b[k], 1e-2f)
                        assertEquals(at, a[6 + k] - a[4 + k], b[2 + k] - b[k], 1e-2f)
                        assertEquals(at, a[6 + k] - 2 * a[4 + k] + a[2 + k], b[4 + k] - 2 * b[2 + k] + b[k], 2e-2f)
                    }
                }
            }
        }
        play(check = check)
        touch(check = check)
    }

    @Test
    fun outlineNeverCrossesItself() {
        val rig = TomoshibiRig()
        val c = FloatArray(8)
        val per = 5
        val x = FloatArray(rig.body.size * per)
        val y = FloatArray(rig.body.size * per)
        val check = { mood: Any, t: Float, pose: TomoshibiPose ->
            rig.solve(pose)
            for (i in 0 until rig.body.size) {
                rig.body.cubic(i, c)
                for (j in 0 until per) {
                    val u = j / per.toFloat()
                    val v = 1 - u
                    x[i * per + j] = v * v * v * c[0] + 3 * v * v * u * c[2] + 3 * v * u * u * c[4] + u * u * u * c[6]
                    y[i * per + j] = v * v * v * c[1] + 3 * v * v * u * c[3] + 3 * v * u * u * c[5] + u * u * u * c[7]
                }
            }
            assertFalse("$mood t=$t で輪郭が交わっている: $pose", crosses(x, y))
        }
        play(check = check)
        touch(check = check)
    }

    private fun crosses(x: FloatArray, y: FloatArray): Boolean {
        val n = x.size
        fun side(a: Int, b: Int, c: Int) = (x[b] - x[a]) * (y[c] - y[a]) - (y[b] - y[a]) * (x[c] - x[a])
        for (i in 0 until n) for (j in i + 2 until n) {
            if (i == 0 && j == n - 1) continue
            val i2 = i + 1
            val j2 = (j + 1) % n
            if (side(i, i2, j) * side(i, i2, j2) < 0 && side(j, j2, i) * side(j, j2, i2) < 0) return true
        }
        return false
    }

    @Test
    fun nothingJumpsBetweenFrames() {
        val rig = TomoshibiRig()
        val last = arrayOfNulls<FloatArray>(MascotMood.entries.size)
        var worst = 0f
        play { mood, t, pose ->
            rig.solve(pose)
            val now = rig.body.x + rig.body.y.map { it + pose.lift }.toFloatArray()
            last[mood.ordinal]?.let { before ->
                val n = rig.body.size
                for (i in 0 until n) {
                    val d = hypot(now[i] - before[i], now[i + n] - before[i + n])
                    worst = max(worst, d)
                    assertTrue("$mood t=$t 点$i が1コマで $d 動いた", d < 22f)
                }
            }
            last[mood.ordinal] = now
        }
        assertTrue("動いていること", worst > 3f)
    }

    @Test
    fun sameMotionAtAnyRefreshRate() {
        fun run(hz: Int): TomoshibiPose {
            val motion = TomoshibiMotion(MascotMood.CHEER, seed = 5)
            repeat(hz / 2) { motion.advance(1f / hz) }
            motion.celebrate()
            repeat(hz * 7 / 10) { motion.advance(1f / hz) }
            return motion.pose
        }
        val slow = run(60)
        val fast = run(120)
        assertEquals(slow.lift, fast.lift, 0.5f)
        assertEquals(slow.stretch, fast.stretch, 0.01f)
        assertEquals(slow.turn, fast.turn, 0.02f)
        assertEquals(slow.tip, fast.tip, 0.02f)
    }

    @Test
    fun celebrateLeavesTheGroundTurnsAroundAndComesBack() {
        val motion = TomoshibiMotion(MascotMood.CELEBRATE, seed = 1).apply { calm = true }
        repeat(60) { motion.advance(frame) }
        motion.celebrate()
        var highest = 0f
        var lowest = 1f
        var back = false
        repeat(180) {
            motion.advance(frame)
            highest = max(highest, motion.pose.lift)
            lowest = minOf(lowest, motion.pose.stretch)
            if (kotlin.math.cos(motion.pose.turn) < -0.9f) back = true
        }
        assertTrue("跳ぶこと: $highest", highest > 50f)
        assertTrue("しゃがむこと: $lowest", lowest < 0.85f)
        assertTrue("後ろを向くこと", back)
        assertEquals("地面に戻ること", 0f, motion.pose.lift, 0.01f)
        assertTrue("正面に戻ること", kotlin.math.cos(motion.pose.turn) > 0.9f)
    }

    @Test
    fun calmOnlyBreathesAndBlinks() {
        for (mood in listOf(MascotMood.IDLE, MascotMood.SLEEPY)) {
            val motion = TomoshibiMotion(mood, seed = 2).apply { calm = true }
            val rest = TomoshibiPose.still(mood)
            var breathing = 0f
            repeat(60 * 40) {
                motion.advance(frame)
                val p = motion.pose
                assertEquals(0f, p.lift, 0.01f)
                assertEquals(rest.stretch, p.stretch, 0.05f)
                assertEquals(rest.armRight, p.armRight, 2f)
                breathing = max(breathing, abs(p.stretch - rest.stretch))
            }
            assertTrue("息をしていること", breathing > 0.01f)
        }
    }

    @Test
    fun staysAsleepAtNight() {
        val motion = TomoshibiMotion(MascotMood.SLEEPY, seed = 4)
        repeat(60 * 40) {
            if (it % 200 == 0) motion.poke()
            motion.advance(frame)
            assertTrue("目を見開かないこと", motion.pose.eyeLeft < 0.6f)
            assertEquals("跳ねないこと", 0f, motion.pose.lift, 0.01f)
        }
    }

    @Test
    fun changingMoodStartsFromTheCurrentFace() {
        val motion = TomoshibiMotion(MascotMood.SLEEPY, seed = 3).apply { calm = true }
        repeat(60) { motion.advance(frame) }
        val before = motion.pose
        motion.mood = MascotMood.CHEER
        motion.advance(frame)
        assertEquals(before.stretch, motion.pose.stretch, 0.02f)
        assertEquals(before.mouthOpen, motion.pose.mouthOpen, 0.08f)
        repeat(90) { motion.advance(frame) }
        assertEquals(TomoshibiPose.still(MascotMood.CHEER).mouthOpen, motion.pose.mouthOpen, 0.05f)
    }

    @Test
    fun touchedMotionNeverJumps() {
        val rig = TomoshibiRig()
        var lastCase = ""
        var last: FloatArray? = null
        touch { case, t, pose ->
            rig.solve(pose)
            val now = rig.body.x.map { it + pose.shift }.toFloatArray() + rig.body.y.map { it + pose.lift }.toFloatArray()
            last?.takeIf { case == lastCase }?.let { before ->
                val n = rig.body.size
                // 指で運ばれているあいだは、指の速さで動く
                for (i in 0 until n) {
                    val d = hypot(now[i] - before[i], now[i + n] - before[i + n])
                    assertTrue("$case t=$t 点$i が1コマで $d 動いた", d < 34f)
                }
            }
            last = now
            lastCase = case
        }
    }

    @Test
    fun habitBringsOutAPropAndPutsItAwayWhenLifted() {
        for (habit in listOf(MascotHabit.READ, MascotHabit.WRITE, MascotHabit.TEA)) {
            val motion = TomoshibiMotion(MascotMood.IDLE, seed = 1).apply { calm = true }
            motion.habit = habit
            repeat(120) { motion.advance(frame) }
            assertEquals(Habits.of(habit).prop, motion.pose.prop)
            assertEquals(1f, motion.pose.propScale, 0.05f)
            assertTrue("手を前に回すこと", motion.pose.hold > 0.95f && motion.pose.armLeft < -100f)
            motion.grab(0f, 60f)
            motion.drag(0f, 120f)
            repeat(60) { motion.advance(frame) }
            assertEquals("片づけること", 0f, motion.pose.propScale, 0.05f)
            assertEquals("持ち上がること", 60f, motion.pose.lift, 3f)
            val before = motion.landings
            motion.drop()
            var bounced = false
            repeat(90) {
                motion.advance(frame)
                if (motion.landings == before + 1 && motion.pose.lift > 2f) bounced = true
            }
            assertEquals("弾んで、2回地面につくこと", before + 2, motion.landings)
            assertTrue(bounced)
            repeat(60 * 4) { motion.advance(frame) }
            assertEquals("続きを始めること", 1f, motion.pose.propScale, 0.05f)
        }
    }

    @Test
    fun wakingStartsAsleepFromTheFirstFrame() {
        val motion = TomoshibiMotion(MascotMood.IDLE, seed = 1).apply { calm = true }
        motion.wake()
        motion.advance(0.001f)
        assertTrue("眠っている姿から始まること", motion.pose.eyeLeft < 0.05f && motion.pose.snooze > 0.9f && motion.pose.stretch < 0.96f)
        var arms = -90f
        repeat(60 * 6) {
            motion.advance(frame)
            arms = max(arms, motion.pose.armLeft)
        }
        assertTrue("のびをすること", arms > 40f)
        assertEquals("目が覚めること", 0f, motion.pose.snooze, 0.01f)
    }

    @Test
    fun leapLeavesTheGroundWhileMoving() {
        for (side in listOf(-1f, 1f)) {
            val motion = TomoshibiMotion(MascotMood.IDLE, seed = 3).apply { calm = true }
            motion.advance(frame)
            motion.leap(side)
            var t = 0f
            var top = 0f
            while (t < 2f) {
                motion.advance(frame)
                t += frame
                top = max(top, motion.pose.lift)
                if (t > TouchActs.LEAP_AT + 0.05f && t < TouchActs.LEAP_AT + TouchActs.LEAP_FLIGHT - 0.05f) {
                    assertTrue("移動しているあいだは浮いていること（t=$t）", motion.pose.lift > 2f)
                }
            }
            assertTrue("高く跳ぶこと", top > 50f)
            assertEquals("着地していること", 0f, motion.pose.lift, 0.5f)
        }
    }

    @Test
    fun rollingTurnsOnceAndWalksBack() {
        for (side in listOf(-1f, 1f)) {
            val motion = TomoshibiMotion(MascotMood.IDLE, seed = 1).apply { calm = true; roomLeft = 200f; roomRight = 200f }
            motion.flick(side)
            var farthest = 0f
            var upsideDown = false
            repeat(80) {
                motion.advance(frame)
                farthest = max(farthest, motion.pose.shift * side)
                if (kotlin.math.cos(motion.pose.roll * kotlin.math.PI / 180) < -0.9) upsideDown = true
            }
            assertTrue("転がって進むこと: $farthest", farthest > 100f)
            assertTrue("さかさまになること", upsideDown)
            assertEquals("起き上がること", 1.0, kotlin.math.cos(motion.pose.roll * kotlin.math.PI / 180), 0.01)
            repeat(60 * 8) { motion.advance(frame) }
            assertEquals("戻ってくること", 0f, motion.pose.shift, 1f)
        }
    }

    @Test
    fun pettingClosesEyesAndBringsHearts() {
        val motion = TomoshibiMotion(MascotMood.IDLE, seed = 1).apply { calm = true }
        repeat(90) {
            motion.pet(1f)
            motion.advance(frame)
        }
        assertTrue("目を閉じること", motion.pose.eyeLeft < 0.05f && motion.pose.eyeSmile > 0.95f)
        assertTrue("手のほうへ寄ること", motion.pose.lean > 0.05f)
        assertTrue("ハートが出ること", motion.pose.love > 0.8f)
        repeat(60 * 3) { motion.advance(frame) }
        assertEquals("落ち着くこと", 0f, motion.pose.love, 0.02f)
    }

    @Test
    fun looksTowardTheFinger() {
        val motion = TomoshibiMotion(MascotMood.IDLE, seed = 1)
        motion.habit = MascotHabit.READ
        repeat(60) { motion.advance(frame) }
        motion.watch(1f, 1f)
        repeat(60) { motion.advance(frame) }
        assertTrue("右上を見ること", motion.pose.lookX > 0.8f && motion.pose.lookY > 0.8f && motion.pose.turn > 0.2f)
        motion.watch(-1f, 0f)
        repeat(60) { motion.advance(frame) }
        assertTrue("左を見ること", motion.pose.lookX < -0.8f && motion.pose.turn < -0.2f)
        // 集中しているときは、気を取られない
        motion.calm = true
        repeat(90) { motion.advance(frame) }
        assertTrue(abs(motion.pose.turn) < 0.05f)
    }

    @Test
    fun sleepingOneIsNotWokenByTouch() {
        val motion = TomoshibiMotion(MascotMood.SLEEPY, seed = 1)
        val touches = listOf<(TomoshibiMotion) -> Unit>(
            { it.press() }, { it.unpress() }, { it.flick(1f) }, { it.highFive(1f) }, { it.grab(0f, 50f); it.drag(0f, 90f) }, { it.drop() },
            { it.pet(1f) }, { it.arrive() }, { it.wake() }, { it.watch(1f, 1f) },
        )
        repeat(60 * 30) {
            if (it % 90 == 0) touches[it / 90 % touches.size](motion)
            motion.advance(frame)
            assertTrue("目を見開かないこと", motion.pose.eyeLeft < 0.6f)
        }
    }

    @Test
    fun interruptionKeepsTheMomentum() {
        val dt = 1f / 240f
        // 回りながら跳び上がっている途中で、つつかれる
        for (at in listOf(0.35f, 0.42f, 0.5f)) {
            val motion = TomoshibiMotion(MascotMood.IDLE, seed = 1).apply { calm = true }
            repeat(240) { motion.advance(dt) }
            motion.celebrate()
            repeat((at / dt).toInt()) { motion.advance(dt) }
            val a = motion.pose
            motion.advance(dt)
            val b = motion.pose
            motion.poke()
            motion.advance(dt)
            val c = motion.pose
            // 次の演技に引かれて遅くなるが、急に止まったり、逆に戻ったりはしない
            val turning = (b.turn - a.turn) / dt
            val rising = (b.lift - a.lift) / dt
            assertTrue("回っていること: $turning", turning > 5f)
            // 一回転した分は、同じ向きとみなす
            val turned = (c.turn - b.turn).IEEErem(2 * kotlin.math.PI.toFloat()) / dt
            assertTrue("回る勢いが続くこと（$at 秒）: $turning → $turned", turned > turning * 0.5f)
            // いちばん高いところの近くでは、もう上がる勢いがない
            if (rising > 100f) assertTrue("跳ぶ勢いが続くこと（$at 秒）: $rising → ${(c.lift - b.lift) / dt}", (c.lift - b.lift) / dt > rising * 0.4f)
        }
    }

    @Test
    fun looksWhereItIsGoingBeforeWalking() {
        var walks = 0
        for (seed in 1..8) {
            val motion = TomoshibiMotion(MascotMood.IDLE, seed = seed).apply { roomLeft = 150f; roomRight = 150f; roam = 120f }
            var last = 0f
            var moving = false
            repeat(60 * 40) {
                motion.advance(frame)
                val speed = (motion.pose.shift - last) / frame
                last = motion.pose.shift
                // 歩き出したとき、もう行き先を見ている
                if (!moving && abs(speed) > 6f) {
                    moving = true
                    walks++
                    assertTrue("seed=$seed ${it * frame}秒 速さ $speed 視線 ${motion.pose.lookX}", motion.pose.lookX * kotlin.math.sign(speed) > 0.5f)
                } else if (abs(speed) < 0.5f) moving = false
            }
        }
        assertTrue("歩くこと: $walks", walks > 8)
    }

    @Test
    fun leansIntoTheWalkAndBackWhenStopping() {
        fun lean(motion: TomoshibiMotion, seconds: Float): List<Float> = List((seconds / frame).toInt()) {
            motion.advance(frame)
            motion.pose.lean
        }
        val motion = TomoshibiMotion(MascotMood.IDLE, seed = 1).apply { calm = true }
        motion.advance(frame)
        motion.walk = 1f
        val start = lean(motion, 0.6f).max()
        val steady = lean(motion, 2f).takeLast(20).average().toFloat()
        motion.walk = 0f
        val stop = lean(motion, 1f).min()
        assertTrue("歩き出しは前のめり: $start > $steady", start > steady + 0.03f)
        assertTrue("止まるときは後ろへ: $stop", stop < -0.02f)
    }

    /** [seconds] 秒のうち、[Tempo] ごとに描いたコマ数 */
    private fun drawn(motion: TomoshibiMotion, hz: Int, seconds: Float, sizeDp: Float = 168f, each: (Tempo) -> Unit = {}): IntArray {
        val counts = IntArray(Tempo.entries.size)
        val vsync = 1_000_000_000L / hz
        var elapsed = 0L
        repeat((seconds * hz).toInt()) {
            elapsed += vsync
            val tempo = Tempo.of(motion.haste * sizeDp / TOMOSHIBI_SPAN)
            each(tempo)
            if (elapsed >= tempo.minNanos) {
                motion.advance(elapsed / 1e9f)
                elapsed = 0
                counts[tempo.ordinal]++
            }
        }
        return counts
    }

    @Test
    fun drawsFinelyWhileMovingAndRestsWhenStill() {
        // 集中しているあいだは、ほとんど間引く
        val quiet = TomoshibiMotion(MascotMood.IDLE, seed = 2).apply { calm = true }
        drawn(quiet, 120, 2f)
        val still = drawn(quiet, 120, 30f)
        assertTrue("落ち着いているときは間引くこと: ${still.toList()}", still.sum() < 30 * 48)

        // 跳んでいるあいだは、画面の更新ごとに描く
        for (hz in listOf(60, 90, 120)) {
            val motion = TomoshibiMotion(MascotMood.IDLE, seed = 2).apply { calm = true }
            drawn(motion, hz, 2f)
            motion.celebrate()
            val jump = drawn(motion, hz, 1f)
            assertEquals("${hz}Hz", hz, jump[Tempo.FULL.ordinal])
        }
    }

    @Test
    fun blinksAreNeverDrawnAtTheSlowRate() {
        val motion = TomoshibiMotion(MascotMood.IDLE, seed = 2).apply { calm = true }
        drawn(motion, 120, 1f)
        var blinks = 0
        drawn(motion, 120, 30f) { tempo ->
            if (motion.pose.eyeLeft < 0.95f) {
                blinks++
                assertTrue("まばたきの途中で間引いている", tempo != Tempo.REST)
            }
        }
        assertTrue(blinks > 20)
    }

    @Test
    fun napsWhenLeftAloneAndNoticesATouch() {
        val motion = TomoshibiMotion(MascotMood.CHEER, seed = 3)
        motion.habit = MascotHabit.READ
        repeat(4 * 60) { motion.advance(frame) }
        assertEquals(TomoshibiProp.BOOK, motion.pose.prop)

        motion.idleness = Idleness.NAPPING
        var snoozed = false
        repeat(12 * 60) {
            motion.advance(frame)
            snoozed = snoozed || motion.pose.snooze > 0.5f
        }
        assertTrue("うとうとする", snoozed)
        assertEquals("本は片づける", TomoshibiProp.NONE, motion.pose.prop)

        motion.idleness = Idleness.AWAKE
        repeat(5 * 60) { motion.advance(frame) }
        assertEquals("起きたら、読んでいた本に戻る", TomoshibiProp.BOOK, motion.pose.prop)
        assertTrue(motion.pose.snooze < 0.05f)
    }

    @Test
    fun staysAwakeWhileStudyingTogether() {
        val motion = TomoshibiMotion(MascotMood.IDLE, seed = 3)
        motion.calm = true
        motion.habit = MascotHabit.WRITE
        motion.idleness = Idleness.NAPPING
        repeat(6 * 60) {
            motion.advance(frame)
            assertEquals(MascotHabit.WRITE, motion.habit)
            assertEquals(0f, motion.pose.snooze, 0.01f)
        }
    }

    @Test
    fun pointsWithTheNearerHandAndLooksBackAtYou() {
        for (side in listOf(-1f, 1f)) {
            val motion = TomoshibiMotion(MascotMood.IDLE, seed = 5)
            repeat(30) { motion.advance(frame) }
            motion.point(side, -0.9f)
            repeat(60) { motion.advance(frame) }
            var toChart = false
            var toYou = false
            repeat(9 * 60) {
                motion.advance(frame)
                val pose = motion.pose
                val arm = if (side < 0) pose.armLeft else pose.armRight
                assertTrue("腕を横に上げ続ける（$arm）", arm in -20f..8f)
                assertTrue("近いほうの手で棒を持つ（${pose.stick}）", pose.stick * side > 0.8f)
                assertTrue("棒は斜め下のグラフへ（${pose.stickAngle}）", pose.stickAngle in -48f..-36f)
                if (pose.lookX * side > 0.5f && pose.lookY < -0.3f) toChart = true
                if (abs(pose.lookX) < 0.1f) toYou = true
            }
            assertTrue("グラフを見る", toChart)
            assertTrue("ときどき、こちらも見る", toYou)
            motion.unpoint()
            repeat(3 * 60) { motion.advance(frame) }
            assertEquals("話し終えたら棒をしまう", 0f, motion.pose.stick, 0.01f)
        }
    }

    @Test
    fun carriesOnReadingFromTheSamePlaceOnTheNextScreen() {
        fun reader(seconds: Int) = TomoshibiMotion(MascotMood.CHEER, seed = 1).also {
            it.calm = true
            it.habit = MascotHabit.READ
            repeat(seconds * 60) { _ -> it.advance(frame) }
        }
        val home = reader(10)
        val next = TomoshibiMotion(MascotMood.CHEER, seed = 2).also {
            it.calm = true
            it.habit = MascotHabit.READ
        }
        next.adopt(home)
        repeat(30) {
            home.advance(frame)
            next.advance(frame)
        }
        assertEquals("めくったページの続きから", home.pose.propPhase, next.pose.propPhase, 0.02f)
        assertTrue(home.pose.propPhase > 0.5f)
    }

    /** 話しかけられてから、返事を待ち、日常に戻るまでを通しで動かす */
    private fun conversation(seed: Int, bond: Bond = Bond.FRIEND, each: (phase: String, TomoshibiMotion) -> Unit) {
        val motion = TomoshibiMotion(MascotMood.CHEER, seed)
        motion.bond = bond
        motion.habit = MascotHabit.READ
        motion.answerAt(0.6f, -0.8f)
        fun run(phase: String, seconds: Float) = repeat((seconds / frame).toInt()) {
            motion.advance(frame)
            each(phase, motion)
        }
        run("日常", 4f)
        motion.poke()
        run("気づく", Manner.NOTICE_MILLIS / 1000f + 0.03f)
        motion.ponder()
        run("考える", Manner.thinkMillis(asks = true) / 1000f)
        motion.tell(14, Manner.Gesture.ASK)
        motion.waiting = true
        run("待つ", 12f)
        motion.waiting = false
        run("戻る", 6f)
    }

    @Test
    fun conversationFlowsFromNoticingToDailyLife() {
        for (seed in 1..4) {
            val seen = HashSet<String>()
            var last: TomoshibiPose? = null
            conversation(seed) { phase, motion ->
                val p = motion.pose
                when (phase) {
                    "日常" -> if (p.prop == TomoshibiProp.BOOK && p.propScale > 0.9f) seen += "本を読む"
                    "気づく" -> if (p.lift > 5f) seen += "小さく跳ねる"
                    "考える" -> if (p.lookY > 0.6f) seen += "上を見て考える"
                    "待つ" -> {
                        if (p.far < -0.12f && p.propScale < 0.05f) seen += "本を置いて近づく"
                        if (p.lookX > 0.35f && p.lookY < -0.5f) seen += "ボタンを見る"
                        if (abs(p.lookX) < 0.1f && abs(p.lookY) < 0.3f) seen += "こちらを見る"
                        assertTrue("待っているあいだは眠らない", p.snooze < 0.01f)
                    }
                }
                last = p
            }
            assertEquals(
                "seed=$seed",
                setOf("本を読む", "小さく跳ねる", "上を見て考える", "本を置いて近づく", "ボタンを見る", "こちらを見る"), seen,
            )
            assertTrue("読書に戻る", last!!.prop == TomoshibiProp.BOOK && last!!.propScale > 0.9f)
            assertEquals("もとの場所へ下がる", 0f, last!!.far, 0.01f)
        }
    }

    @Test
    fun conversationNeverJumpsOrBreaksTheOutline() {
        val rig = TomoshibiRig()
        for (bond in Bond.entries) for (seed in 1..3) {
            var last: FloatArray? = null
            conversation(seed, bond) { phase, motion ->
                val pose = motion.pose
                rig.solve(pose)
                val now = rig.body.x.map { it + pose.shift }.toFloatArray() + rig.body.y.map { it + pose.lift }.toFloatArray()
                last?.let { before ->
                    val n = rig.body.size
                    for (i in 0 until n) {
                        val d = hypot(now[i] - before[i], now[i + n] - before[i + n])
                        assertTrue("$bond seed=$seed $phase 点$i が1コマで $d 動いた", d < 20f)
                    }
                }
                last = now
                assertFalse("$phase で輪郭が交わった", crosses(rig.body.x, rig.body.y))
            }
        }
    }

    @Test
    fun gesturesWaitForLandingAndKeepOutOfTheWay() {
        // 跳んでいるあいだは、身振りで空中の姿勢を崩さない
        val flying = TomoshibiMotion(MascotMood.IDLE, seed = 1)
        flying.leap(3f)
        repeat(15) { flying.advance(frame) }
        assertTrue(flying.busy)
        val lift = flying.pose.lift
        flying.tell(10, Manner.Gesture.CHEER)
        flying.advance(frame)
        assertTrue("跳び続ける", flying.pose.lift > lift * 0.7f)
        repeat(40) { flying.advance(frame) }
        assertFalse(flying.busy)

        // 集中しているとき・眠っているときは、身振りをしない
        for (quiet in listOf(TomoshibiMotion(MascotMood.IDLE, seed = 1).apply { calm = true }, TomoshibiMotion(MascotMood.SLEEPY, seed = 1))) {
            repeat(30) { quiet.advance(frame) }
            quiet.ponder()
            quiet.tell(10, Manner.Gesture.CHEER)
            quiet.waiting = true
            repeat(60) {
                quiet.advance(frame)
                assertTrue(quiet.pose.lift < 1f && quiet.pose.armRight < 0f && quiet.pose.far > -0.01f)
            }
        }
    }

    @Test
    fun eyesMoveBeforeTheBodyWhenNoticing() {
        val motion = TomoshibiMotion(MascotMood.IDLE, seed = 1)
        repeat(240) { motion.advance(frame) }
        // 合間のしぐさと重ならないところから始める
        var guard = 0
        while (motion.pose.armRight > -35f && guard++ < 600) motion.advance(frame)
        val before = motion.pose
        motion.watch(0.9f, 0f)
        var eyes = -1
        var body = -1
        repeat(60) {
            motion.advance(frame)
            if (eyes < 0 && motion.pose.lookX > 0.5f) eyes = it
            if (body < 0 && motion.pose.turn - before.turn > 0.17f) body = it
        }
        assertTrue("目が先（$eyes）、体があと（$body）", eyes in 0 until body)
    }

    @Test
    fun keysPassThroughPointsWithoutOvershoot() {
        val keys = Keys(0f, 0f, 1f, 1f, 2f, 0.2f, 3f, 0.2f)
        assertEquals(1f, keys.at(1f), 1e-4f)
        assertEquals(0.2f, keys.at(2f), 1e-4f)
        var t = 0f
        while (t < 3f) {
            assertTrue(keys.at(t) in -1e-4f..1.0001f)
            t += 0.01f
        }
    }
}
