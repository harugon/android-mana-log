package com.harugon.manalog.notification

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import com.harugon.manalog.MainActivity
import com.harugon.manalog.R
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.logic.StudyTimerState
import com.harugon.manalog.domain.logic.TimerEvent
import com.harugon.manalog.domain.logic.TimerMode
import com.harugon.manalog.domain.logic.TimerPhase
import com.harugon.manalog.haptics.HapticPlayer
import java.time.Duration
import java.time.Instant

/**
 * 勉強タイマーの通知。
 * - 動いている間：Live Update（MetricStyle のタイマー／ストップウォッチ）。アプリを閉じても時計が進む
 * - フェーズの切り替わり：音とバイブで知らせる通知
 * - 切り替わり時刻のアラーム（常駐サービスは使わない）
 */
class StudyTimerNotifier(private val context: Context) {

    private val nm get() = context.getSystemService(NotificationManager::class.java)
    private val alarms get() = context.getSystemService(AlarmManager::class.java)

    fun createChannels() {
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RUNNING, "勉強タイマー", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "動いている勉強タイマーの残り時間・経過時間を表示します"
                setSound(null, null)
                enableVibration(false)
            }
        )
        nm.replaceChannel(
            OLD_CHANNEL_ALERT,
            NotificationChannel(CHANNEL_ALERT, "タイマーのお知らせ", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "集中・休憩・タイマーの終わりを音とバイブで知らせます"
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).build(),
                )
                setVibrationEffect(HapticPlayer.notice())
                enableVibration(true)
            },
            keepVibrationOff = true,
        )
    }

    /** 時間ぴったりに知らせられるか（正確なアラームの許可） */
    fun canScheduleExact(): Boolean = alarms.canScheduleExactAlarms()

    fun exactAlarmSettingsIntent(): Intent =
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * 動いている（一時停止中を含む）タイマーの通知。
     * @param subject 教科名（なしは null）
     */
    fun showRunning(state: StudyTimerState, subject: String?, now: Long) {
        val running = state.isRunning
        val remaining = state.remaining(now)
        val inBreak = state.phase == TimerPhase.BREAK
        val clock = when {
            remaining == null && running -> Notification.Metric.TimeDifference.forStopwatch(
                Instant.ofEpochMilli(now - state.phaseElapsed(now)), Notification.Metric.TimeDifference.FORMAT_CHRONOMETER,
            )
            remaining == null -> Notification.Metric.TimeDifference.forPausedStopwatch(
                Duration.ofMillis(state.phaseElapsed(now)), Notification.Metric.TimeDifference.FORMAT_CHRONOMETER,
            )
            running -> Notification.Metric.TimeDifference.forTimer(
                Instant.ofEpochMilli(now + remaining), Notification.Metric.TimeDifference.FORMAT_CHRONOMETER,
            )
            else -> Notification.Metric.TimeDifference.forPausedTimer(
                Duration.ofMillis(remaining), Notification.Metric.TimeDifference.FORMAT_CHRONOMETER,
            )
        }
        val every = state.config.longBreakEvery
        val clockLabel = when {
            inBreak -> "休憩終了まで"
            remaining == null -> "経過時間"
            else -> "残り時間"
        }
        val style = Notification.MetricStyle()
            .addMetric(
                Notification.Metric(
                    clock, clockLabel,
                    if (inBreak) Notification.SEMANTIC_STYLE_SAFE else Notification.SEMANTIC_STYLE_INFO,
                )
            )
        val focused = Notification.Metric(Notification.Metric.FixedInt((state.focusMillis(now) / 60_000).toInt(), "分"), "集中済み")
        when {
            inBreak -> style.addMetric(focused)
                .addMetric(Notification.Metric(Notification.Metric.FixedText("${state.round + 1}回目"), "次の集中"))
            state.mode == TimerMode.POMODORO -> style.addMetric(subjectMetric(subject))
                .addMetric(Notification.Metric(Notification.Metric.FixedText("${state.round % every + 1} / ${every}回"), "集中"))
            else -> style.addMetric(subjectMetric(subject)).addMetric(focused)
        }
        style.setCriticalMetric(0) // ステータスバーのチップには時計を出す

        // MetricStyle は大きなアイコンも本文も表示しない。昇格するとタイトルの代わりに時計が出るので、状態は見出しの行（subText）にも書く。
        // タイトルも見出しの行に並ぶので、切れないように7文字までにする
        val (title, status) = when {
            state.isWaitingFocus && state.round > 0 -> "次も一緒に！" to "休憩おわり"
            !running -> "待ってるね" to "一時停止中"
            inBreak && state.round % every == 0 -> "ゆっくり休もう" to "長い休憩"
            inBreak -> "少し休憩しよう" to "休憩中"
            else -> "集中しよう" to "集中中"
        }
        val icon = when {
            !running -> R.drawable.ic_stat_pause
            inBreak -> R.drawable.ic_stat_break
            else -> R.drawable.ic_stat_focus
        }
        val builder = Notification.Builder(context, CHANNEL_RUNNING)
            .setSmallIcon(icon)
            .setColor(context.getColor(R.color.brand_green))
            .setContentTitle(title)
            .setSubText(status)
            .setStyle(style)
            .setOngoing(true)
            .setRequestPromotedOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setContentIntent(openTimer(30))
        when {
            inBreak -> builder.addAction(action("休憩をスキップ", StudyTimerReceiver.ACTION_SKIP_BREAK, 31))
            running -> builder.addAction(action("一時停止", StudyTimerReceiver.ACTION_PAUSE, 32))
            else -> builder.addAction(action(if (state.isWaitingFocus) "集中をはじめる" else "再開", StudyTimerReceiver.ACTION_RESUME, 33))
        }
        builder.addAction(action("終了して記録", StudyTimerReceiver.ACTION_FINISH, 34))
        notifySafely(ID_RUNNING, builder.build())
    }

    private fun subjectMetric(subject: String?) = Notification.Metric(Notification.Metric.FixedText(subject ?: "なし"), "教科")

    /** フェーズの切り替わりを音とバイブで知らせる */
    fun alert(event: TimerEvent, state: StudyTimerState, subject: String?, level: Int) {
        val (title, text) = when (event) {
            is TimerEvent.FocusDone -> "集中おつかれさま！" to "${state.config.focusMinutes}分の集中が終わりました。${event.breakMillis / 60_000}分休憩しましょう。"
            TimerEvent.BreakDone -> "休憩おわり" to "次の集中をはじめましょう。"
            TimerEvent.CountdownDone -> "タイマー終了" to "${subject?.let { "$it を" } ?: ""}${state.config.countdownMinutes}分学習しました。タップして記録しましょう。"
            TimerEvent.LimitReached -> "タイマーを止めました" to "続けて計れる12時間に達しました。タップして記録しましょう。"
        }
        val needsRecord = event == TimerEvent.CountdownDone || event == TimerEvent.LimitReached
        val builder = Notification.Builder(context, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_stat_manalog)
            .setLargeIcon(MascotIcon.bitmap(level, if (event == TimerEvent.BreakDone) MascotMood.CHEER else MascotMood.CELEBRATE))
            .setColor(context.getColor(R.color.brand_green))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(openTimer(35))
        if (needsRecord) {
            builder.addAction(action("記録する", StudyTimerReceiver.ACTION_FINISH, 36))
        } else {
            builder.setTimeoutAfter(10 * 60_000L)
        }
        notifySafely(ID_ALERT, builder.build())
    }

    /** 通知から記録したときの確認 */
    fun showRecorded(subject: String?, seconds: Long, level: Int) {
        val minutes = (seconds / 60).coerceAtLeast(1)
        val builder = Notification.Builder(context, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_stat_manalog)
            .setLargeIcon(MascotIcon.bitmap(level, MascotMood.CELEBRATE))
            .setColor(context.getColor(R.color.brand_green))
            .setContentTitle("${minutes}分を記録しました")
            .setContentText(subject?.let { "教科：$it" } ?: "勉強タイマー")
            .setAutoCancel(true)
            .setTimeoutAfter(60_000L)
            .setContentIntent(openTimer(37))
        notifySafely(ID_ALERT, builder.build())
    }

    fun cancelRunning() = nm.cancel(ID_RUNNING)

    fun cancelAll() {
        nm.cancel(ID_RUNNING)
        nm.cancel(ID_ALERT)
        cancelAlarm()
    }

    /** 次の切り替わり時刻にアラームを予約する（許可があれば時間ぴったり、なければ多少遅れることがある） */
    fun scheduleAlarm(at: Long) {
        val pi = alarmIntent()
        try {
            if (alarms.canScheduleExactAlarms()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (_: SecurityException) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun cancelAlarm() = alarms.cancel(alarmIntent())

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        context, 38,
        Intent(context, StudyTimerReceiver::class.java).setAction(StudyTimerReceiver.ACTION_ALARM),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun action(label: String, action: String, requestCode: Int): Notification.Action =
        Notification.Action.Builder(
            Icon.createWithResource(context, R.drawable.ic_stat_manalog),
            label,
            PendingIntent.getBroadcast(
                context, requestCode,
                Intent(context, StudyTimerReceiver::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        ).build()

    private fun openTimer(requestCode: Int): PendingIntent = PendingIntent.getActivity(
        context, requestCode,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_ROUTE, MainActivity.ROUTE_TIMER),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun notifySafely(id: Int, n: Notification) {
        try {
            nm.notify(id, n)
        } catch (_: SecurityException) {
        }
    }

    companion object {
        const val CHANNEL_RUNNING = "study_timer"
        const val CHANNEL_ALERT = "study_timer_alert_v2"
        private const val OLD_CHANNEL_ALERT = "study_timer_alert"
        const val ID_RUNNING = 1004
        const val ID_ALERT = 1005
    }
}
