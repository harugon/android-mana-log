package com.harugon.manalog.notification

import android.graphics.Bitmap
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.ui.forest.ForestRenderer

/** 通知に添える、ともしびの絵（通知の右側の大きなアイコン） */
internal object MascotIcon {
    private const val SIZE_PX = 256

    fun bitmap(level: Int, mood: MascotMood): Bitmap = ForestRenderer.renderMascot(level, mood, SIZE_PX, zoom = ForestRenderer.fillZoom(level))
}
