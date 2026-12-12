package com.harugon.manalog.domain.logic

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * 応援キャラクター「ともしび」（小さな炎の妖精）のひとこと。
 * 通知の本文やホームの吹き出しに使う。AI（Gemini Nano）で作った文があればそれを、なければテンプレートを使う。
 * 事実（残り時間など）は通知タイトル側に決定的な文で出し、ひとことには数字を入れない。
 */
enum class CheerSituation(val label: String) {
    MORNING("朝"),
    NOT_STARTED("未学習"),
    GOAL_REMAINING("あと少し"),
    STREAK_KEEP("連続"),
    RESUME("再開"),
    ACHIEVEMENT("達成"),
    HOME_START("ホーム開始"),
    HOME_PROGRESS("ホーム途中"),
    HOME_DONE("ホーム達成"),
    HOME_NIGHT("夜"),
    HOME_REST("休息日"),
    HOME_RETURN("おかえり"),
    NEAR_LEVEL_UP("成長間近"),
    LEVEL_UP("成長"),
    TREASURE("記念"),
    ;

    companion object {
        fun forNotification(type: NotificationType): CheerSituation = when (type) {
            NotificationType.MORNING -> MORNING
            NotificationType.NOT_STARTED, NotificationType.SNOOZE -> NOT_STARTED
            NotificationType.GOAL_REMAINING -> GOAL_REMAINING
            NotificationType.STREAK_KEEP -> STREAK_KEEP
            NotificationType.RESUME -> RESUME
            // 時間帯を問わない「さあ始めよう」の文を使う
            NotificationType.USUAL_TIME -> HOME_START
            NotificationType.ACHIEVEMENT -> ACHIEVEMENT
        }

        fun byLabel(label: String): CheerSituation? = entries.firstOrNull { it.label == label.trim() }
    }
}

/** キャラクターの表情・動き */
enum class MascotMood { IDLE, CHEER, CELEBRATE, SLEEPY }

data class CheerContext(
    val date: LocalDate,
    val minuteOfDay: Int,
    val streakBeforeToday: Int,
    val goalMinutes: Int,
    val todaySeconds: Long,
    val achieved: Boolean,
    val consecutiveMissedDays: Int,
    val yesterdayAchieved: Boolean,
    /** 今日は休息日 */
    val isRestDay: Boolean = false,
    /** ともしびのレベルアップまでの残りが少ない（育成） */
    val nearLevelUp: Boolean = false,
) {
    val isQuietNight: Boolean get() = minuteOfDay >= 22 * 60 || minuteOfDay < 6 * 60

    fun homeSituation(): CheerSituation = when {
        achieved -> CheerSituation.HOME_DONE
        isQuietNight -> CheerSituation.HOME_NIGHT
        isRestDay && todaySeconds == 0L -> CheerSituation.HOME_REST
        consecutiveMissedDays >= 3 && todaySeconds == 0L -> CheerSituation.HOME_RETURN
        nearLevelUp -> CheerSituation.NEAR_LEVEL_UP
        todaySeconds > 0 -> CheerSituation.HOME_PROGRESS
        else -> CheerSituation.HOME_START
    }

    fun mood(): MascotMood = when {
        achieved -> MascotMood.CELEBRATE
        isQuietNight -> MascotMood.SLEEPY
        todaySeconds > 0 -> MascotMood.CHEER
        else -> MascotMood.IDLE
    }
}

