package com.harugon.manalog.domain.logic

/*
 * ともしびとのふれあい（タップの反応・勉強タイマーでの声かけ・目標のアドバイス）。
 * すべてテンプレートの文で、AI（Gemini Nano）は使わない。応援のひとことと同じく数字は入れない。
 */

/** ともしびを続けてタップしたときの反応（くすぐったがる） */
object MascotReactions {
    /** この間隔以内のタップを「続けてタップ」として数える */
    const val COMBO_WINDOW_MILLIS = 1_200L

    /** この回数から、くすぐったがる */
    const val TICKLE_FROM = 4

    /** この回数から、もっとはしゃぐ */
    const val GIGGLE_FROM = 7

    /** この回数で、くるっと回る（以降は5回ごと） */
    const val SPIN_AT = 10

    private val TICKLE = listOf("わっ、くすぐったいよ！", "えへへ、そんなにつつかないで〜", "ふふっ、元気をもらっちゃった！")
    private val GIGGLE = listOf("あははっ、もう降参〜！", "ぼくの炎、ゆらゆらしちゃう！", "くすぐり名人だね！")
    private val FINALE = listOf("そんなに構ってくれるなら、一緒に勉強しよっ！", "ぼくはもう満タン！次はきみの番だよ。")
    private val SLEEPY = listOf("むにゃ…いまは夜だよ…", "すやぁ…また明日あそぼうね…")

    /** 連続タップの回数（前回のタップから間が空いたら1に戻る） */
    fun nextCombo(previous: Int, lastTapAt: Long?, now: Long): Int =
        if (lastTapAt != null && now - lastTapAt in 0..COMBO_WINDOW_MILLIS) previous + 1 else 1

    /** 続けてタップしたときのひとこと。null のときは通常どおり次の応援のひとことにする */
    fun line(combo: Int, mood: MascotMood): String? = when {
        combo < TICKLE_FROM -> null
        mood == MascotMood.SLEEPY -> SLEEPY.cycle(combo - TICKLE_FROM)
        combo >= SPIN_AT -> FINALE.cycle(combo - SPIN_AT)
        combo >= GIGGLE_FROM -> GIGGLE.cycle(combo - GIGGLE_FROM)
        else -> TICKLE.cycle(combo - TICKLE_FROM)
    }

    /** くるっと回るか（夜は眠いので回らない） */
    fun shouldSpin(combo: Int, mood: MascotMood): Boolean =
        mood != MascotMood.SLEEPY && combo >= SPIN_AT && (combo - SPIN_AT) % 5 == 0

    /** テスト用：すべての文 */
    fun allLines(): List<String> = TICKLE + GIGGLE + FINALE + SLEEPY
}

/** 勉強タイマー画面の、ともしびのひとことと表情 */
object TimerCheer {
    enum class Scene { IDLE, FOCUS, BREAK, PAUSED, WAITING, DONE }

    private val IDLE_POMODORO = listOf("集中と休憩をくり返すと、長く続けやすいよ。", "準備ができたらスタート！ぼくも一緒にがんばるよ。")
    private val IDLE_COUNTDOWN = listOf("時間を決めると、集中しやすくなるよ。", "短めでも大丈夫。終わったら知らせるね！")
    private val IDLE_STOPWATCH = listOf("止めるまで、ぼくがしっかり計っておくね。", "気が済むまでどうぞ！休憩も忘れずにね。")
    private val FOCUS = listOf("いい集中！ぼくは静かに見守ってるね。", "その調子。ひとつずつ進めよう。", "深呼吸して、目の前のことだけ考えよう。")
    private val BREAK = listOf("ひと休み。肩をぐるっと回してみよう。", "水を飲んで、目を休めよう。", "休むのも大事な勉強のうちだよ。")
    private val PAUSED = listOf("ひと息ついてね。いつでも再開できるよ。", "戻ってくるのを待ってるね。")
    private val WAITING = listOf("休憩おわり！準備ができたら次の集中へ。", "よし、もうひと頑張りいってみよう！")
    private val DONE = listOf("おつかれさま！忘れずに記録しておこう。", "やりきったね！えらいよ。")

    fun scene(state: StudyTimerState?): Scene = when {
        state == null -> Scene.IDLE
        state.completed -> Scene.DONE
        state.isWaitingFocus -> Scene.WAITING
        !state.isRunning -> Scene.PAUSED
        state.isBreak -> Scene.BREAK
        else -> Scene.FOCUS
    }

    /** 始める前は元気に誘い、集中している間は気が散らないよう落ち着いて見守る */
    fun mood(scene: Scene): MascotMood = when (scene) {
        Scene.IDLE, Scene.WAITING -> MascotMood.CHEER
        Scene.DONE -> MascotMood.CELEBRATE
        Scene.FOCUS, Scene.BREAK, Scene.PAUSED -> MascotMood.IDLE
    }

    /** [seed] を変えると別の文になる（タップ・ポモドーロの回数で変える） */
    fun line(scene: Scene, mode: TimerMode, seed: Int = 0): String = when (scene) {
        Scene.IDLE -> when (mode) {
            TimerMode.POMODORO -> IDLE_POMODORO
            TimerMode.COUNTDOWN -> IDLE_COUNTDOWN
            TimerMode.STOPWATCH -> IDLE_STOPWATCH
        }
        Scene.FOCUS -> FOCUS
        Scene.BREAK -> BREAK
        Scene.PAUSED -> PAUSED
        Scene.WAITING -> WAITING
        Scene.DONE -> DONE
    }.cycle(seed)
}

/** 1日の目標を決めるときの、ともしびのアドバイス（初期設定・設定） */
object GoalAdvice {
    /** よく使う目標（分）。タップで選べる */
    val PRESETS = listOf(5, 10, 15, 30, 60)

    fun comment(minutes: Int): String = when {
        minutes <= 5 -> "まずは習慣づくりから。ちょうどいいね！"
        minutes <= 15 -> "毎日続けやすい時間だね。いい感じ！"
        minutes <= 30 -> "しっかりめだね！忙しい日は短くてもOKだよ。"
        minutes <= 60 -> "がんばり屋さんだね！疲れた日は休んでも大丈夫。"
        else -> "すごい意気込み！最初は少し短めにするのもおすすめだよ。"
    }
}

private fun <T> List<T>.cycle(index: Int): T = this[Math.floorMod(index, size)]
