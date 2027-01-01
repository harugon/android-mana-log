package com.harugon.manalog.domain.logic

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * 応援キャラクター「ともしび」（小さな炎の妖精）のひとこと。
 * 通知の本文やホームの吹き出しに使う。AI（Gemini Nano）で作った文があればそれを、なければテンプレートを使う。
 * 事実（残り時間など）は通知タイトル側に決定的な文で出し、ひとことには数字を入れない。
 */
enum class CheerSituation(val label: String, val hint: String) {
    MORNING("朝", "朝のあいさつと、軽いさそい"),
    NOT_STARTED("未学習", "今日はまだ勉強していない"),
    GOAL_REMAINING("あと少し", "今日の目標までもう少し"),
    STREAK_KEEP("連続", "続けてきた記録を今日もつなぐ"),
    RESUME("再開", "しばらく休んだあとの再開"),
    ACHIEVEMENT("達成", "今日の目標を達成したお祝い"),
    HOME_START("ホーム開始", "これから今日の勉強を始める"),
    HOME_PROGRESS("ホーム途中", "今日の勉強の途中"),
    HOME_DONE("ホーム達成", "今日の分をやりきった"),
    HOME_NIGHT("夜", "夜おそいので休もうとすすめる"),
    HOME_REST("休息日", "今日はお休みの日"),
    HOME_RETURN("おかえり", "久しぶりに戻ってきた"),
    NEAR_LEVEL_UP("成長間近", "ともしびがもうすぐ成長する"),
    LEVEL_UP("成長", "ともしびと森が成長した"),
    TREASURE("記念", "記念の宝物が増えた"),
    OFFER("さそい", "少しだけ一緒に勉強しようと軽くさそう。最後は「？」で終える"),
    OFFER_USUAL("いつもの時間", "いつも勉強を始めるころに、一緒に始めようとさそう。最後は「？」で終える"),
    OFFER_DECLINED("またあとで", "さそいを断られたときの、気にしないでねというやさしい返事"),
    ;

    /** 相手に聞いている文でなければならないか（吹き出しの下に、返事のボタンを出す） */
    val asks: Boolean get() = this == OFFER || this == OFFER_USUAL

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

/** 続けている過ごし方。表情（[MascotMood]）に重ねて、くり返す */
enum class MascotHabit {
    /** 座って本を読む */
    READ,

    /** 机でノートを取る */
    WRITE,

    /** お茶を飲んで、ひと息つく */
    TEA,

    /** 座って、うとうとしながら待つ */
    DOZE,

