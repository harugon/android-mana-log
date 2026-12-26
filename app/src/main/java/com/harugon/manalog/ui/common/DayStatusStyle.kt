package com.harugon.manalog.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
        DayStatus.REST -> DayCellColors(scheme.tertiaryContainer, scheme.onTertiaryContainer)
        DayStatus.UNMEASURED -> DayCellColors(scheme.surface, scheme.onSurfaceVariant)
        DayStatus.BEFORE_START -> DayCellColors(Color.Transparent, scheme.outline)
        DayStatus.FUTURE -> DayCellColors(Color.Transparent, scheme.onSurfaceVariant)
    }
}

/**
 * 1日分のマス（ホームの「今週の記録」・記録した直後の「できた！」画面）。
 * 達成した日はクッキー型にして、色だけでなく形でも達成がわかるようにする。
 */
@Composable
fun DayBadge(d: DayStats, isToday: Boolean, modifier: Modifier = Modifier, size: Dp = 38.dp) {
    val (bg, fg) = dayCellColors(d)
    val shape = if (d.achieved) ExpressiveShapes.badge else CircleShape
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(bg)
            .border(
                width = if (isToday) 2.dp else 1.dp,
                color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            Format.statusSymbol(d.status).ifEmpty { d.date.dayOfMonth.toString() },
            color = fg,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
        )
    }
}
