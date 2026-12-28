package com.harugon.manalog.haptics

/**
 * 触覚の「譜面」。いつ・どんな手ざわりを・どの強さで鳴らすかを並べたもの（Android 非依存）。
 * ともしびの動きや画面の演出と同じ時刻に置き、目に見える動きと手ごたえをそろえる。
 */
data class HapticScore(val notes: List<Note>) {

    /** 手ざわりの種類 */
    enum class Kind(
        /** 端末が豊かな触覚に対応していないときに、振動だけで表す長さ */
        val waveMillis: Long,
        /** 次の音まで空ける時間。これより詰めると、端末によって次の音が抜ける */
        val roomMillis: Long,
    ) {
        /** ごく軽い粒（数字が増える） */
        TICK(10, 40),

        /** はっきりした「コツッ」 */
        CLICK(18, 60),

        /** 床に着く「ドン」 */
        THUD(55, 320),

        /** 力をためて跳び上がる */
        RISE(120, 180),
    }

    data class Note(val at: Long, val kind: Kind, val strength: Float)

    /** 振動だけの端末向けの波形（長さの並びと、それぞれの強さ 0..255） */
    class Wave(val timings: LongArray, val amplitudes: IntArray)

    fun toWave(): Wave {
        val timings = ArrayList<Long>()
        val amplitudes = ArrayList<Int>()
        var now = 0L
        fun add(until: Long, amplitude: Int) {
            if (until <= now) return
            timings += until - now
            amplitudes += amplitude
            now = until
        }
        notes.forEach { n ->
            add(n.at, 0)
            val peak = (n.strength * 255).toInt().coerceIn(1, 255)
            if (n.kind == Kind.RISE) {
                // だんだん強くする
                for (step in 1..RISE_STEPS) add(n.at + n.kind.waveMillis * step / RISE_STEPS, (peak * step / RISE_STEPS).coerceAtLeast(1))
            } else {
                add(n.at + n.kind.waveMillis, peak)
            }
        }
        return Wave(timings.toLongArray(), amplitudes.toIntArray())
    }

    companion object {
        private const val RISE_STEPS = 4

        private fun score(vararg notes: Note) = HapticScore(notes.toList())

        // ともしびのお祝いの動き（TomoshibiMotion の CELEBRATE）：0.24秒で跳び、0.88秒で着地、1.36秒で小さく着地
        private val CROUCH = Note(50, Kind.RISE, 0.6f)
        private val LEAP = Note(240, Kind.CLICK, 0.8f)
        private val LAND = Note(880, Kind.THUD, 1f)
        private val LAND_AGAIN = Note(1360, Kind.CLICK, 0.5f)

        /** ともしびが跳んで一回転して着地する */
        val JUMP = score(CROUCH, LEAP, LAND, LAND_AGAIN)

        /** 「できた！」画面：跳んでいる間に、増えていく分数を粒で刻む */
        val RECORD = HapticScore(
            listOf(CROUCH, LEAP) +
                listOf(360L, 430L, 495L, 560L, 630L, 710L, 800L).mapIndexed { i, at -> Note(at, Kind.TICK, 0.3f + i * 0.07f) } +
                listOf(LAND, LAND_AGAIN),
        )

        /** 今週の並びに、今日のスタンプを押す */
        val STAMP = score(Note(0, Kind.THUD, 0.8f))

        /** 今日の目標に届いた：「ジャ・ジャ・ジャーン」のあと、きらきらが消えていく */
        val GOAL = score(
            Note(0, Kind.CLICK, 0.6f), Note(110, Kind.CLICK, 0.8f), Note(220, Kind.THUD, 1f),
            Note(560, Kind.TICK, 0.7f), Note(640, Kind.TICK, 0.5f), Note(730, Kind.TICK, 0.35f), Note(830, Kind.TICK, 0.2f),
        )

        /** 動きを止めているとき（アニメーション削除）の、短いお祝い */
        val SHORT = score(Note(0, Kind.CLICK, 0.7f), Note(120, Kind.THUD, 1f))

        // ともしびとのふれあい（TouchActs・TomoshibiMotion の動きに合わせる）

        /** ハイタッチ：手が合う瞬間に「パチン」、そのあと星が散る */
        val HIGH_FIVE = score(Note(130, Kind.CLICK, 1f), Note(210, Kind.TICK, 0.5f), Note(270, Kind.TICK, 0.35f), Note(340, Kind.TICK, 0.2f))

        /** 転がる：ころ・ころ・ころ、で起き上がる */
        val ROLL = score(Note(180, Kind.TICK, 0.4f), Note(400, Kind.TICK, 0.6f), Note(640, Kind.TICK, 0.6f), Note(980, Kind.CLICK, 0.6f))

        /** 離されて着地する：「ぽよん」と、小さくもう一度 */
        val DROP = score(Note(0, Kind.THUD, 0.6f), Note(330, Kind.TICK, 0.5f))

        /** なでられて、ごろごろする */
        val PURR = score(Note(0, Kind.TICK, 0.25f), Note(90, Kind.TICK, 0.35f), Note(180, Kind.TICK, 0.35f), Note(270, Kind.TICK, 0.25f))

        val ALL = listOf(JUMP, RECORD, STAMP, GOAL, SHORT, HIGH_FIVE, ROLL, DROP, PURR)

        /**
         * 通知で終わりを知らせる振動（トン・トン・トーン）。ポケットの中や机の上でも気づけるよう、画面の中の触覚より長くする。
         * 強さを変えられない端末でも、長さの違いでリズムが伝わる。
         */
        val NOTICE_TIMINGS = longArrayOf(0, 90, 90, 90, 90, 420, 140, 60, 70, 60)
        val NOTICE_AMPLITUDES = intArrayOf(0, 160, 0, 200, 0, 255, 0, 140, 0, 90)
    }
}
