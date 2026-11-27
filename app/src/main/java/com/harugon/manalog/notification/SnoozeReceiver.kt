package com.harugon.manalog.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.harugon.manalog.ManaLogApp

/** 通知アクション「1時間後に再通知」 */
class SnoozeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SNOOZE) return
        val container = (context.applicationContext as ManaLogApp).container
        container.notificationHelper.cancelReminder()
        container.workScheduler.scheduleSnooze()
    }

    companion object {
        const val ACTION_SNOOZE = "com.harugon.manalog.action.SNOOZE"
    }
}