    /** 手を上げて、ハイタッチを待つ */
    OFFER,
}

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
        CheerSituation.OFFER to listOf(
            "今日の勉強はこれからだね。少しだけ一緒にやってみる？",
            "ちょっとだけ、ぼくと一緒に始めてみない？",
            "ほんの少しだけ、一緒に本をひらいてみる？",
            "ぼくも勉強したくなってきた！少しだけ付き合ってくれる？",
        ),
        CheerSituation.OFFER_USUAL to listOf(
            "そろそろ、いつもの時間だね。少しだけ一緒にやってみる？",
            "いつもの時間だ！ぼくは準備できてるよ。一緒に始める？",
            "この時間になると、うずうずするんだ。一緒にどう？",
        ),
        CheerSituation.OFFER_DECLINED to listOf(
            "わかった！気が向いたら、いつでも声をかけてね。",
            "うん、またあとでね。ぼくはここでのんびりしてるよ。",
            "大丈夫だよ。きみのペースがいちばん！",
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

    val SYSTEM = "あなたは学習習慣アプリ「ともしびログ」のマスコット「ともしび」です。" +
        "小さな炎の妖精で、明るく、ちょっとおちゃめで、いつもユーザーの味方です。ユーザーを決して責めません。"

    private val BANNED = listOf("ダメ", "だめ", "サボ", "さぼ", "怠", "失格", "最低", "バカ", "ばか", "情けな", "恥", "罰", "http", "www")

    /** 1回に頼む場面の数。小さなモデルは一度に多くを頼むと形式が崩れやすいので、分けて頼む */
    const val BATCH_SIZE = 5

    /** 頼む順に分けた場面。いまホームに出る場面を最初にする（途中で終わっても使えるように） */
    fun batches(ctx: CheerContext): List<List<CheerSituation>> =
        (listOf(ctx.homeSituation()) + CheerSituation.entries).distinct().chunked(BATCH_SIZE)

    fun build(ctx: CheerContext, situations: List<CheerSituation>): String {
        val dow = "日月火水木金土"[ctx.date.dayOfWeek.let { if (it == DayOfWeek.SUNDAY) 0 else it.value }]
        val situation = buildString {
            append("${dow}曜日。")
            append(if (ctx.streakBeforeToday > 0) "毎日の目標を続けて達成している最中。" else "連続記録はまだこれから。")
            if (ctx.consecutiveMissedDays >= 3) append("しばらくお休みしていた。")
            else if (ctx.yesterdayAchieved) append("昨日は目標を達成した。")
            append(if (ctx.goalMinutes <= 15) "1日の目標は短めの時間。" else "1日の目標はしっかりめの時間。")
        }
        return buildString {
            appendLine("## 今日の状況")
            appendLine(situation)
            appendLine("## お願い")
            appendLine("下の場面ごとに、ともしびがユーザーにかけるひとことを日本語で1つずつ書いてください。")
            appendLine("## 場面")
            situations.forEach { appendLine("${it.label}（${it.hint}）") }
            appendLine("## ルール")
            appendLine("- 1つにつき40文字以内、1〜2文")
            appendLine("- 親しみのある話し言葉（「〜だよ」「〜しよう」など）")
            appendLine("- ユーザーを責めない、プレッシャーをかけない")
            appendLine("- 数字・時刻・絵文字は使わない")
            appendLine("- 1つの場面を1行で、「場面の名前：ひとこと」の形で書く。前置きや説明は書かない")
            // 例は、使わない場面の名前にする（そのまま写されても、読み取りで無視される）
            appendLine("## 書き方の例")
            appendLine("雨の日：雨の音を聞きながら、のんびり進もうね。")
            appendLine("旅行中：旅先でも、ちょっとのぞいてくれてうれしいな！")
        }.trim()
    }

    /** 文を使わなかった理由 */
    enum class Reject(val label: String) {
        LENGTH("長さ"),
        DIGIT("数字入り"),
        BANNED("使わない言葉"),
        NOT_JAPANESE("日本語でない"),
        NOT_ASKING("問いかけでない"),
    }

    /** 返事を読み取った結果。[rejected] は、場面は分かったが条件に合わず使わなかった文の数 */
    data class Reading(val lines: Map<CheerSituation, String>, val rejected: Map<Reject, Int>)

    fun parse(raw: String): Map<CheerSituation, String> = read(raw).lines

    /**
     * 返事から場面ごとの文を取り出す。頼んだ形は「場面の名前：文」の行だが、モデルは形を崩すことがあるため、次も読み取る。
     * - 番号・箇条書き・太字・かっこ付きの名前、表（| 朝 | 文 |）、JSON（"朝": "文"）
     * - 名前だけの行の次に文がある
     * - 1行に複数の場面が続く
     */
    fun read(raw: String): Reading {
        val out = LinkedHashMap<CheerSituation, String>()
        val rejected = LinkedHashMap<Reject, Int>()
        var pending: CheerSituation? = null
        raw.replace(INLINE_LABEL, "\n").lineSequence().forEach { line0 ->
            val line = line0.trim()
            val m = LABELED.find(line)
            // 場面の名前でない見出しが来たら、前の場面の文は書かれていないとみなす
            if (m == null && line.startsWith("#")) pending = null
            val situation = m?.let { CheerSituation.byLabel(it.groupValues[1]) } ?: pending ?: return@forEach
            val full = clean(if (m != null) line.substring(m.range.last + 1) else line.replace(LEADING_MARK, ""))
            if (full.isEmpty()) {
                // 名前だけの行。文は次の行にある
                pending = situation
                return@forEach
            }
            pending = null
            if (situation in out) return@forEach
            val text = shorten(full)
            val why = when {
                hasBannedWord(full) -> Reject.BANNED
                situation.asks && text.last() !in "？?" -> Reject.NOT_ASKING
                else -> rejectReason(text)
            }
            if (why == null) out[situation] = text else rejected[why] = (rejected[why] ?: 0) + 1
        }
        return Reading(out, rejected)
    }

    private val LABELS = CheerSituation.entries.map { it.label }.sortedByDescending { it.length }.joinToString("|")

    /** 行頭の「場面の名前」と区切り。名前のあとに区切りも行末もかっこの閉じもなければ、ただの文とみなす */
    private val LABELED = Regex(
        "^[\\s\\-・*•#>|｜\"'「『【\\[(（\\{`]*(?:[0-9０-９]{1,2}[).）．、:：]?|[①-⑳])?[\\s\\-・*•#|｜\"'「『【\\[(（\\{`]*" +
            "($LABELS)\\s*(?:[（(][^）)]{0,30}[）)])?" +
            "[\\s*\"'`」』】\\])）]*(?:[：:｜|→=＝]|[-–—]\\s|$|(?<=[】\\]])|(?<=\\*\\*))",
    )

    /** 行の途中から次の場面が始まる所 */
    private val INLINE_LABEL = Regex(
        "(?<=[。！？!?」』\"',、|\\s])[ \\t]*(?=[\"'【「*]*(?:$LABELS)(?:[（(][^）)]{0,30}[）)])?[\"'】」*]*\\s*[：:])",
    )

    /** 文の最後に付けられた文字数の注記（「（18文字）」など） */
    private val LENGTH_NOTE = Regex("[（(][^）)]{0,8}文字[^）)]{0,4}[）)]\\s*$")

    private val SENTENCE = Regex("[^。！？!?]*[。！？!?]+|[^。！？!?]+$")

    /** 行頭の記号・番号。Gemini Nano は指定した形式に番号や箇条書きを付けて返すことがある */
    private val LEADING_MARK = Regex("^[\\s\\-・*•#>]*(?:[(（]?[0-9０-９]{1,2}[).）．、]|[①-⑳])?[\\s\\-・*•]*")

    private val TRIM = charArrayOf('「', '」', '"', '\'', '“', '”', '『', '』', '*', '`', '|', '｜', ',', '{', '}', '[', ']', ' ', '　', '\t')

    /** 絵文字と、かこみの記号を取り除く。絵文字は「使わない」と頼んでも付くことが多いので、文ごと捨てずに外す */
    fun clean(s: String): String = stripEmoji(s).trim(*TRIM).replace(LENGTH_NOTE, "").trim(*TRIM)

    private fun stripEmoji(s: String): String = buildString {
        s.codePoints().forEach { if (!isEmoji(it)) appendCodePoint(it) }
    }

    private fun isEmoji(cp: Int): Boolean =
        cp >= 0x1F000 || cp in 0x2300..0x23FF || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF || cp == 0xFE0F || cp == 0x200D || cp == 0x20E3

    /** 長すぎる文は、文の切れ目までで収まる分だけを使う */
    private fun shorten(text: String): String {
        if (text.length <= MAX_LENGTH) return text
        val short = StringBuilder()
        for (m in SENTENCE.findAll(text)) {
            if (short.length + m.value.length > MAX_LENGTH) break
            short.append(m.value)
        }
        return short.toString().trim().ifEmpty { text }
    }

    fun isAcceptable(text: String): Boolean = rejectReason(text) == null && text.codePoints().noneMatch(::isEmoji)

    private fun hasBannedWord(text: String) = BANNED.any { text.contains(it, ignoreCase = true) }

    private fun rejectReason(text: String): Reject? = when {
        // 日本語（ひらがな・カタカナ・漢字）を含むこと
        text.none { it in '぀'..'ヿ' || it in '一'..'鿿' } -> Reject.NOT_JAPANESE
        text.length !in MIN_LENGTH..MAX_LENGTH || '\n' in text -> Reject.LENGTH
        text.any { it.isDigit() } -> Reject.DIGIT
        hasBannedWord(text) -> Reject.BANNED
        else -> null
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
