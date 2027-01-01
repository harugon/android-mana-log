package com.harugon.manalog.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.harugon.manalog.domain.logic.StudyHeatmap
import com.harugon.manalog.domain.logic.StudyWeek
import com.harugon.manalog.domain.model.DayStats
import com.harugon.manalog.domain.model.DayStatus
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.theme.LocalStatusColors
import java.time.DayOfWeek
import java.time.LocalDate

/** ともしびが説明しているところ以外の濃さ */
private const val DIMMED = 0.4f

/** 角の丸い棒（上だけ丸める） */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.topRoundedBar(color: Color, top: Float, height: Float, radius: Float) {
    if (height <= 0f) return
    val r = radius.coerceAtMost(height / 2)
    drawRoundRect(color, topLeft = Offset(0f, top), size = Size(size.width, height), cornerRadius = CornerRadius(r, r))
    // 下側の角は四角にする（棒が軸に接して見えるように）
    if (height > r) drawRect(color, topLeft = Offset(0f, top + height - r), size = Size(size.width, r))
}

/**
 * 7日間の棒グラフ。棒の色は達成／未達、点線はその日の目標。今日の棒の下には印を付ける。
 * @param focus ともしびが指さしている日（ほかの日を薄くする）
 */
@Composable
internal fun WeekBarChart(days: List<DayStats>, today: LocalDate, focus: LocalDate? = null) {
    val c = LocalStatusColors.current
    val maxSec = maxOf(days.maxOf { it.totalSeconds }, days.maxOf { it.progressGoalSeconds.toLong() }, 60L)
    val desc = days.joinToString("、") { "${Format.dateShort(it.date)} ${Format.duration(it.totalSeconds)}" }
    val goalColor = c.flame
    val track = MaterialTheme.colorScheme.surfaceVariant
    Column(Modifier.clearAndSetSemantics { contentDescription = "7日間の学習時間。$desc" }) {
        Row(Modifier.fillMaxWidth().height(168.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            days.forEach { d ->
                val isToday = d.date == today
                Column(
                    Modifier.weight(1f).fillMaxHeight().alpha(if (focus == null || focus == d.date) 1f else DIMMED),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        if (d.totalSeconds > 0) Format.minutesShort(d.totalSeconds) else "",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                    )
                    Canvas(Modifier.fillMaxWidth().weight(1f)) {
                        val h = size.height
                        val radius = 12.dp.toPx()
                        drawRoundRect(track, size = Size(size.width, h), cornerRadius = CornerRadius(radius, radius), alpha = 0.35f)
                        val barH = h * (d.totalSeconds.toFloat() / maxSec)
                        val color = if (d.status == DayStatus.ACHIEVED) c.achieved else c.partial
                        topRoundedBar(color, h - barH, barH, radius)
                        if (d.status != DayStatus.FUTURE && d.status != DayStatus.BEFORE_START) {
                            val goalY = h - h * (d.progressGoalSeconds.toFloat() / maxSec)
                            drawLine(
                                goalColor, Offset(0f, goalY), Offset(size.width, goalY), strokeWidth = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        Format.dayOfWeekShort(d.date.dayOfWeek),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                    )
                    Text("${d.date.dayOfMonth}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 16.dp, height = 2.dp).background(goalColor))
            Spacer(Modifier.width(6.dp))
            Text("目標", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.width(16.dp))
            LegendDot(c.achieved)
            Text("達成", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.width(16.dp))
            LegendDot(c.partial)
            Text("未達", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun LegendDot(color: Color) {
    Box(Modifier.size(10.dp).clip(CircleShape).background(color))
    Spacer(Modifier.width(6.dp))
}

/**
 * 学習の足あと。列が週（左が古い）、行が曜日（日〜土）。マスの濃さは目標に対する学習量。
 * マスをタップするとその日の内訳を開く。
 */
@Composable
internal fun StudyHeatmapGrid(days: List<DayStats>, today: LocalDate, onOpenDay: (LocalDate) -> Unit) {
    val c = LocalStatusColors.current
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    // days は日曜はじまりなので、7日ずつ区切ると1週間になる（最後の週は今日まで）
    val weeks = days.chunked(7)
    val labelWidth = 22.dp
    val gap = 3.dp
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        // 月の見出し（その月が始まる週の上に出す）
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Spacer(Modifier.width(labelWidth))
            weeks.forEachIndexed { i, week ->
                val first = week.first().date
                // 先頭の列は、すぐ次の列で月が変わるなら出さない（文字が重なるため）
                val showMonth = if (i == 0) weeks.getOrNull(1)?.first()?.date?.month == first.month else first.month != weeks[i - 1].first().date.month
                Box(Modifier.weight(1f)) {
                    if (showMonth && i < weeks.size - 1) {
                        Text(
                            "${first.monthValue}月",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true),
                        )
                    }
                }
            }
        }
        StudyWeek.ORDER.forEachIndexed { row, dow ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(labelWidth)) {
                    // 1行おきに曜日を出す（詰まりすぎないように）
                    if (dow == DayOfWeek.MONDAY || dow == DayOfWeek.WEDNESDAY || dow == DayOfWeek.FRIDAY) {
                        Text(Format.dayOfWeekShort(dow), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                weeks.forEach { week ->
                    Box(Modifier.weight(1f)) {
                        val d = week.getOrNull(row)
                        if (d != null) HeatCell(d, isToday = d.date == today, color = { c.heat(it, empty) }, onClick = { onOpenDay(d.date) })
                        else Spacer(Modifier.fillMaxWidth().aspectRatio(1f))
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("少ない", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            (0..StudyHeatmap.MAX_LEVEL).forEach { level ->
                HeatSwatch(c.heat(level, empty), 12.dp)
                Spacer(Modifier.width(3.dp))
            }
            Spacer(Modifier.width(3.dp))
            Text("多い", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            HeatSwatch(c.achieved, 12.dp)
            Spacer(Modifier.width(4.dp))
            Text("＝目標達成", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HeatCell(d: DayStats, isToday: Boolean, color: (Int) -> Color, onClick: () -> Unit) {
    val level = StudyHeatmap.level(d)
    val shape = RoundedCornerShape(5.dp)
    if (level == StudyHeatmap.BLANK) {
        Spacer(Modifier.fillMaxWidth().aspectRatio(1f))
        return
    }
    val label = buildString {
        append(Format.dateShort(d.date))
        if (isToday) append("、今日")
        append("、").append(Format.statusLabel(d.status))
        append("、").append(Format.duration(d.totalSeconds))
    }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .background(color(level))
            .then(if (isToday) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
            },
    )
}

@Composable
private fun HeatSwatch(color: Color, size: Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(4.dp)).background(color))
}

/** 曜日別の学習時間（学習パターン） */
@Composable
internal fun WeekdayBars(byWeekday: Map<DayOfWeek, Long>) {
    val maxW = maxOf(byWeekday.values.maxOrNull() ?: 0L, 1L)
    val busiest = byWeekday.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key
    Row(Modifier.fillMaxWidth().height(88.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        StudyWeek.ORDER.forEach { dow ->
            val v = byWeekday[dow] ?: 0L
            Column(
                Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics { contentDescription = "${Format.dayOfWeekShort(dow)}曜日 ${Format.duration(v)}" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val color = LocalStatusColors.current.achieved.copy(alpha = if (dow == busiest) 1f else 0.45f)
                Canvas(Modifier.fillMaxWidth().weight(1f)) {
                    val bh = size.height * (v.toFloat() / maxW)
                    topRoundedBar(color, size.height - bh, bh, 8.dp.toPx())
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    Format.dayOfWeekShort(dow),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (dow == busiest) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

/** 時間帯別（0〜23時）の学習時間（学習パターン）。[focus] は、ともしびが指さしている時間帯 */
@Composable
internal fun HourBars(byHour: LongArray, focus: Int? = null) {
    val maxH = maxOf(byHour.maxOrNull() ?: 0L, 1L)
    val color = LocalStatusColors.current.flame
    val track = MaterialTheme.colorScheme.surfaceVariant
    val busiest = byHour.indices.maxByOrNull { byHour[it] }?.takeIf { byHour[it] > 0 }
    Canvas(
        Modifier.fillMaxWidth().height(64.dp).clearAndSetSemantics {
            contentDescription = if (busiest != null) "最も学習している時間帯は${busiest}時台" else "記録がありません"
        },
    ) {
        val w = size.width / 24f
        byHour.forEachIndexed { h, v ->
            val bh = size.height * (v.toFloat() / maxH)
            val left = h * w + w * 0.15f
            drawRoundRect(track, topLeft = Offset(left, 0f), size = Size(w * 0.7f, size.height), cornerRadius = CornerRadius(3f, 3f), alpha = 0.3f)
            if (bh > 0f) {
                drawRoundRect(
                    color, topLeft = Offset(left, size.height - bh), size = Size(w * 0.7f, bh), cornerRadius = CornerRadius(3f, 3f),
                    alpha = if (focus == null || focus == h) 1f else DIMMED,
                )
            }
        }
    }
    // 目盛りの文字は、その時刻の棒の左端に合わせる（24だけは右端）
    Box(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            listOf("0", "6", "12", "18").forEach { Text(it, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f)) }
        }
        Text("24", style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.TopEnd))
    }
}