/** テンプレートの応援メッセージ集（AIが使えない端末でも気の利いた文が出るように） */
object CheerBank {
    private val lines: Map<CheerSituation, List<String>> = mapOf(
        CheerSituation.MORNING to listOf(
            "おはよう！朝のひと勉強は、一日のスイッチだよ。",
            "まずはアプリを開くだけでOK。そこから始まるよ。",
            "朝の脳はスポンジみたい。ちょっとだけ吸収しよう！",
            "コーヒーが冷める前に、さくっとひと区切りどう？",
            "今日の自分に、小さなプレゼントを渡しにいこう。",
            "ゆっくりでいいよ。ぼくが横で燃えてるからね。",
        ),
        CheerSituation.NOT_STARTED to listOf(
            "まだ間に合うよ。ほんの少しだけ、のぞいてみない？",
            "今日の一歩、ぼくと一緒に踏み出そう！",
            "疲れてる日は短くていいんだ。続けることが大事だよ。",
            "アプリを開いたら、もう半分勝ったようなもの！",
            "ひと息ついたら、ちょっとだけ寄り道していこう。",
            "今日のページ、白紙のままだとぼくがさみしいな。",
        ),
        CheerSituation.GOAL_REMAINING to listOf(
            "ゴールが見えてきた！ラストスパートいこう！",
            "いい調子！あとひと押しで今日はクリアだよ。",
            "ここまで来たのはすごいこと。もうひと踏ん張り！",
            "あと少しで、ぼくの炎がもっと大きくなるよ！",
            "残りはサクッと。終わったら自分をほめよう。",
            "あとちょっと！今日のきみはノッてるね。",
        ),
        CheerSituation.STREAK_KEEP to listOf(
            "積み上げた記録、今日もつなげていこう！",
            "連続記録はきみの勲章。もう一日ぶん増やそう！",
            "ここまで続けたきみなら、今日もいけるよ。",
            "火を絶やさないように、ちょっとだけ薪をくべよう。",
            "寝る前の数分で、記録がまたひとつ伸びるよ。",
            "毎日の小さな積み重ねが、いちばん強いんだ。",
        ),
        CheerSituation.RESUME to listOf(
            "おかえり！また会えてうれしいよ。",
            "お休みしても大丈夫。今日からまた一緒にいこう。",
            "再スタートの日は、ほんの少しで十分だよ。",
            "火はまだ消えてないよ。ふーっと息を吹きかけよう！",
            "何度でもやり直せるのが、学びのいいところ。",
            "久しぶりの一歩は、いちばん価値のある一歩だよ。",
        ),
        CheerSituation.ACHIEVEMENT to listOf(
            "やったね！今日のきみ、最高に輝いてるよ！",
            "目標クリア！ぼくの炎もメラメラだよ！",
            "おつかれさま！自分をたくさんほめてあげてね。",
            "今日も少しだけ前へ。その一歩が未来を変えるよ。",
            "見事達成！明日のきみもきっと笑ってるね。",
            "ナイス！この調子で、ゆるく長く続けよう。",
        ),
        CheerSituation.HOME_START to listOf(
            "今日の学びで、森に新しい芽が出るかも！",
            "今日は何から始める？ぼくはいつでも準備OK！",
            "最初の一分がいちばん大事。ぽちっといこう！",
            "ちょっとだけ始めてみよう。気づいたら進んでるよ。",
            "今日の学び、いっしょに火をつけよう！",
        ),
        CheerSituation.HOME_PROGRESS to listOf(
            "いいね、もう始めてる！その調子だよ。",
            "順調順調！ぼくの炎もポカポカしてきた。",
            "あとひと息！ゴールはすぐそこだよ。",
            "がんばってるね。水分補給も忘れずにね。",
        ),
        CheerSituation.HOME_DONE to listOf(
            "今日の目標クリア！ぼく、うれしくて踊っちゃう！",
            "達成おめでとう！あとはゆっくり休んでね。",
            "今日もやりきったね。明日もよろしくね！",
            "最高の一日！記録がまたひとつ伸びたよ。",
        ),
        CheerSituation.HOME_NIGHT to listOf(
            "夜ふかしは禁物。今日はゆっくり休もうね。",
            "おやすみ前の数分でもOK。無理はしないでね。",
            "ぼくもそろそろ小さく灯るね。また明日！",
            "よく休むのも学びのうち。ぐっすりね。",
        ),
        CheerSituation.HOME_REST to listOf(
            "今日はのんびりしよう。森もお休みの時間だね。",
            "休むのも大事な一歩。森はちゃんと待ってるよ。",
            "お休みの日は、ゆっくり深呼吸しようね。",
            "今日は充電の日。また一緒に歩こうね。",
        ),
        CheerSituation.HOME_RETURN to listOf(
            "おかえり！森もぼくも、ここで待っていたよ。",
            "また会えたね！森の木もきみを覚えてるよ。",
            "おかえりなさい。ほんの少しから、また始めよう。",
            "久しぶり！森は何も変わらず、きみを待ってたよ。",
        ),
        CheerSituation.NEAR_LEVEL_UP to listOf(
            "もう少しで、新しい景色が見られそうだよ！",
            "あとちょっとで、ぼくが大きくなれそう！",
            "森がそわそわしてる。もうすぐ何か起きるかも！",
            "新しい景色まで、あとひと息だよ！",
        ),
        CheerSituation.LEVEL_UP to listOf(
            "見て見て！きみの学びで森が大きくなったよ！",
            "ぼく、ひとまわり大きくなったよ！ありがとう！",
            "新しい景色が広がったね。一緒に眺めよう！",
            "きみが積み重ねた時間が、森を育てたんだよ。",
        ),
        CheerSituation.TREASURE to listOf(
            "一緒に歩いてきた記念に、新しい宝物が増えたよ！",
            "続けてきたきみに、森からのプレゼントだよ！",
            "宝物がひとつ増えたね。森がもっとにぎやかに！",
            "毎日の足あとが、宝物になって届いたよ。",
        ),
    )

    fun all(situation: CheerSituation): List<String> = lines.getValue(situation)

