package com.harugon.manalog.notification

import android.graphics.Bitmap
import com.harugon.manalog.domain.logic.LiveRoad
import com.harugon.manalog.domain.logic.MascotHabit
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.ui.forest.ForestRenderer
import com.harugon.manalog.ui.forest.ForestScene
import com.harugon.manalog.ui.mascot.TomoshibiPose
import com.harugon.manalog.ui.mascot.still
import com.harugon.manalog.ui.mascot.waving

/** 通知に添える、ともしびの絵 */
internal object MascotIcon {
    private const val SIZE_PX = 256

    /** 進捗バーの上のともしびは、高さ20dp しかない。体だけを切り抜いて、いっぱいに見せる */
    private const val TRACKER_PX = 192
    private const val SOLID = 0xC0

    /** 光の輪など、頭の上の飾りまで入れると体が小さくなるので、バーの上ではここまでの姿にする */
    private const val TRACKER_LEVEL = 6

    private const val PICTURE_WIDTH = 900
    private const val PICTURE_HEIGHT = 450

    /** 森を大きめに描き、ともしびのまわりを切り出す */
    private const val PICTURE_ZOOM = 1.6f

    /** 通知の右側の大きなアイコン（MetricStyle では表示されない） */
    fun bitmap(level: Int, mood: MascotMood): Bitmap = bitmap(level, TomoshibiPose.still(mood, level))

    fun bitmap(level: Int, scene: LiveRoad.Scene): Bitmap = bitmap(
        level,
        when (scene) {
            LiveRoad.Scene.DEPART -> TomoshibiPose.waving(level)
            LiveRoad.Scene.WALK -> TomoshibiPose.still(MascotMood.CHEER, level)
            LiveRoad.Scene.ALMOST -> TomoshibiPose.still(MascotMood.CHEER, level).copy(eyeLeft = 0f, eyeRight = 0f, eyeSmile = 1f)
            LiveRoad.Scene.RESTING -> TomoshibiPose.still(MascotMood.IDLE, level, habit = MascotHabit.TEA)
        },
    )

    /** 進捗バーの上を進む姿。ゴール（右）を向いて歩く */
    fun tracker(level: Int, scene: LiveRoad.Scene): Bitmap = tracker(scene, level.coerceAtMost(TRACKER_LEVEL))

    private fun tracker(scene: LiveRoad.Scene, level: Int): Bitmap {
        val walking = TomoshibiPose.still(MascotMood.IDLE, level).copy(turn = 0.42f, lean = 0.12f, footRight = 9f, armLeft = -20f, armRight = -5f, glow = 0f)
        val pose = when (scene) {
            LiveRoad.Scene.DEPART -> walking.copy(armRight = 50f, mouthOpen = 0.7f)
            LiveRoad.Scene.WALK -> walking
            LiveRoad.Scene.ALMOST -> walking.copy(eyeLeft = 0f, eyeRight = 0f, eyeSmile = 1f, mouthOpen = 0.8f, armLeft = 40f, armRight = 50f)
            LiveRoad.Scene.RESTING -> TomoshibiPose.still(MascotMood.IDLE, level, habit = MascotHabit.TEA).copy(glow = 0f)
        }
        return trim(ForestRenderer.renderMascot(level, MascotMood.IDLE, TRACKER_PX, pose, zoom = ForestRenderer.fillZoom(level)))
    }

    /** 目標達成のお祝い：育てた森で喜ぶ、ともしびの大きな絵 */
    fun celebration(scene: ForestScene, level: Int): Bitmap {
        val w = (PICTURE_WIDTH * PICTURE_ZOOM).toInt()
        val h = (PICTURE_HEIGHT * PICTURE_ZOOM).toInt()
        val whole = ForestRenderer.render(scene, level, MascotMood.CELEBRATE, w, h)
        return Bitmap.createBitmap(whole, (w - PICTURE_WIDTH) / 2, h - PICTURE_HEIGHT, PICTURE_WIDTH, PICTURE_HEIGHT)
    }

    private fun bitmap(level: Int, pose: TomoshibiPose): Bitmap =
        ForestRenderer.renderMascot(level, MascotMood.IDLE, SIZE_PX, pose, zoom = ForestRenderer.fillZoom(level))

    /** まわりの余白と、うすい光や影を切り落とす */
    private fun trim(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.copy(Bitmap.Config.ARGB_8888, false).getPixels(px, 0, w, 0, 0, w, h)
        var left = w
        var top = h
        var right = -1
        var bottom = -1
        for (i in px.indices) if (px[i] ushr 24 >= SOLID) {
            val x = i % w
            val y = i / w
            if (x < left) left = x
            if (x > right) right = x
            if (y < top) top = y
            if (y > bottom) bottom = y
        }
        return if (right < left) source else Bitmap.createBitmap(source, left, top, right - left + 1, bottom - top + 1)
    }
}
