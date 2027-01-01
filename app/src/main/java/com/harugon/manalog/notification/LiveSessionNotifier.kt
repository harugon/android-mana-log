package com.harugon.manalog.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.provider.Settings
import com.harugon.manalog.MainActivity
import com.harugon.manalog.R
import com.harugon.manalog.domain.logic.LiveRoad
import com.harugon.manalog.domain.logic.MascotMood

/**
 * 学習セッションの Live Update（昇格通知）。目標への道のりを ProgressStyle で見せる。
 * 時計が主役の勉強タイマーは MetricStyle を使う（[StudyTimerNotifier]）。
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

    /**
     * 学習ロード：ともしびが、今日の目標（ゴールの旗）へ向かって進む。
     * 残り時間は見出しの行とステータスバーのチップで、更新を待たずに減っていく。
     * @param subject 教科（なければアプリ名）
     */
    fun showRunning(
        subject: String?,
        running: Boolean,
        remainingSeconds: Long,
        todaySeconds: Long,
        startedAt: Long,
        now: Long,
        launchIntent: Intent?,
        level: Int,
    ) {
        val road = LiveRoad.of(running, todaySeconds, remainingSeconds, sinceStartMillis = now - startedAt)
        val green = context.getColor(R.color.brand_green)
        val style = Notification.ProgressStyle()
            .setStyledByProgress(true)
            .setProgress(road.position)
            .setProgressSegments(listOf(Notification.ProgressStyle.Segment(LiveRoad.LENGTH).setColor(green)))
            .setProgressPoints(LiveRoad.MILESTONES.map { Notification.ProgressStyle.Point(it).setColor(context.getColor(R.color.brand_orange)) })
            .setProgressTrackerIcon(Icon.createWithBitmap(MascotIcon.tracker(level, road.scene)))
            .setProgressEndIcon(Icon.createWithResource(context, R.drawable.ic_goal_flag))
        val builder = Notification.Builder(context, CHANNEL_LIVE)
            .setSmallIcon(if (running) R.drawable.ic_stat_focus else R.drawable.ic_stat_pause)
            .setLargeIcon(MascotIcon.bitmap(level, road.scene))
            .setColor(green)
            .setContentTitle(road.title)
            .setContentText(road.text)
            .setSubText(subject)
            .setStyle(style)
            .setOngoing(true)
            .setRequestPromotedOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setContentIntent(contentIntent(launchIntent))
            .setDeleteIntent(receiverIntent(LiveSessionReceiver.ACTION_DISMISSED, 21))
        if (running) {
            builder.setWhen(now + remainingSeconds * 1000).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
        } else {
            builder.setShowWhen(false).setShortCriticalText("ひと休み")
        }
        if (launchIntent != null) builder.addAction(action("学習に戻る", contentIntent(launchIntent)))
        builder.addAction(action("終了", receiverIntent(LiveSessionReceiver.ACTION_STOP, 22)))
        notifySafely(builder.build())
    }

    /** ゴール。育てた森で喜ぶ、ともしびの絵でお祝いする（Live Update ではなく、ふつうの通知） */
    fun showAchieved(todaySeconds: Long, streakDays: Int, milestone: Int?, level: Int, picture: Bitmap?) {
        val title = if (milestone != null) "${milestone}日間の学習達成！" else "今日の目標達成！"
        val text = "今日は${todaySeconds / 60}分、${streakDays}日連続だよ。一緒にゴールできたね！"
        // ライブ表示のチャンネルは音も振動もないので、達成のお知らせとして届ける
        val builder = Notification.Builder(context, NotificationHelper.CHANNEL_ACHIEVEMENT)
            .setSmallIcon(R.drawable.ic_stat_manalog)
            .setLargeIcon(MascotIcon.bitmap(level, MascotMood.CELEBRATE))
            .setColor(context.getColor(R.color.brand_green))
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setTimeoutAfter(30 * 60_000L)
            .setContentIntent(contentIntent(null))
        if (picture != null) {
            builder.setStyle(
                Notification.BigPictureStyle().bigPicture(picture).bigLargeIcon(null as Icon?).setSummaryText(text)
                    .setContentDescription(NotificationHelper.PICTURE_DESCRIPTION),
            )
        }
        notifySafely(builder.build())
    }

    fun cancel() = nm.cancel(ID_LIVE)

    private fun action(label: String, intent: PendingIntent): Notification.Action =
        Notification.Action.Builder(Icon.createWithResource(context, R.drawable.ic_stat_manalog), label, intent).build()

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
