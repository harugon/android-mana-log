package com.harugon.manalog.domain.logic

import com.harugon.manalog.domain.model.DayStatus

/*
 * ともしびとのふれあい（タップの反応・勉強タイマーや各画面での声かけ・目標のアドバイス）。
 * すべてテンプレートの文で、AI（Gemini Nano）は使わない。応援のひとことと同じく数字は入れない。
 */

/** ともしびへのふれ方（タップのほか） */
enum class MascotTouch {
    /** なでる */
    PET,

    /** 押さえて、ぷにっとつぶす */
    SQUISH,

    /** 持ち上げる */
    LIFT,

    /** 手を離して、着地した */
    LAND,

    /** はじいて転がす */
    ROLL,

    /** ハイタッチ */
    HIGH_FIVE,
}

/** ともしびにふれたときの反応（続けてタップすると、くすぐったがる） */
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

    private val TOUCH = mapOf(
        MascotTouch.PET to listOf("えへへ、きもちいい〜。", "もっとなでて〜！", "ぽかぽかしてきたよ。"),
        MascotTouch.SQUISH to listOf("ぷにっ！", "むぎゅ〜っ。", "ぼく、やわらかいでしょ？"),
        MascotTouch.LIFT to listOf("わわっ、たか〜い！", "空を飛んでるみたい！", "どこへ連れてってくれるの？"),
        MascotTouch.LAND to listOf("ぽよん！着地せいこう！", "楽しかった〜！もういっかい！", "ふう、地面はおちつくね。"),
        MascotTouch.ROLL to listOf("ころころ〜っ！", "目がまわる〜！でも楽しい！", "よっと！きれいに回れたでしょ？"),
        MascotTouch.HIGH_FIVE to listOf("イェーイ！", "ハイタッチ！いい音！", "ぼくたち、いいコンビだね！"),
    )
    private val TOUCH_SLEEPY = listOf("すやぁ…きもちいい…", "むにゃむにゃ…えへへ…", "ん〜…もうすこし…")

    /** ふれられたときのひとこと。夜は寝ぼけて応える */
    fun touched(touch: MascotTouch, mood: MascotMood, seed: Int = 0): String =
        (if (mood == MascotMood.SLEEPY) TOUCH_SLEEPY else TOUCH.getValue(touch)).cycle(seed)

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
    fun allLines(): List<String> = TICKLE + GIGGLE + FINALE + SLEEPY + TOUCH.values.flatten() + TOUCH_SLEEPY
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

    /** 終了の確認で、手を上げて待っているともしび */
    const val HIGH_FIVE_INVITE = "やったね！ハイタッチしよう！"
    const val SHORT_REST = "またいつでも呼んでね！"

    /** 本とノートを持ち替える間隔（分） */
    private const val STUDY_TURN_MINUTES = 5

    /**
     * タイマーのあいだの過ごし方。集中中は隣でいっしょに本を読む・ノートを取る、休憩中はお茶、
     * 一時停止中はうとうとしながら待ち、終わったら手を上げてハイタッチを待つ。
     * @param minutes 集中を始めてからの時間（分）
     */
    fun habit(scene: Scene, minutes: Int = 0): MascotHabit? = when (scene) {
        Scene.IDLE, Scene.WAITING -> null
        Scene.FOCUS -> if (minutes / STUDY_TURN_MINUTES % 2 == 0) MascotHabit.READ else MascotHabit.WRITE
        Scene.BREAK -> MascotHabit.TEA
        Scene.PAUSED -> MascotHabit.DOZE
        Scene.DONE -> MascotHabit.OFFER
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

/** カレンダー・分析・設定などの各画面での、ともしびのひとこと */
object ScreenTalk {
    enum class Place { CALENDAR, ANALYTICS, SETTINGS, NOTIFICATIONS, GROUPS, APPS }

    private val CALENDAR = listOf("きみの足あと、ぼくがぜんぶ覚えてるよ！", "日付をタップすると、その日のことを教えるね。", "カレンダーが色づくと、わくわくするね！")
    private val ANALYTICS = listOf("じゃーん！がんばりを見える形にしてみたよ。", "数字は気にしすぎなくて大丈夫。続けてるのがすごい！", "どの時間が得意か、一緒に見つけよう。")
    private val SETTINGS = listOf("ここで、きみに合わせて調整できるよ。", "ぼくのアイコンも着せ替えできるんだ！", "迷ったら、そのままでも大丈夫だよ。")
    private val NOTIFICATIONS = listOf("いいタイミングで声をかけにいくね！", "うるさかったら、遠慮なく減らしてね。")
    private val GROUPS = listOf("教科ごとに分けると、目標が見えやすいよ。", "好きな教科から作ってみよう！")
    private val APPS = listOf("どのアプリで勉強してる？ぼくに教えて！", "選んだアプリの時間は、ぼくが計っておくね。")

    private val DAY_ACHIEVED = listOf("この日は目標達成！かっこよかったなあ。", "やったね！ぼくも思わず跳ねちゃった日だよ。")
    private val DAY_LEARNED = listOf("この日もちゃんと前に進んだね！", "少しでも学んだ日は、ちゃんと力になってるよ。")
    private val DAY_QUIET = listOf("ゆっくりした日だったね。そんな日も大事だよ。", "ひと休みの日。ぼくも丸くなってたよ。")
    private val DAY_TODAY = listOf("今日はこれから！一緒にいこう。", "まずは少しだけ、やってみない？")
    private val DAY_FUTURE = listOf("まだ来ていない日だね。楽しみ！", "この日のきみに、会えるのが楽しみだな。")
    private val DAY_BEFORE = listOf("ぼくたちが出会う前の日だね。", "このころのきみの話も、聞いてみたいな。")

    /** 同じ画面のグラフの横へ、説明しに行っているとき */
    const val AWAY = "いま、グラフのところにいるよ！"

    fun line(place: Place, seed: Int = 0): String = when (place) {
        Place.CALENDAR -> CALENDAR
        Place.ANALYTICS -> ANALYTICS
        Place.SETTINGS -> SETTINGS
        Place.NOTIFICATIONS -> NOTIFICATIONS
        Place.GROUPS -> GROUPS
        Place.APPS -> APPS
    }.cycle(seed)

    /** その日の記録に合わせたひとこと。学習しなかった日も責めない */
    fun day(status: DayStatus, learned: Boolean, seed: Int = 0): String = when {
        status == DayStatus.ACHIEVED -> DAY_ACHIEVED
        status == DayStatus.FUTURE -> DAY_FUTURE
        status == DayStatus.BEFORE_START -> DAY_BEFORE
        learned -> DAY_LEARNED
        status == DayStatus.TODAY -> DAY_TODAY
        else -> DAY_QUIET
    }.cycle(seed)

    fun dayMood(status: DayStatus, learned: Boolean): MascotMood = when {
        status == DayStatus.ACHIEVED -> MascotMood.CELEBRATE
        learned || status == DayStatus.TODAY -> MascotMood.CHEER
        status == DayStatus.FUTURE || status == DayStatus.BEFORE_START -> MascotMood.IDLE
        else -> MascotMood.SLEEPY
    }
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
