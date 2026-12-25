package com.harugon.manalog.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.SizeF
import android.widget.RemoteViews
import com.harugon.manalog.MainActivity
import com.harugon.manalog.ManaLogApp
import com.harugon.manalog.R
import com.harugon.manalog.data.repository.DataSnapshot
import com.harugon.manalog.domain.logic.StatsCalculator
import kotlinx.coroutines.launch

/** ウィジェットに表示する値 */
data class WidgetData(
    val streak: Int,
    val todaySeconds: Long,
    val goalSeconds: Int,
    val hasApps: Boolean,
) {
    val achieved get() = todaySeconds >= goalSeconds

    companion object {
        fun from(snapshot: DataSnapshot, calc: StatsCalculator): WidgetData {
            val today = calc.day(calc.today)
            return WidgetData(calc.streak().current, today.totalSeconds, today.progressGoalSeconds, snapshot.apps.any { it.enabled })
        }

        /** ウィジェット選択画面のプレビュー用 */
        val SAMPLE = WidgetData(streak = 12, todaySeconds = 360, goalSeconds = 600, hasApps = true)
    }
}

/**
 * ホーム画面ウィジェット（P1 / F14）。
 * - 端末サイズに応じて小/中のレイアウトを切り替える（レスポンシブ RemoteViews）
 * - 画像はベクターのリソースのみを使い、API 37 の RemoteViews ビットマップ上限に抵触しない
 * - ウィジェット選択画面には生成プレビュー（setWidgetPreview）を登録する
 */
class ManaLogWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext as ManaLogApp
        val pending = goAsync()
        app.appScope.launch {
            try {
                WidgetUpdater.updateAll(context, app.container.repository.loadSnapshot())
            } finally {
                pending.finish()
            }
        }
    }
}

object WidgetUpdater {

    fun updateAll(context: Context, snapshot: DataSnapshot, now: Long = System.currentTimeMillis()) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, ManaLogWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val data = if (snapshot.settings.onboardingCompleted) {
            WidgetData.from(snapshot, StatsCalculator(snapshot.toStatsInput(now)))
        } else {
            WidgetData(0, 0, 600, hasApps = false)
        }
        val views = build(context, data)
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    /** ウィジェット選択画面に表示する生成プレビューを登録（レート制限があるため起動時に1回だけ試みる） */
    fun publishPreview(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        runCatching {
            manager.setWidgetPreview(
                ComponentName(context, ManaLogWidgetProvider::class.java),
                AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                build(context, WidgetData.SAMPLE),
            )
        }
    }

    fun build(context: Context, data: WidgetData): RemoteViews = RemoteViews(
        mapOf(
            SizeF(110f, 40f) to small(context, data),
            SizeF(220f, 100f) to medium(context, data),
        )
    )

    internal fun small(context: Context, d: WidgetData) = RemoteViews(context.packageName, R.layout.widget_small).apply {
        setTextViewText(R.id.widget_streak, "${d.streak}日連続")
        setTextViewText(R.id.widget_today, todayText(d))
        setOnClickPendingIntent(android.R.id.background, openApp(context))
        setContentDescription(android.R.id.background, description(d))
    }

    internal fun medium(context: Context, d: WidgetData) = RemoteViews(context.packageName, R.layout.widget_medium).apply {
        setTextViewText(R.id.widget_streak, "${d.streak}日連続")
        setTextViewText(R.id.widget_today, todayText(d))
        val percent = ((d.todaySeconds * 100) / d.goalSeconds.coerceAtLeast(1)).toInt().coerceIn(0, 100)
        setProgressBar(R.id.widget_progress, 100, percent, false)
        setColorStateList(
            R.id.widget_progress, "setProgressTintList",
            android.content.res.ColorStateList.valueOf(context.getColor(if (d.achieved) R.color.widget_achieved else R.color.brand_orange)),
        )
        setTextViewText(R.id.widget_status, statusText(d))
        setOnClickPendingIntent(android.R.id.background, openApp(context))
        setOnClickPendingIntent(R.id.widget_study, startStudy(context))
        setContentDescription(android.R.id.background, description(d))
    }

    private fun todayText(d: WidgetData) = "${d.todaySeconds / 60} / ${d.goalSeconds / 60}分"

    private fun statusText(d: WidgetData): String {
        val remaining = ((d.goalSeconds - d.todaySeconds + 59) / 60).coerceAtLeast(1)
        return when {
            !d.hasApps -> "学習アプリを登録しましょう"
            d.achieved -> "今日の目標達成！"
            d.todaySeconds > 0 -> "あと${remaining}分で目標達成"
            else -> "今日も、少しだけ前へ。"
        }
    }

    private fun description(d: WidgetData) = "まなログ。${d.streak}日連続。今日 ${d.todaySeconds / 60}分、目標 ${d.goalSeconds / 60}分。${statusText(d)}"

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 31,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** 「学習する」：学習セッション（Live Update）を開始して対象アプリを開く */
    private fun startStudy(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 32,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_ROUTE, MainActivity.ROUTE_STUDY),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
