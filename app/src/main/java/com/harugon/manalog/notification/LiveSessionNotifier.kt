package com.harugon.manalog.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import com.harugon.manalog.MainActivity
import com.harugon.manalog.R
import com.harugon.manalog.domain.logic.MascotMood
import java.time.Duration
import java.time.Instant

/**
 * 学習セッションの Live Update（Android 16 の昇格通知 + Android 17 の MetricStyle / セマンティックカラー）。
 */
class LiveSessionNotifier(private val context: Context) {

    private val nm get() = context.getSystemService(NotificationManager::class.java)

    fun createChannel() {
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_LIVE, "学習セッション", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "ホームから学習アプリを開いたとき、目標達成までの残り時間をライブ表示します"
                setSound(null, null)
                enableVibration(false)
            }
        )
    }

    /** ユーザーが Live Update（昇格通知）を許可しているか */
    fun canPromote(): Boolean = nm.canPostPromotedNotifications()

    fun promotionSettingsIntent(): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun showRunning(
        appName: String?,
        running: Boolean,
        remainingSeconds: Long,
        todaySeconds: Long,
        streakDays: Int,
        now: Long,
        launchIntent: Intent?,
        level: Int,
    ) {
        val countdown = if (running) {
            Notification.Metric.TimeDifference.forTimer(
                Instant.ofEpochMilli(now + remainingSeconds * 1000),
                Notification.Metric.TimeDifference.FORMAT_CHRONOMETER,
            )
        } else {
            Notification.Metric.TimeDifference.forPausedTimer(
                Duration.ofSeconds(remainingSeconds),
                Notification.Metric.TimeDifference.FORMAT_CHRONOMETER,
            )
        }
        val style = Notification.MetricStyle()
            .addMetric(Notification.Metric(countdown, "目標まで", Notification.SEMANTIC_STYLE_CAUTION))
            .addMetric(Notification.Metric(Notification.Metric.FixedInt((todaySeconds / 60).toInt(), "分"), "今日"))
            .addMetric(Notification.Metric(Notification.Metric.FixedInt(streakDays, "日"), "連続"))
            .setCriticalMetric(0) // ステータスバーのチップには残り時間を出す

        val remainingMin = ((remainingSeconds + 59) / 60).coerceAtLeast(1)
        val text = if (running) {
            semantic("あと${remainingMin}分で今日の目標達成", Notification.SEMANTIC_STYLE_CAUTION)
        } else {
            semantic("一時停止中・学習アプリを開くと再開します", Notification.SEMANTIC_STYLE_INFO)
        }
        val title = when {
            !running -> "学習セッション（一時停止中）"
            appName != null -> "学習中：$appName"
            else -> "学習中"
        }
        val builder = Notification.Builder(context, CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_stat_manalog)
            .setLargeIcon(MascotIcon.bitmap(level, if (running) MascotMood.CHEER else MascotMood.IDLE))
            .setColor(context.getColor(R.color.brand_green))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(style)
            .setOngoing(true)
            .setRequestPromotedOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setContentIntent(contentIntent(launchIntent))
            .setDeleteIntent(receiverIntent(LiveSessionReceiver.ACTION_DISMISSED, 21))
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(context, R.drawable.ic_stat_manalog),
                    "終了",
                    receiverIntent(LiveSessionReceiver.ACTION_STOP, 22),
                ).build()
            )
        notifySafely(builder.build())
    }

    fun showAchieved(todaySeconds: Long, streakDays: Int, milestone: Int?, level: Int) {
        val style = Notification.MetricStyle()
            .addMetric(Notification.Metric(Notification.Metric.FixedInt((todaySeconds / 60).toInt(), "分"), "今日", Notification.SEMANTIC_STYLE_SAFE))
            .addMetric(Notification.Metric(Notification.Metric.FixedInt(streakDays, "日"), "連続", Notification.SEMANTIC_STYLE_SAFE))
        val title = if (milestone != null) "${milestone}日間の学習達成！" else "今日の目標達成！"
        // ライブ表示のチャンネルは音も振動もないので、達成のお知らせとして届ける
        val builder = Notification.Builder(context, NotificationHelper.CHANNEL_ACHIEVEMENT)
            .setSmallIcon(R.drawable.ic_stat_manalog)
            .setLargeIcon(MascotIcon.bitmap(level, MascotMood.CELEBRATE))
            .setColor(context.getColor(R.color.brand_green))
            .setContentTitle(title)
            .setContentText(semantic("おめでとう！今日も少しだけ前へ進めました。", Notification.SEMANTIC_STYLE_SAFE))
            .setStyle(style)
            .setAutoCancel(true)
            .setTimeoutAfter(30 * 60_000L)
            .setContentIntent(contentIntent(null))
        notifySafely(builder.build())
    }

    fun cancel() = nm.cancel(ID_LIVE)

    private fun semantic(text: String, style: Int): CharSequence = SpannableString(text).apply {
        setSpan(Notification.createSemanticStyleAnnotation(style), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun notifySafely(n: Notification) {
        try {
            nm.notify(ID_LIVE, n)
        } catch (_: SecurityException) {
        }
    }

    private fun contentIntent(launchIntent: Intent?): PendingIntent =
        if (launchIntent != null) {
            PendingIntent.getActivity(context, 23, launchIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        } else {
            PendingIntent.getActivity(
                context, 24,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

    private fun receiverIntent(action: String, requestCode: Int): PendingIntent = PendingIntent.getBroadcast(
        context, requestCode,
        Intent(context, LiveSessionReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val CHANNEL_LIVE = "live_session"
        const val ID_LIVE = 1003
    }
}
