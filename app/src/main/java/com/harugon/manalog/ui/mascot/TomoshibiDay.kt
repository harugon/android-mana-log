package com.harugon.manalog.ui.mascot

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import com.harugon.manalog.domain.logic.Bond
import com.harugon.manalog.domain.logic.HomeLife
import com.harugon.manalog.domain.logic.MascotHabit
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.logic.StudyTimer
import com.harugon.manalog.domain.logic.StudyTimerState
import com.harugon.manalog.domain.logic.TimerCheer
import com.harugon.manalog.ui.StatsBundle

/**
 * いまの、ともしびの様子。アプリの中のともしびは一匹なので、どの画面でもこれをもとに過ごし方を決める
 * （ホームで本を読んでいたら、カレンダーへもその続きを持ってくる）。
 */
@Immutable
internal data class TomoshibiDay(
    val scene: HomeLife.Scene,
    /** ホームでの過ごし方 */
    val atHome: MascotHabit?,
    /** ほかの画面での過ごし方 */
    val along: MascotHabit?,
    val bond: Bond,
) {
    companion object {
        fun of(s: StatsBundle, mood: MascotMood, timer: StudyTimerState?): TomoshibiDay {
            val timing = TimerCheer.scene(timer?.let { StudyTimer.normalize(it, s.now).first })
            val scene = HomeLife.scene(s.hourOfDay, mood, timing)
            val studying = TimerCheer.habit(timing, ((timer?.phaseElapsed(s.now) ?: 0) / 60_000).toInt())
            return TomoshibiDay(
                scene = scene,
                atHome = if (scene == HomeLife.Scene.TOGETHER) studying else HomeLife.habit(scene),
                along = HomeLife.along(scene, studying),
                bond = Bond.of(s.memories.daysTogether),
            )
        }
    }
}

/** 画面のいちばん外側で決めた、いまの様子（初期設定など、決められないところでは null） */
internal val LocalTomoshibiDay = compositionLocalOf<TomoshibiDay?> { null }
