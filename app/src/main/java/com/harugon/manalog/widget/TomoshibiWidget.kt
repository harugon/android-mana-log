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
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.logic.StatsCalculator
import com.harugon.manalog.domain.model.GrowthState
import com.harugon.manalog.ui.forest.ForestRenderer
import com.harugon.manalog.ui.forest.ForestScene
import com.harugon.manalog.ui.forest.ForestScenes
import kotlinx.coroutines.launch

/** ともしび育成ウィジェットに表示する値 */
data class TomoshibiWidgetData(
    val growth: GrowthState,
    val scene: ForestScene,
    val todaySeconds: Long,
    val achieved: Boolean,
) {
    val levelText get() = "Lv.${growth.level.level} ${growth.level.title}"
    val todayText get() = "今日 ${todaySeconds / 60}分" + if (achieved) "・達成！" else ""
    val progressPercent get() = (growth.progress * 100).toInt().coerceIn(0, 100)
    val mood get() = if (achieved) MascotMood.CELEBRATE else if (todaySeconds > 0) MascotMood.CHEER else MascotMood.IDLE

    companion object {
        fun from(snapshot: DataSnapshot, now: Long): TomoshibiWidgetData {
            val input = snapshot.toStatsInput(now)
            val calc = StatsCalculator(input)
            val today = calc.day(calc.today)
            val growth = GrowthCalculator.compute(input)
            return TomoshibiWidgetData(growth, ForestScenes.of(growth, snapshot.settings.growth, now), today.totalSeconds, today.achieved)
        }

        /** ウィジェット選択画面のプレビュー用 */
        fun sample(now: Long = System.currentTimeMillis()): TomoshibiWidgetData {
            val growth = GrowthCalculator.stateOf(confirmedMillis = 780 * 60_000L, longestStreak = 8)
            return TomoshibiWidgetData(growth, ForestScene(stage = growth.stage.level, items = growth.unlockedIds), 360, achieved = false)
        }
    }
}

/**
 * ともしび育成ウィジェット（P1）。
 * - 静止画のみで、常時アニメーションは行わない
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

    private const val MASCOT_PX = 144
    private const val FOREST_W = 480
    private const val FOREST_H = 270

    fun updateAll(context: Context, snapshot: DataSnapshot, now: Long = System.currentTimeMillis()) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, TomoshibiWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val data = if (snapshot.settings.onboardingCompleted) {
            TomoshibiWidgetData.from(snapshot, now)
        } else {
            TomoshibiWidgetData(GrowthCalculator.stateOf(0, 0), ForestScene(stage = 1), 0, achieved = false)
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
        val mascot = ForestRenderer.renderMascot(data.growth.level.level, data.mood, MASCOT_PX)
        val forest = ForestRenderer.render(data.scene, data.growth.level.level, data.mood, FOREST_W, FOREST_H, mascotX = 0.42f)
        return RemoteViews(
            mapOf(
                SizeF(110f, 40f) to small(context, data, mascot),
                SizeF(220f, 100f) to medium(context, data, forest),
            )
        )
    }

    internal fun small(context: Context, d: TomoshibiWidgetData, mascot: Bitmap) = RemoteViews(context.packageName, R.layout.widget_tomoshibi_small).apply {
        setImageViewBitmap(R.id.widget_mascot, mascot)
        setTextViewText(R.id.widget_level, d.levelText)
        setProgressBar(R.id.widget_level_progress, 100, d.progressPercent, false)
        setOnClickPendingIntent(android.R.id.background, openForest(context))
        setContentDescription(android.R.id.background, description(d))
    }

    internal fun medium(context: Context, d: TomoshibiWidgetData, forest: Bitmap) = RemoteViews(context.packageName, R.layout.widget_tomoshibi_medium).apply {
        setImageViewBitmap(R.id.widget_forest, forest)
        setTextViewText(R.id.widget_level, d.levelText)
        setTextViewText(R.id.widget_today, d.todayText)
        setOnClickPendingIntent(android.R.id.background, openForest(context))
        setOnClickPendingIntent(R.id.widget_study, startStudy(context))
        setContentDescription(android.R.id.background, description(d))
    }

    private fun description(d: TomoshibiWidgetData): String {
        val next = d.growth.next?.let { "次のレベルまで${d.progressPercent}パーセント" } ?: "最大レベル"
        return "ともしび ${d.levelText}。${d.growth.stage.name}。${d.todayText}。$next"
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
