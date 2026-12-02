package com.harugon.manalog.domain.logic

import java.time.LocalDate

/** 通知種別（仕様 7） */
enum class NotificationType(val label: String, val isReminder: Boolean) {
    MORNING("朝の学習促進", true),
    NOT_STARTED("未学習", true),
    GOAL_REMAINING("目標未達", true),
    STREAK_KEEP("継続維持", true),
    RESUME("再開", true),
    /** 学習リズムに合わせた「いつもの時間」の合図 */
    USUAL_TIME("いつもの時間", true),
    SNOOZE("再通知", true),
    ACHIEVEMENT("達成", false),
}

/** 1日の中の時間帯 [start, end)（0:00からの分）。start > end の場合は日付をまたぐ。 */
data class MinuteWindow(val startMinute: Int, val endMinute: Int) {
    fun contains(minuteOfDay: Int): Boolean = when {
        startMinute == endMinute -> false
        startMinute < endMinute -> minuteOfDay in startMinute until endMinute
        else -> minuteOfDay >= startMinute || minuteOfDay < endMinute
    }
}

data class ReminderRule(val enabled: Boolean, val window: MinuteWindow)

data class NotificationConfig(
    val enabled: Boolean = true,
    val morning: ReminderRule = ReminderRule(true, MinuteWindow(8 * 60, 12 * 60)),
    val notStarted: ReminderRule = ReminderRule(true, MinuteWindow(18 * 60, 20 * 60)),
    val goalRemaining: ReminderRule = ReminderRule(true, MinuteWindow(18 * 60, 20 * 60)),
    val streakKeep: ReminderRule = ReminderRule(true, MinuteWindow(21 * 60, 22 * 60)),
    val resume: ReminderRule = ReminderRule(true, MinuteWindow(8 * 60, 20 * 60)),
    val achievementEnabled: Boolean = true,
    val quiet: MinuteWindow = MinuteWindow(22 * 60, 8 * 60),
    val maxRemindersPerDay: Int = 3,
    val minReminderIntervalMinutes: Int = 180,
    /** 前日までの連続記録がある場合は朝の促進を省略し、夕方・夜枠を確保する */
    val skipMorningWhenStreak: Boolean = true,
    /** 学習リズム（いつも勉強を始める時刻）に合わせて知らせる */
    val smartTiming: Boolean = true,
)

data class NotificationLogEntry(
    val type: NotificationType,
    val sentAt: Long,
    val status: LogStatus,
)

enum class LogStatus {
    /** 通知を表示した */
    SENT,
    /** 静音時間のため表示せず、アプリ内でのみ確認できる */
    SUPPRESSED_QUIET,
    /** アプリ使用中のため表示せず、アプリ内で確認できる */
    SHOWN_IN_APP,
}

data class PlannerInput(
    val today: LocalDate,
    val nowMillis: Long,
    val minuteOfDay: Int,
    val config: NotificationConfig,
    val notificationPermission: Boolean,
    val appInForeground: Boolean,
    val todaySeconds: Long,
    val goalSeconds: Int,
    /** 今日の計測が現在まで途切れなく取得でき、対象アプリが登録されている */
    val todayMeasurable: Boolean,
    val streakBeforeToday: Int,
    val consecutiveMissedDays: Int,
    /** 今日初めて到達した連続達成の節目（7/30/100日）。なければ null */
    val milestone: Int?,
    val todayLog: List<NotificationLogEntry>,
    /** 「1時間後に再通知」からの実行か。値はWorkManagerの実行を一意にするID */
    val snoozeRequestId: String? = null,
    /** 今日の「いつも勉強を始める時刻」（0:00からの分）。わからない場合は null（固定の時間帯で知らせる） */
    val usualStartMinute: Int? = null,
    /** 昨日から遡って、まったく学習しなかった日が続いた日数（休息日は数えずに飛ばす） */
    val idleDays: Int = 0,
)

data class PlannedNotification(
    val type: NotificationType,
    val title: String,
    val text: String,
    /** 同日の重複送信防止キー（WorkManagerの再実行対策） */
    val dedupeKey: String,
    /** false の場合は通知を表示せず記録のみ（静音時間・アプリ使用中） */
    val deliver: Boolean,
    val status: LogStatus,
)

/**
 * 通知判定（仕様 7）。純粋関数で、毎回最新の集計結果・権限・設定から判断する。
 */
object NotificationPlanner {

    val MILESTONES = listOf(7, 30, 100)

