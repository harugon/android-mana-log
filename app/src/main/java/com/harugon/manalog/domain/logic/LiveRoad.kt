package com.harugon.manalog.domain.logic

/**
 * 学習セッションの通知（Live Update）に出す「学習ロード」。今日の目標をゴールにして、ともしびがバーの上を進む。
 *
 * 通知はアプリが更新したときしか動かないので、「あと○分」の表示が変わる時刻（[nextStepMillis]）に合わせて進める。
 */
object LiveRoad {
    /** 道のりの長さと、節目（25%・50%・75%） */
    const val LENGTH = 1_000
    val MILESTONES = listOf(250, 500, 750)

    private const val DEPART_MILLIS = 2 * 60_000L

    /** これより先は、あと少し */
    private const val ALMOST = 800

    /** 残りがこの分数までは1分ごと、それより長いあいだは5分ごとに進む */
    private const val FINE_MINUTES = 15
    private const val COARSE_STEP = 5

    enum class Scene {
        /** 元気に出発 */
        DEPART,

        /** 目標へ向かって歩く */
        WALK,

        /** ゴールが見えて、笑顔で励ます */
        ALMOST,

        /** お茶を飲んで待つ */
        RESTING,
    }

    data class View(val scene: Scene, val position: Int, val title: String, val text: String)

    /** @param sinceStartMillis 学習アプリを開いてからの時間 */
    fun of(running: Boolean, todaySeconds: Long, remainingSeconds: Long, sinceStartMillis: Long): View {
        val goal = (todaySeconds + remainingSeconds).coerceAtLeast(1)
        // 達成するまでは、ゴールの手前にいる
        val position = (todaySeconds * LENGTH / goal).toInt().coerceIn(0, LENGTH - 1)
        val left = left(remainingSeconds)
        val scene = when {
            !running -> Scene.RESTING
            position >= ALMOST -> Scene.ALMOST
            sinceStartMillis < DEPART_MILLIS -> Scene.DEPART
            else -> Scene.WALK
        }
        return when (scene) {
            Scene.DEPART -> View(scene, position, "学習中", "さあ、出発！$left、一緒に行こう。")
            Scene.WALK -> View(scene, position, "学習中", if (position >= 500) "半分を過ぎたよ。$left、いい調子！" else "$left、一緒にがんばろう！")
            Scene.ALMOST -> View(scene, position, "学習中", "ゴールが見えてきた！$left！")
            Scene.RESTING -> View(scene, position, "ひと休み中", "お茶を飲んで待ってるね。続きはいつでもどうぞ。")
        }
    }

    private fun left(remainingSeconds: Long): String {
        val m = shownMinutes(remainingSeconds)
        return if (m > FINE_MINUTES) "あと約${m}分" else "あと${m}分"
    }

    /** 表示する残りの分数（切り上げ） */
    fun shownMinutes(remainingSeconds: Long): Int {
        val m = ((remainingSeconds + 59) / 60).toInt().coerceAtLeast(1)
        return if (m <= FINE_MINUTES) m else (m + COARSE_STEP - 1) / COARSE_STEP * COARSE_STEP
    }

    /** 「あと○分」の表示が次に変わるまでの時間。最後は、ゴールに着くまで */
    fun nextStepMillis(remainingSeconds: Long): Long {
        val m = shownMinutes(remainingSeconds)
        val next = if (m <= FINE_MINUTES) m - 1 else m - COARSE_STEP
        return ((remainingSeconds - next * 60L) * 1_000 + MARGIN_MILLIS).coerceAtLeast(MIN_STEP_MILLIS)
    }

    private const val MARGIN_MILLIS = 2_000L
    private const val MIN_STEP_MILLIS = 15_000L
}
