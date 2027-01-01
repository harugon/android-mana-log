package com.harugon.manalog.domain.logic

/**
 * ともしびが「いま何を話すか」を決める。画面にも Android にも依存しない、ルールだけの判断。
 *
 * - 自分から誘うのは、今日まだ学習していなくて、いつもの時間になったときだけ。断られたら、その日はもう誘わない。
 * - 集中している間・目標を達成した日・休息日・夜ふけには誘わない。数日あいたあとは、まず「おかえり」だけを言う。
 * - タップされたら、誘い・思い出・グラフの気づき・学習リズムの話を、いつものひとことと交互に話す。
 *
 * 言い回しは [CheerSituation] ごとに用意する（端末内の AI で作れた日はその文、なければテンプレート）。
 * 事実（日付・時間・回数）を含む話は、必ず記録から組み立てた決まった文にする。
 */
object TomoshibiAgent {
    /** ひとことに添えて、ともしびが手伝うこと。吹き出しの下にボタンで出す */
    sealed interface Help {
        /** いっしょに少しだけ勉強する（タイマーを始める） */
        data class Study(val minutes: Int) : Help

        /** 分析画面で、グラフを指さして説明する */
        data object Charts : Help

        /** 思い出のページをひらく */
        data object Memories : Help
    }

    /** 話すこと。決まった文 [fact] があればそのまま話し、なければ [situation] の文から選ぶ */
    data class Talk(
        val situation: CheerSituation? = null,
        val seed: Int = 0,
        val fact: String? = null,
        val help: Help? = null,
    )

    /** 決まった文で話す話題 */
    data class Fact(val line: String, val help: Help? = null)

    data class Situation(
        val cheer: CheerContext,
        /** その日のいつもの開始時刻（0:00からの分）。まだわからなければ null */
        val usualStart: Int?,
        /** 勉強タイマーが動いている（記録待ちを含む） */
        val timerActive: Boolean,
        /** 「はじめの一歩」を出している（次にやることは、そちらで案内する） */
        val guiding: Boolean,
        /** 設定で、誘いを受け取ることにしている */
        val offersEnabled: Boolean,
        /** 今日の誘いを「またあとで」と断った */
        val declinedToday: Boolean,
    )

    /** 誘ってもよいか（タップされて話すとき） */
    fun mayOffer(s: Situation): Boolean =
        s.offersEnabled && !s.declinedToday && !s.timerActive && !s.guiding &&
            s.cheer.todaySeconds == 0L && !s.cheer.achieved && !s.cheer.isRestDay && !s.cheer.isQuietNight

    /** 自分から誘うか。いつもの時間（わからないうちは夕方）になるまでは、話しかけられるのを待つ */
    fun shouldOffer(s: Situation): Boolean =
        mayOffer(s) && s.cheer.consecutiveMissedDays < AWAY_DAYS &&
            s.cheer.minuteOfDay >= (s.usualStart?.minus(StudyRhythmAnalyzer.LEAD_MINUTES) ?: DEFAULT_FROM)

    /**
     * @param turn 0=ホームを開いたとき、1以上=タップされた回数
     * @param special 今日だけの特別な話（出会って100日目など）。自分から話す
     * @param facts タップされたときの話題
     */
    fun talk(s: Situation, turn: Int, special: Fact? = null, facts: List<Fact> = emptyList()): Talk {
        val usual = Talk(s.cheer.homeSituation(), seed = turn)
        // 集中している間と夜ふけは、よけいな話をしない
        if (s.timerActive || s.cheer.isQuietNight) return usual
        val opening = if (shouldOffer(s)) offer(s) else special?.let(::told)
        if (turn == 0) return opening ?: usual
        val topics = (listOfNotNull(offer(s).takeIf { mayOffer(s) }, special?.let(::told)) + facts.map(::told)).filter { it != opening }
        // 話題は1回おき。続けて話しかけても、質問ぜめにならないように
        return if (turn % 2 == 1) topics.getOrNull(turn / 2) ?: usual else usual
    }

    private fun told(f: Fact) = Talk(fact = f.line, help = f.help)

    private fun offer(s: Situation): Talk {
        val onTime = s.usualStart != null && s.cheer.minuteOfDay in s.usualStart - StudyRhythmAnalyzer.LEAD_MINUTES..s.usualStart + ON_TIME_MINUTES
        return Talk(if (onTime) CheerSituation.OFFER_USUAL else CheerSituation.OFFER, help = Help.Study(TodayStart.MINUTES))
    }

    /** これ以上あいていたら、誘う前に「おかえり」を言う（[CheerContext.homeSituation] と同じ） */
    private const val AWAY_DAYS = 3

    /** いつもの時刻がわからないときに、誘い始める時刻（16:00） */
    private const val DEFAULT_FROM = 16 * 60

    /** いつもの時刻から、この分数までは「いつもの時間だね」と言う */
    private const val ON_TIME_MINUTES = 45
}

/** 学習リズムの話。いつもの時刻そのものではなく、時間帯の呼び名で話す */
object RhythmTalk {
    fun line(usualStart: Int): String = when (usualStart / 60) {
        in 4..10 -> "きみは朝に始めることが多いね。朝の森は気持ちいいよ！"
        in 11..15 -> "お昼すぎに始めることが多いね。いいリズムだよ！"
        in 16..18 -> "夕方に始めることが多いね。散歩しながら待ってるよ！"
        else -> "夜に始めることが多いね。ランタンを灯して待ってるよ！"
    }
}