    /** 「いつもの時間」の通知を出せる範囲：いつもの時刻の5分前〜45分後 */
    const val USUAL_BEFORE_MINUTES = StudyRhythmAnalyzer.LEAD_MINUTES
    const val USUAL_AFTER_MINUTES = 45

    /** 連続記録の維持（夜のラストチャンス）は、前の通知からこの時間が空いていれば間隔ルールより優先する */
    const val STREAK_KEEP_MIN_GAP_MINUTES = 60

    /** 学習しない日がこの日数続いたら、1日1回に控える */
    const val IDLE_REDUCE_DAYS = 3

    /** 学習しない日がこの日数続いたら、3日に1回に控える */
    const val IDLE_PAUSE_DAYS = 7

    /**
     * 通知に使える「いつもの時刻」。設定でオフ、またはその時刻が静音時間に入る場合（朝が早い人など）は null にして、
     * 決まった時間帯の通知に任せる。
     */
    fun usableUsualStart(cfg: NotificationConfig, usualStartMinute: Int?): Int? =
        usualStartMinute?.takeIf { cfg.enabled && cfg.smartTiming && !cfg.quiet.contains(it) }

    /**
     * 学習しない日が続いたときの1日の上限（反応のない通知を送り続けて、通知を切られないように）。
     */
    fun effectiveMaxReminders(cfg: NotificationConfig, today: LocalDate, idleDays: Int): Int = when {
        idleDays >= IDLE_PAUSE_DAYS -> if (Math.floorMod(today.toEpochDay(), 3L) == 0L) minOf(1, cfg.maxRemindersPerDay) else 0
        idleDays >= IDLE_REDUCE_DAYS -> minOf(1, cfg.maxRemindersPerDay)
        else -> cfg.maxRemindersPerDay
    }

    fun plan(input: PlannerInput): List<PlannedNotification> {
        val cfg = input.config
        if (!cfg.enabled || !input.notificationPermission) return emptyList()
        val result = ArrayList<PlannedNotification>(2)
        val achieved = input.todaySeconds >= input.goalSeconds
        val quiet = cfg.quiet.contains(input.minuteOfDay)
        val sentTypes = input.todayLog.map { it.type }.toSet()

        // 達成通知（別枠・最大1回/日）。実績は達成通知に統合する。
        if (achieved && cfg.achievementEnabled && NotificationType.ACHIEVEMENT !in sentTypes) {
            val status = when {
                quiet -> LogStatus.SUPPRESSED_QUIET
                input.appInForeground -> LogStatus.SHOWN_IN_APP
                else -> LogStatus.SENT
            }
            result += PlannedNotification(
                type = NotificationType.ACHIEVEMENT,
                title = if (input.milestone != null) "${input.milestone}日間の学習達成！" else "今日の目標達成！",
                text = Messages.achievement(input.milestone),
                dedupeKey = key(input.today, NotificationType.ACHIEVEMENT),
                deliver = status == LogStatus.SENT,
                status = status,
            )
        }

        // リマインダー：達成済み・静音中・アプリ使用中は送らない
        if (achieved || quiet || input.appInForeground) return result
        val sentReminders = input.todayLog.filter { it.type.isReminder && it.status == LogStatus.SENT }
        if (sentReminders.size >= effectiveMaxReminders(cfg, input.today, input.idleDays)) return result

        val remainingMin = ((input.goalSeconds - input.todaySeconds + 59) / 60).coerceAtLeast(1)

        if (input.snoozeRequestId != null) {
            // 再通知：日次上限と静音時間に従う（間隔ルールは適用しない）
            val text = when {
                input.todaySeconds > 0 -> Messages.goalRemaining(remainingMin)
                input.todayMeasurable -> Messages.notStarted()
                else -> Messages.snoozeGeneric()
            }
            result += PlannedNotification(
                NotificationType.SNOOZE, "学習のお知らせ", text,
                "${input.today}:SNOOZE:${input.snoozeRequestId}", deliver = true, status = LogStatus.SENT,
            )
            return result
        }

        val m = input.minuteOfDay
        val sinceLast = sentReminders.maxOfOrNull { it.sentAt }?.let { (input.nowMillis - it) / 60_000L }
        fun spaced(minGapMinutes: Int) = sinceLast == null || sinceLast >= minGapMinutes
        fun ok(type: NotificationType, rule: ReminderRule) = rule.enabled && rule.window.contains(m) && type !in sentTypes

        // 学習リズムがわかっていれば、本人の「いつもの時刻」に合わせる
        val usual = usableUsualStart(cfg, input.usualStartMinute)
        val usualWindow = usual?.let { MinuteWindow((it - USUAL_BEFORE_MINUTES).coerceAtLeast(0), (it + USUAL_AFTER_MINUTES).coerceAtMost(24 * 60)) }
        // いつもの時刻より前に「まだ学習していない」と言わない（夜型の人に夕方から催促しない）
        val beforeUsual = usual != null && m < usual

        val normalGap = spaced(cfg.minReminderIntervalMinutes)
        // 優先度：継続維持 > 再開 > いつもの時間 > 目標未達/未学習 > 朝の促進
        val candidate: Pair<NotificationType, String>? = when {
            // 夜のラストチャンス：前の通知から1時間空いていれば、間隔ルールより優先する
            ok(NotificationType.STREAK_KEEP, cfg.streakKeep) && input.streakBeforeToday >= 1 &&
                spaced(minOf(cfg.minReminderIntervalMinutes, STREAK_KEEP_MIN_GAP_MINUTES)) ->
                NotificationType.STREAK_KEEP to Messages.streakKeep(input.streakBeforeToday, remainingMin)

            !normalGap -> null

            ok(NotificationType.RESUME, cfg.resume) && input.consecutiveMissedDays >= 3 && input.todayMeasurable && input.todaySeconds == 0L ->
                NotificationType.RESUME to Messages.resume()

            // 「いつもの時間」は学習していないと断定しない文面なので、手動記録・タイマーだけで使う人にも出す
            usual != null && usualWindow!!.contains(m) && NotificationType.USUAL_TIME !in sentTypes && input.todaySeconds == 0L ->
                NotificationType.USUAL_TIME to Messages.usualTime(usual)

            ok(NotificationType.GOAL_REMAINING, cfg.goalRemaining) && input.todaySeconds > 0 ->
                NotificationType.GOAL_REMAINING to Messages.goalRemaining(remainingMin)

            // 計測不能時は「学習していない」と断定する通知を送らない
            ok(NotificationType.NOT_STARTED, cfg.notStarted) && input.todaySeconds == 0L && input.todayMeasurable && !beforeUsual ->
                NotificationType.NOT_STARTED to Messages.notStarted()

            // 学習リズムがわかっていれば、朝の決まった時間の促進は「いつもの時間」に置き換える
            ok(NotificationType.MORNING, cfg.morning) && input.todaySeconds == 0L && input.todayMeasurable && usual == null &&
                !(cfg.skipMorningWhenStreak && input.streakBeforeToday >= 1) ->
                NotificationType.MORNING to Messages.morning(input.goalSeconds)

            else -> null
        }
        if (candidate != null) {
            result += PlannedNotification(
                candidate.first, Messages.title(candidate.first), candidate.second,
                key(input.today, candidate.first), deliver = true, status = LogStatus.SENT,
            )
        }
        return result
    }

