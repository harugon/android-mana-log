package com.harugon.manalog.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.harugon.manalog.MainActivity
import com.harugon.manalog.R
import com.harugon.manalog.domain.logic.NotificationType
import com.harugon.manalog.domain.logic.PlannedNotification

class NotificationHelper(private val context: Context) {

    fun createChannels() {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDER, "学習リマインダー", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "学習状況に合わせた応援通知"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ACHIEVEMENT, "達成のお知らせ", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "目標達成・連続達成の通知"
            }
        )
    }

    fun hasPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /**
     * @param launchIntent 未達通知のタップ先（登録済み対象アプリ）。null の場合はアプリ選択画面へ。
     */
    fun show(planned: PlannedNotification, launchIntent: Intent?) {
        if (!hasPermission()) return
        val isAchievement = planned.type == NotificationType.ACHIEVEMENT
        val contentIntent = if (isAchievement) {
            mainActivityIntent(route = null, requestCode = 10)
        } else {
            studyIntent(launchIntent, requestCode = 11)
        }
        val builder = NotificationCompat.Builder(context, if (isAchievement) CHANNEL_ACHIEVEMENT else CHANNEL_REMINDER)
            .setSmallIcon(R.drawable.ic_stat_manalog)
            .setColor(ContextCompat.getColor(context, R.color.brand_green))
            .setContentTitle(planned.title)
            .setContentText(planned.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(planned.text))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setCategory(if (isAchievement) NotificationCompat.CATEGORY_STATUS else NotificationCompat.CATEGORY_REMINDER)

        if (!isAchievement) {
            builder.addAction(0, "学習する", studyIntent(launchIntent, requestCode = 12))
            val snooze = PendingIntent.getBroadcast(
                context, 13,
                Intent(context, SnoozeReceiver::class.java).setAction(SnoozeReceiver.ACTION_SNOOZE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "1時間後に再通知", snooze)
        }
        try {
            NotificationManagerCompat.from(context).notify(if (isAchievement) ID_ACHIEVEMENT else ID_REMINDER, builder.build())
        } catch (_: SecurityException) {
            // 通知権限が直前に取り消された場合
        }
    }

    private fun studyIntent(launchIntent: Intent?, requestCode: Int): PendingIntent =
        if (launchIntent != null) {
            PendingIntent.getActivity(context, requestCode, launchIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        } else {
            mainActivityIntent(route = MainActivity.ROUTE_APPS, requestCode = requestCode)
        }

    private fun mainActivityIntent(route: String?, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { if (route != null) putExtra(MainActivity.EXTRA_ROUTE, route) }
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun cancelReminder() = NotificationManagerCompat.from(context).cancel(ID_REMINDER)

    fun cancelAll() = NotificationManagerCompat.from(context).cancelAll()

    companion object {
        const val CHANNEL_REMINDER = "reminder"
        const val CHANNEL_ACHIEVEMENT = "achievement"
        const val ID_REMINDER = 1001
        const val ID_ACHIEVEMENT = 1002
    }
}
