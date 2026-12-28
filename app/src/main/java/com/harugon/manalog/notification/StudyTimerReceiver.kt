package com.harugon.manalog.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.harugon.manalog.ManaLogApp
import kotlinx.coroutines.launch

/** 勉強タイマーの通知ボタン（一時停止・再開・休憩スキップ・終了して記録）と、切り替わり時刻のアラーム */
class StudyTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as ManaLogApp
        val timer = app.container.studyTimer
        val pending = goAsync()
        app.appScope.launch {
            try {
                when (intent.action) {
                    ACTION_PAUSE -> timer.pause()
                    ACTION_RESUME -> timer.resume()
                    ACTION_SKIP_BREAK -> timer.skipBreak()
                    ACTION_ALARM -> timer.reconcile()
                    ACTION_FINISH -> {
                        val result = timer.finish(memo = null, record = true)
                        if (result != null && result.recordedSeconds > 0) {
                            app.container.studyTimerNotifier.showRecorded(timer.subjectName(result.groupId), result.recordedSeconds, timer.mascotLevel())
                            // 記録で目標を達成した場合の達成通知など
                            runCatching { app.container.syncUseCase.sync() }
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_PAUSE = "com.harugon.manalog.action.TIMER_PAUSE"
        const val ACTION_RESUME = "com.harugon.manalog.action.TIMER_RESUME"
        const val ACTION_SKIP_BREAK = "com.harugon.manalog.action.TIMER_SKIP_BREAK"
        const val ACTION_FINISH = "com.harugon.manalog.action.TIMER_FINISH"
        const val ACTION_ALARM = "com.harugon.manalog.action.TIMER_ALARM"
    }
}
