package com.harugon.manalog.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent

/** 画面（他アプリ・設定画面）を開く。開けなかった場合は false */
fun Context.tryStart(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}
