package com.harugon.manalog.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.harugon.manalog.ManaLogApp
import kotlinx.coroutines.launch

/** 学習セッションの「終了」操作と、ユーザーによるスワイプ消去（再表示しない） */
class LiveSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_STOP && intent.action != ACTION_DISMISSED) return
        val app = context.applicationContext as ManaLogApp
        val pending = goAsync()
        app.appScope.launch {
            try {
                app.container.liveSession.stop()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_STOP = "com.harugon.manalog.action.LIVE_STOP"
        const val ACTION_DISMISSED = "com.harugon.manalog.action.LIVE_DISMISSED"
    }
}
