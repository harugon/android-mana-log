package com.harugon.manalog.domain.logic

/**
 * 使い始めの「はじめの一歩」。新しく始めた人が、記録・達成・育成までひと通り体験できるよう
 * ホームにチェックリストを出す。達成状況は記録から判定し、森を見たかどうか・閉じたかどうかだけ保存する。
 * 使い始めてから [SHOW_DAYS] 日を過ぎた人（アップデートした既存ユーザーを含む）には出さない。
 */
object GettingStarted {
    const val SHOW_DAYS = 14L
    private const val DAY_MILLIS = 24 * 60 * 60_000L

    enum class Step(val title: String, val hint: String) {
        REGISTER("学習アプリか教科を登録する", "勉強した時間が、アプリや教科ごとにまとまります"),
        FIRST_RECORD("はじめての学習を記録する", "タイマーで5分だけでも大丈夫"),
        GOAL("1日の目標を達成する", "達成すると連続記録がスタートします"),
        FOREST("学習の森をのぞいてみる", "勉強するほど、ともしびと森が育ちます"),
    }

    data class Input(
        /** 学習アプリを登録しているか、教科（学習グループ）を作っている */
        val hasAppsOrGroups: Boolean,
        /** 自動計測・手動記録・タイマーのいずれかの記録がある */
        val hasRecord: Boolean,
        /** 目標を達成した日数（累計） */
        val achievedDays: Int,
        val forestVisited: Boolean,
    )

    data class Progress(val done: Set<Step>) {
        val total: Int get() = Step.entries.size
        val count: Int get() = done.size
        val allDone: Boolean get() = count == total
        val ratio: Float get() = count.toFloat() / total

        /** 次にやること（上から順に、まだ終わっていないもの） */
        val next: Step? get() = Step.entries.firstOrNull { it !in done }
    }

    fun progress(input: Input): Progress = Progress(
        buildSet {
            if (input.hasAppsOrGroups) add(Step.REGISTER)
            if (input.hasRecord) add(Step.FIRST_RECORD)
            if (input.achievedDays > 0) add(Step.GOAL)
            if (input.forestVisited) add(Step.FOREST)
        },
    )

    /** ホームに表示するか（閉じていない・使い始めて間もない） */
    fun isVisible(setupAt: Long?, now: Long, dismissed: Boolean): Boolean =
        !dismissed && setupAt != null && now - setupAt in 0 until SHOW_DAYS * DAY_MILLIS
}
