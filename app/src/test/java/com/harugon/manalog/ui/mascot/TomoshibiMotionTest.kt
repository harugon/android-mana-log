package com.harugon.manalog.ui.mascot

import com.harugon.manalog.domain.logic.MascotMood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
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

    @Test
    fun outlineKeepsCurvatureContinuousInEveryPose() {
        val rig = TomoshibiRig()
        val a = FloatArray(8)
        val b = FloatArray(8)
        play { mood, t, pose ->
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
    }

    @Test
    fun outlineNeverCrossesItself() {
        val rig = TomoshibiRig()
        val c = FloatArray(8)
        val per = 5
        val x = FloatArray(rig.body.size * per)
        val y = FloatArray(rig.body.size * per)
        play { mood, t, pose ->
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
