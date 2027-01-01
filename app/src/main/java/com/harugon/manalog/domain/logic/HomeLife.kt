package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.DayStats

/**
 * ホームでのともしびの暮らし。時間帯と今日の学習に合わせて、していることを決める。
 * 学習しなかった日も、弱ったり悲しんだりしない（いつもどおり過ごして待っている）。
 */
object HomeLife {
    enum class Scene {
        /** 朝：起きて、のびをする */
        MORNING,

        /** 昼：本を読む */
        READING,

        /** 夕方：森を散歩する */
        STROLL,

        /** 夜：ランタンを灯して、お茶を飲む */
        TEA,

        /** 夜ふけ：ランタンのそばで眠る */
        SLEEP,

        /** 目標を達成した日：全身で喜ぶ */
        PARTY,

        /** 勉強タイマーが動いている：いっしょに勉強する・休む */
        TOGETHER,
    }

    fun scene(hour: Int, mood: MascotMood, timer: TimerCheer.Scene = TimerCheer.Scene.IDLE): Scene = when {
        timer != TimerCheer.Scene.IDLE && timer != TimerCheer.Scene.DONE -> Scene.TOGETHER
        mood == MascotMood.CELEBRATE -> Scene.PARTY
        mood == MascotMood.SLEEPY -> Scene.SLEEP
        hour in 4..8 -> Scene.MORNING
        hour in 9..16 -> Scene.READING
        hour in 17..18 -> Scene.STROLL
        else -> Scene.TEA
    }

    fun habit(scene: Scene): MascotHabit? = when (scene) {
        Scene.READING -> MascotHabit.READ
        Scene.TEA -> MascotHabit.TEA
        Scene.MORNING, Scene.STROLL, Scene.SLEEP, Scene.PARTY, Scene.TOGETHER -> null
    }

    /**
     * しばらくさわられないとき、どのくらいで眠くなるか。いっしょに勉強しているあいだは眠らない
     * @param reading 文章や数字を読む画面か
     */
    fun pace(scene: Scene?, reading: Boolean = false): Idleness.Pace = when {
        scene == Scene.TOGETHER -> Idleness.Pace.NEVER
        reading -> Idleness.Pace.READING
        scene == Scene.TEA || scene == Scene.SLEEP -> Idleness.Pace.EVENING
        else -> Idleness.Pace.HOME
    }

    /**
     * ホーム以外の画面での過ごし方。ホームでの続きをしながら、ついてくる。
     * 眠る時間でも画面を見ているあいだは、うとうとしながら付き合う。
     */
    fun along(scene: Scene, timerHabit: MascotHabit? = null): MascotHabit? = when (scene) {
        Scene.SLEEP -> MascotHabit.DOZE
        Scene.TOGETHER -> timerHabit
        else -> habit(scene)
    }

    /** そばにランタンを灯すか */
    fun lantern(scene: Scene, hour: Int): Boolean = scene == Scene.SLEEP || hour >= 19 || hour < 4

    /** 会ったときの登場のしかた */
    enum class Entrance {
        /** もうそこにいる */
        NONE,

        /** 目を覚まして、のびをする */
        WAKE,

        /** 奥から駆けてくる */
        RUN_UP,
    }

    /**
     * ホームを開いたときの登場。朝いちばんは目を覚ますところから、しばらくぶりなら駆け寄ってくる。
     * @param lastVisit 前にホームを開いた時刻（初めてなら null）
     */
    fun entrance(scene: Scene, lastVisit: Long?, now: Long, sameDay: Boolean): Entrance = when {
        scene == Scene.SLEEP -> Entrance.NONE
        scene == Scene.MORNING && !sameDay -> Entrance.WAKE
        lastVisit == null || now - lastVisit >= AWAY_MILLIS -> Entrance.RUN_UP
        else -> Entrance.NONE
    }

    private const val AWAY_MILLIS = 3 * 60 * 60 * 1000L

    /** 今日の進み具合（0..1）。炎の輝きとまわりの明るさになる */
    fun radiance(today: DayStats): Float =
        if (today.achieved) 1f else 0.85f * (today.totalSeconds.toFloat() / today.progressGoalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)
}
