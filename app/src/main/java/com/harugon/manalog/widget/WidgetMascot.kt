package com.harugon.manalog.widget

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.widget.RemoteViews
import com.harugon.manalog.R
import com.harugon.manalog.domain.logic.WidgetLook
import com.harugon.manalog.ui.forest.ForestRenderer
import com.harugon.manalog.ui.mascot.TomoshibiPose
import com.harugon.manalog.ui.mascot.still
import com.harugon.manalog.ui.mascot.waving

/** 2種類のウィジェットで共通の、大きなともしび */
internal object WidgetMascot {
    /** 大きく見せても粗くならず、RemoteViews のビットマップ上限にも余裕がある大きさ */
    private const val SIZE_PX = 400

    /** 育ちはじめの小さなともしびも、ウィジェットでは枠いっぱいに描く */
    fun render(level: Int, look: WidgetLook): Bitmap {
        val pose = if (look.waving) TomoshibiPose.waving(level) else TomoshibiPose.still(look.mood, level)
        return ForestRenderer.renderMascot(level, look.mood, SIZE_PX, pose, zoom = ForestRenderer.fillZoom(level))
    }

    /** 真四角・縦長のウィジェット */
    fun tall(context: Context, mascot: Bitmap, title: String, line: String, description: String, onClick: PendingIntent) =
        RemoteViews(context.packageName, R.layout.widget_mascot_tall).apply {
            setImageViewBitmap(R.id.widget_mascot, mascot)
            setTextViewText(R.id.widget_title, title)
            setTextViewText(R.id.widget_line, line)
            setOnClickPendingIntent(android.R.id.background, onClick)
            setContentDescription(android.R.id.background, description)
        }
}