    /** 同じ日・同じ場面なら同じ文になるよう、日付と場面から決める（seedを変えると別の文） */
    fun pick(situation: CheerSituation, date: LocalDate, seed: Int = 0): String {
        val list = all(situation)
        val h = (date.toEpochDay() * 31 + situation.ordinal * 7 + seed).toInt()
        return list[Math.floorMod(h, list.size)]
    }
}

/** Gemini Nano 用のプロンプトと、出力の検証 */
object CheerPrompt {
    const val MIN_LENGTH = 4
    const val MAX_LENGTH = 48

    val SYSTEM = "あなたは学習習慣アプリ「まなログ」のマスコット「ともしび」です。" +
        "小さな炎の妖精で、明るく、ちょっとおちゃめで、いつもユーザーの味方です。ユーザーを決して責めません。"

    private val BANNED = listOf("ダメ", "だめ", "サボ", "さぼ", "怠", "失格", "最低", "バカ", "ばか", "情けな", "恥", "罰", "http", "www")

    fun build(ctx: CheerContext): String {
        val dow = "日月火水木金土"[ctx.date.dayOfWeek.let { if (it == DayOfWeek.SUNDAY) 0 else it.value }]
        val situation = buildString {
            append("${dow}曜日。")
            append(if (ctx.streakBeforeToday > 0) "毎日の目標を続けて達成している最中。" else "連続記録はまだこれから。")
            if (ctx.consecutiveMissedDays >= 3) append("しばらくお休みしていた。")
            else if (ctx.yesterdayAchieved) append("昨日は目標を達成した。")
            append(if (ctx.goalMinutes <= 15) "1日の目標は短めの時間。" else "1日の目標はしっかりめの時間。")
        }
        return buildString {
            appendLine("今日の状況：$situation")
            appendLine("次の各場面でユーザーに表示する、ともしびのひとことを日本語で1つずつ作ってください。")
            appendLine("ルール：")
            appendLine("- 1つにつき40文字以内、1〜2文")
            appendLine("- 親しみのある話し言葉（「〜だよ」「〜しよう」など）")
            appendLine("- ユーザーを責めない、プレッシャーをかけない")
            appendLine("- 数字・時刻・絵文字は使わない")
            appendLine("- 行の先頭に番号や記号を付けない")
            appendLine("出力は次の形式の行だけにして、説明は書かないでください。")
            CheerSituation.entries.forEach { appendLine("${it.label}：") }
        }.trim()
    }

    /** 「ラベル：文」の行を読み取り、条件を満たす文だけを返す */
    fun parse(raw: String): Map<CheerSituation, String> {
        val out = LinkedHashMap<CheerSituation, String>()
        raw.lineSequence().forEach { line0 ->
            // 行頭の箇条書き・番号（「- 」「1. 」「(1)」「①」など）は読み飛ばす
            val line = line0.trim().replace(LEADING_MARK, "")
            val idx = line.indexOfFirst { it == '：' || it == ':' }
            if (idx <= 0) return@forEach
            val label = line.substring(0, idx).replace("*", "").trim().trim('【', '】', '「', '」', '[', ']', '#', ' ')
            val situation = CheerSituation.byLabel(label) ?: return@forEach
            val text = clean(line.substring(idx + 1))
            if (situation !in out && isAcceptable(text)) out[situation] = text
        }
        return out
    }

    /** 行頭の記号・番号。Gemini Nano は指定した形式に番号や箇条書きを付けて返すことがある */
    private val LEADING_MARK = Regex("^[\\s\\-・*•#>]*(?:[(（]?[0-9０-９]{1,2}[).）．、]|[①-⑳])?[\\s\\-・*•]*")

    fun clean(s: String): String = s.trim().trim('「', '」', '"', '“', '”', '『', '』', '*', ' ').trim()

    fun isAcceptable(text: String): Boolean {
        if (text.length !in MIN_LENGTH..MAX_LENGTH) return false
        if (text.any { it == '\n' || it.isDigit() || it in "０１２３４５６７８９" }) return false
        if (text.codePoints().anyMatch { it >= 0x1F000 || it in 0x2600..0x27BF }) return false // 絵文字
        if (BANNED.any { text.contains(it, ignoreCase = true) }) return false
        // 日本語（ひらがな・カタカナ・漢字）を含むこと
        return text.any { it in '぀'..'ヿ' || it in '一'..'鿿' }
    }

    fun encode(map: Map<CheerSituation, String>): String =
        map.entries.joinToString("\n") { "${it.key.name}\t${it.value}" }

    fun decode(payload: String?): Map<CheerSituation, String> =
        payload.orEmpty().lineSequence().mapNotNull { line ->
            val parts = line.split('\t', limit = 2)
            if (parts.size != 2) return@mapNotNull null
            val key = runCatching { CheerSituation.valueOf(parts[0]) }.getOrNull() ?: return@mapNotNull null
            key to parts[1]
        }.toMap()
}
