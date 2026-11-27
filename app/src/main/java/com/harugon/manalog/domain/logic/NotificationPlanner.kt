package com.harugon.manalog.domain.logic

import java.time.LocalDate

/** 通知種別（仕様 7） */
enum class NotificationType(val label: String, val isReminder: Boolean) {
    MORNING("朝の学習促進", true),
    NOT_STARTED("未学習", true),
    GOAL_REMAINING("目標未達", true),
    STREAK_KEEP("継続維持", true),
    RESUME("再開", true),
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
    val maxRemindersPerDay: Int = 2,
    val minReminderIntervalMinutes: Int = 180,
    /** 前日までの連続記録がある場合は朝の促進を省略し、夕方・夜枠を確保する */
    val skipMorningWhenStreak: Boolean = true,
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
        if (sentReminders.size >= cfg.maxRemindersPerDay) return result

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

        val last = sentReminders.maxOfOrNull { it.sentAt }
        if (last != null && input.nowMillis - last < cfg.minReminderIntervalMinutes * 60_000L) return result

        val m = input.minuteOfDay
        fun ok(type: NotificationType, rule: ReminderRule) = rule.enabled && rule.window.contains(m) && type !in sentTypes

        // 優先度：継続維持 > 再開 > 目標未達/未学習 > 朝の促進
        val candidate: Pair<NotificationType, String>? = when {
            ok(NotificationType.STREAK_KEEP, cfg.streakKeep) && input.streakBeforeToday >= 1 ->
                NotificationType.STREAK_KEEP to Messages.streakKeep(input.streakBeforeToday, remainingMin)

            ok(NotificationType.RESUME, cfg.resume) && input.consecutiveMissedDays >= 3 && input.todayMeasurable && input.todaySeconds == 0L ->
                NotificationType.RESUME to Messages.resume()

            ok(NotificationType.GOAL_REMAINING, cfg.goalRemaining) && input.todaySeconds > 0 ->
                NotificationType.GOAL_REMAINING to Messages.goalRemaining(remainingMin)

            // 計測不能時は「学習していない」と断定する通知を送らない
            ok(NotificationType.NOT_STARTED, cfg.notStarted) && input.todaySeconds == 0L && input.todayMeasurable ->
                NotificationType.NOT_STARTED to Messages.notStarted()

            ok(NotificationType.MORNING, cfg.morning) && input.todaySeconds == 0L && input.todayMeasurable &&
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
    fun snoozeGeneric() = "そろそろ学習してみませんか？少しだけでも前へ。"
    fun achievement(milestone: Int?) =
        if (milestone != null) "${milestone}日連続で目標達成！今日の目標もクリアです。おめでとう！" else "今日の目標達成！おめでとう！"
}
