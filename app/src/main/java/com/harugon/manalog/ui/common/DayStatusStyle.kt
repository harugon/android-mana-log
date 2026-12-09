package com.harugon.manalog.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.harugon.manalog.domain.model.DayStats
import com.harugon.manalog.domain.model.DayStatus
import com.harugon.manalog.ui.theme.LocalStatusColors

/** 日付のマスの色（背景と文字） */
@Immutable
data class DayCellColors(val container: Color, val content: Color)

/**
 * 学習状況ごとのマスの色。ホームの「今週の記録」とカレンダーで同じ配色にする。
 * 色だけに頼らないよう、記号（[Format.statusSymbol]）・読み上げラベルと併用する。
 */
@Composable
fun dayCellColors(d: DayStats): DayCellColors {
    val c = LocalStatusColors.current
    val scheme = MaterialTheme.colorScheme
    return when (d.status) {
        DayStatus.ACHIEVED -> DayCellColors(c.achieved, c.onAchieved)
        DayStatus.PARTIAL -> DayCellColors(c.partial, c.onPartial)
        DayStatus.TODAY -> DayCellColors(if (d.totalSeconds > 0) c.partial else scheme.surface, scheme.onSurface)
        DayStatus.MISSED -> DayCellColors(c.missed, c.onMissed)
        DayStatus.REST -> DayCellColors(scheme.secondaryContainer, scheme.onSecondaryContainer)
        DayStatus.UNMEASURED -> DayCellColors(scheme.surface, scheme.onSurfaceVariant)
        DayStatus.BEFORE_START -> DayCellColors(Color.Transparent, scheme.outline)
        DayStatus.FUTURE -> DayCellColors(Color.Transparent, scheme.onSurfaceVariant)
    }
}
