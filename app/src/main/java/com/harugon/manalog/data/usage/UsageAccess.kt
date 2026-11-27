package com.harugon.manalog.data.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import android.provider.Settings
import com.harugon.manalog.domain.logic.RawUsageEvent

/**
 * 使用状況へのアクセス（PACKAGE_USAGE_STATS）の確認と、イベント取得。
 */
class UsageAccess(private val context: Context) {

    fun hasPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    fun settingsIntent(): Intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * [begin, end) のイベントを取得する。
     * 計測対象アプリのイベントと、画面消灯・ロック・電源系のイベントだけを返す（未登録アプリの詳細は保持しない）。
     */
    fun queryEvents(begin: Long, end: Long, packages: Set<String>): List<RawUsageEvent> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usm.queryEvents(begin, end) ?: return emptyList()
        val out = ArrayList<RawUsageEvent>()
        val ev = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            val type = when (ev.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> RawUsageEvent.Type.ACTIVITY_RESUMED
                UsageEvents.Event.ACTIVITY_PAUSED -> RawUsageEvent.Type.ACTIVITY_PAUSED
                UsageEvents.Event.ACTIVITY_STOPPED -> RawUsageEvent.Type.ACTIVITY_STOPPED
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> RawUsageEvent.Type.SCREEN_NON_INTERACTIVE
                UsageEvents.Event.KEYGUARD_SHOWN -> RawUsageEvent.Type.KEYGUARD_SHOWN
                UsageEvents.Event.DEVICE_SHUTDOWN -> RawUsageEvent.Type.DEVICE_SHUTDOWN
                UsageEvents.Event.DEVICE_STARTUP -> RawUsageEvent.Type.DEVICE_STARTUP
                else -> null
            } ?: continue
            val isAppEvent = type == RawUsageEvent.Type.ACTIVITY_RESUMED ||
                type == RawUsageEvent.Type.ACTIVITY_PAUSED ||
                type == RawUsageEvent.Type.ACTIVITY_STOPPED
            if (isAppEvent && ev.packageName !in packages) continue
            out += RawUsageEvent(
                timestamp = ev.timeStamp,
                packageName = if (isAppEvent) ev.packageName else "",
                className = if (isAppEvent) ev.className else null,
                type = type,
            )
        }
        return out
    }
}