    fun key(date: LocalDate, type: NotificationType) = "$date:${type.name}"
}

/** 通知文面。ユーザーの責任を非難しない表現にする。 */
object Messages {
    fun title(type: NotificationType): String = when (type) {
        NotificationType.MORNING -> "今日も、少しだけ前へ。"
        NotificationType.NOT_STARTED -> "学習のお知らせ"
        NotificationType.GOAL_REMAINING -> "もう少しで目標達成"
        NotificationType.STREAK_KEEP -> "連続記録を続けよう"
        NotificationType.RESUME -> "おかえりなさい"
        NotificationType.USUAL_TIME -> "いつもの勉強の時間"
        NotificationType.SNOOZE -> "学習のお知らせ"
        NotificationType.ACHIEVEMENT -> "今日の目標達成！"
    }

    fun morning(goalSeconds: Int): String {
        val min = (goalSeconds / 60).coerceIn(1, 5)
        return "今日も${min}分だけ、進めてみよう！"
    }

    fun notStarted() = "今日はまだ学習アプリを開いていないよ。少しだけ始めてみませんか？"
    fun goalRemaining(remainingMin: Long) = "あと${remainingMin}分で今日の目標達成！"
    fun streakKeep(streak: Int, remainingMin: Long) = "${streak + 1}日間の記録まで、あと少し。（あと${remainingMin}分）"
    fun resume() = "今日からまた始めよう。1分だけでも大丈夫。"
    fun usualTime(minute: Int) = "そろそろ、いつもの勉強の時間（%d:%02dごろ）".format(minute / 60 % 24, minute % 60)
    fun snoozeGeneric() = "そろそろ学習してみませんか？少しだけでも前へ。"
    fun achievement(milestone: Int?) =
        if (milestone != null) "${milestone}日連続で目標達成！今日の目標もクリアです。おめでとう！" else "今日の目標達成！おめでとう！"
}
