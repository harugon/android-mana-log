package com.harugon.manalog.domain.logic

/**
 * ともしびが話すときの間合い。どのひとことも「気づく → 考える → 話す → （返事を）待つ → 日常に戻る」の順に進む。
 * 吹き出しと身振りは、どちらもこの間合いに合わせて動かす。
 */
object Manner {
    /** 話しかけられてから、考え始めるまで。まず目を向けて、小さく跳ねる */
    const val NOTICE_MILLIS = 380

    /** 考えている時間。待たされたと感じない長さにする */
    const val THINK_MILLIS = 480

    /** 何かを頼む・誘うときは、すこし長く迷う */
    const val THINK_TO_ASK_MILLIS = 700

    /** 画面を移ってきたとき、着地してから話し始めるまで待つ時間と、その上限 */
    const val ARRIVE_MILLIS = 620
    const val ARRIVE_LIMIT_MILLIS = 1_400

    /** 返事を待つ時間。返事がなくても責めずに、していたことへ戻る（ボタンは残る） */
    const val PATIENCE_MILLIS = 20_000L

    /** 考えているあいだ、吹き出しに出す */
    const val THINKING = "…"

    /** 話し始めると同時にする身振り */
    enum class Gesture {
        /** 両手を差し出して、顔をのぞきこむ */
        ASK,

        /** 片手をつき上げて、小さく跳ねる */
        CHEER,

        /** 片手を上げて、うなずきながら話す */
        TELL,
    }

    fun gesture(line: String, asks: Boolean): Gesture = when {
        asks || line.endsWith("？") -> Gesture.ASK
        line.endsWith("！") -> Gesture.CHEER
        else -> Gesture.TELL
    }

    fun thinkMillis(asks: Boolean): Int = if (asks) THINK_TO_ASK_MILLIS else THINK_MILLIS
}

/**
 * ともしびとの親しさ。出会ってからの日数だけで決まり、勉強しない日があっても、減ったり戻ったりしない。
 * 親しくなるほど、くつろいだしぐさが増える。
 */
enum class Bond {
    /** 出会って1週間：まだ少し照れている */
    NEW,

    /** 友だち：鼻歌をうたったりする */
    FRIEND,

    /** 30日から：いつもの相棒。全身で出迎える */
    PARTNER,
    ;

    companion object {
        fun of(daysTogether: Int): Bond = when {
            daysTogether < 8 -> NEW
            daysTogether < 30 -> FRIEND
            else -> PARTNER
        }
    }
}
