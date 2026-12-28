package com.harugon.manalog.notification

import android.app.NotificationChannel
import android.app.NotificationManager

/**
 * 通知チャンネルを新しいものに置き換える。チャンネルの振動は作ったあとに変えられないため、ID を変えて作り直す。
 * ユーザーが変えた重要度（オフを含む）と音は、古いチャンネルから引き継ぐ。
 */
internal fun NotificationManager.replaceChannel(oldId: String, channel: NotificationChannel, keepVibrationOff: Boolean) {
    val old = getNotificationChannel(oldId)
    if (old != null) {
        channel.importance = old.importance
        channel.setSound(old.sound, old.audioAttributes)
        if (keepVibrationOff && !old.shouldVibrate()) channel.enableVibration(false)
    }
    createNotificationChannel(channel)
    if (old != null) deleteNotificationChannel(oldId)
}
