package com.harugon.manalog.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.SizeF
import android.widget.RemoteViews
import com.harugon.manalog.MainActivity
import com.harugon.manalog.ManaLogApp
import com.harugon.manalog.R
import com.harugon.manalog.data.repository.DataSnapshot
import com.harugon.manalog.domain.logic.GrowthCalculator
import com.harugon.manalog.domain.logic.StatsCalculator
import com.harugon.manalog.domain.logic.WidgetLook
import com.harugon.manalog.domain.model.GrowthState
import com.harugon.manalog.ui.forest.ForestRenderer
import com.harugon.manalog.ui.forest.ForestScene
import com.harugon.manalog.ui.forest.ForestScenes
import kotlinx.coroutines.launch

/** ともしび育成ウィジェットに表示する値 */
data class TomoshibiWidgetData(
    val growth: GrowthState,
    val scene: ForestScene,
    /** 時間帯と今日の学習で変わる、表情・しぐさ・ひとこと */
    val look: WidgetLook,
) {
    val levelText get() = "Lv.${growth.level.level} ${growth.level.title}"
    val progressPercent get() = (growth.progress * 100).toInt().coerceIn(0, 100)

    companion object {
        fun from(snapshot: DataSnapshot, now: Long): TomoshibiWidgetData {
            val input = snapshot.toStatsInput(now)
            val calc = StatsCalculator(input)
            val today = calc.day(calc.today)
            val growth = GrowthCalculator.compute(input)
            val look = WidgetLook.of(WidgetLook.hourOf(now), today.achieved, today.isRestDay, today.totalSeconds, today.remainingSeconds)
            return TomoshibiWidgetData(growth, ForestScenes.of(growth, snapshot.settings.growth, now), look)
        }

        /** 初期設定がまだのとき */
        fun empty(now: Long): TomoshibiWidgetData {
            val look = WidgetLook.of(WidgetLook.hourOf(now), achieved = false, isRestDay = false, todaySeconds = 0, remainingSeconds = 0)
            return TomoshibiWidgetData(GrowthCalculator.stateOf(0, 0), ForestScene(stage = 1), look)
        }

        /** ウィジェット選択画面のプレビュー用 */
        fun sample(): TomoshibiWidgetData {
            val growth = GrowthCalculator.stateOf(confirmedMillis = 780 * 60_000L, longestStreak = 8)
            return TomoshibiWidgetData(growth, ForestScene(stage = growth.stage.level, items = growth.unlockedIds), WidgetLook.of(12, achieved = false, isRestDay = false, todaySeconds = 360, remainingSeconds = 240))
        }
    }
}

/**
 * ともしび育成ウィジェット（P1）。
 * - 静止画のみで、常時アニメーションは行わない。時間帯と今日の学習に合わせて表情としぐさを変える（[WidgetLook]）
 * - 画像は小さく描いて RemoteViews のビットマップ上限に収める
 * - 更新は既存の同期処理（定期Worker・画面復帰）に合わせて行い、新しい定期処理は追加しない
 */
class TomoshibiWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext as ManaLogApp
        val pending = goAsync()
        app.appScope.launch {
            try {
                TomoshibiWidgetUpdater.updateAll(context, app.container.repository.loadSnapshot())
            } finally {
                pending.finish()
            }
        }
    }
}

object TomoshibiWidgetUpdater {

    private const val FOREST_W = 480
    private const val FOREST_H = 270

    fun updateAll(context: Context, snapshot: DataSnapshot, now: Long = System.currentTimeMillis()) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, TomoshibiWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val data = if (snapshot.settings.onboardingCompleted) {
            TomoshibiWidgetData.from(snapshot, now)
        } else {
            TomoshibiWidgetData.empty(now)
        }
        val views = build(context, data)
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    fun publishPreview(context: Context) {
        runCatching {
            AppWidgetManager.getInstance(context).setWidgetPreview(
                ComponentName(context, TomoshibiWidgetProvider::class.java),
                AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                build(context, TomoshibiWidgetData.sample()),
            )
        }
    }

    fun build(context: Context, data: TomoshibiWidgetData): RemoteViews {
        val mascot = WidgetMascot.render(data.growth.level.level, data.look)
        return RemoteViews(
            mapOf(
                SizeF(110f, 40f) to small(context, data, mascot),
                SizeF(110f, 110f) to tall(context, data, mascot),
                SizeF(220f, 110f) to medium(context, data, forest(data), mascot),
            )
        )
    }

    /** 背景の森。ともしびは手前に大きく重ねるので、ここには描かない */
    internal fun forest(d: TomoshibiWidgetData): Bitmap =
        ForestRenderer.render(d.scene, d.growth.level.level, d.look.mood, FOREST_W, FOREST_H, withMascot = false)

    internal fun tall(context: Context, d: TomoshibiWidgetData, mascot: Bitmap) =
        WidgetMascot.tall(context, mascot, d.levelText, d.look.line, description(d), openForest(context))

    internal fun small(context: Context, d: TomoshibiWidgetData, mascot: Bitmap) = RemoteViews(context.packageName, R.layout.widget_tomoshibi_small).apply {
        setImageViewBitmap(R.id.widget_mascot, mascot)
        setTextViewText(R.id.widget_level, d.levelText)
        setProgressBar(R.id.widget_level_progress, 100, d.progressPercent, false)
        setOnClickPendingIntent(android.R.id.background, openForest(context))
        setContentDescription(android.R.id.background, description(d))
    }

    internal fun medium(context: Context, d: TomoshibiWidgetData, forest: Bitmap, mascot: Bitmap) = RemoteViews(context.packageName, R.layout.widget_tomoshibi_medium).apply {
        setImageViewBitmap(R.id.widget_forest, forest)
        setImageViewBitmap(R.id.widget_mascot, mascot)
        setTextViewText(R.id.widget_level, d.levelText)
        setTextViewText(R.id.widget_today, d.look.line)
        setOnClickPendingIntent(android.R.id.background, openForest(context))
        setOnClickPendingIntent(R.id.widget_study, startStudy(context))
        setContentDescription(android.R.id.background, description(d))
    }

    private fun description(d: TomoshibiWidgetData): String {
        val next = d.growth.next?.let { "次のレベルまで${d.progressPercent}パーセント" } ?: "最大レベル"
        return "ともしび ${d.levelText}。${d.growth.stage.name}。${d.look.line}。$next"
    }

    private fun openForest(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 41,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_ROUTE, MainActivity.ROUTE_FOREST),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun startStudy(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 42,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_ROUTE, MainActivity.ROUTE_STUDY),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
