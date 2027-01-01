package com.harugon.manalog.ui.calendar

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harugon.manalog.domain.logic.StudyWeek
import com.harugon.manalog.domain.model.DayStats
import com.harugon.manalog.domain.model.DayStatus
import com.harugon.manalog.domain.logic.ScreenTalk
import com.harugon.manalog.ui.MainViewModel
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.SectionCard
import com.harugon.manalog.ui.common.StatTile
import com.harugon.manalog.ui.common.dayCellColors
import com.harugon.manalog.ui.mascot.ScreenMascot
import com.harugon.manalog.ui.mascot.tomoshibiNotices
import com.harugon.manalog.ui.theme.LocalStatusColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(vm: MainViewModel, onOpenDay: (LocalDate) -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val s = stats ?: return
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(s.calc.today).toString()) }
    val month = YearMonth.parse(monthText)
    val currentMonth = YearMonth.from(s.calc.today)

    Scaffold(topBar = { TopAppBar(title = { Text("カレンダー") }) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ScreenMascot(ScreenTalk.Place.CALENDAR, s)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { monthText = month.minusMonths(1).toString() }) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "前月")
                }
                Text(
                    "${month.year}年${month.monthValue}月",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).tomoshibiNotices(month).semantics { heading() },
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                IconButton(onClick = { monthText = month.plusMonths(1).toString() }, enabled = month < currentMonth) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "次月")
                }
            }
            if (month != currentMonth) {
                TextButton(onClick = { monthText = currentMonth.toString() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("今月に戻る")
                }
            }

            val first = month.atDay(1)
            val offset = StudyWeek.ORDER.indexOf(first.dayOfWeek)
            val days = s.calc.days(first, month.atEndOfMonth())

            SectionCard {
                Row(Modifier.fillMaxWidth()) {
                    StudyWeek.ORDER.forEach { dow ->
                        Text(
                            Format.dayOfWeekShort(dow),
                            modifier = Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium,
                            color = when (dow) {
                                DayOfWeek.SUNDAY -> MaterialTheme.colorScheme.error
                                DayOfWeek.SATURDAY -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                val cells: List<DayStats?> = List(offset) { null } + days
                cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (i in 0 until 7) {
                            val d = week.getOrNull(i)
                            Box(Modifier.weight(1f)) {
                                if (d != null) DayCell(d, isToday = d.date == s.calc.today, onClick = { onOpenDay(d.date) })
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }

            Legend()

            val monthDays = days.filter { it.status != DayStatus.FUTURE }
            SectionCard(title = "${month.monthValue}月のまとめ", icon = Icons.Rounded.CalendarMonth) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("学習時間", Format.duration(monthDays.sumOf { it.totalSeconds }), Modifier.weight(1.4f), icon = Icons.Rounded.Schedule, valueStyle = MaterialTheme.typography.titleMedium)
                    StatTile("達成", "${monthDays.count { it.achieved }}日", Modifier.weight(1f), icon = Icons.Rounded.TaskAlt, valueStyle = MaterialTheme.typography.titleMedium)
                    StatTile("学習した日", "${monthDays.count { it.totalSeconds > 0 }}日", Modifier.weight(1f), icon = Icons.Rounded.DateRange, valueStyle = MaterialTheme.typography.titleMedium)
                }
                val unmeasured = monthDays.count { it.status == DayStatus.UNMEASURED }
                if (unmeasured > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "未計測の日が${unmeasured}日あります。学習していた日は、日付をタップして手動で記録できます。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DayCell(d: DayStats, isToday: Boolean, onClick: () -> Unit) {
    val c = LocalStatusColors.current
    val (bg, fg) = dayCellColors(d)
    val label = buildString {
        append(Format.dateShort(d.date))
        if (isToday) append("、今日")
        append("、").append(Format.statusLabel(d.status))
        if (d.status != DayStatus.FUTURE && d.status != DayStatus.BEFORE_START) append("、").append(Format.duration(d.totalSeconds))
        if (d.isRestDay && d.status != DayStatus.REST) append("、休息日")
    }
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(0.85f)
            .clip(shape)
            .background(bg)
            .then(if (isToday) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
            },
    ) {
        if (d.status == DayStatus.UNMEASURED) Hatch(c.unmeasuredStripe)
        Column(Modifier.fillMaxSize().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                d.date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
            )
            Spacer(Modifier.weight(1f))
            val symbol = Format.statusSymbol(d.status).ifEmpty { if (d.isRestDay) "休" else "" }
            if (symbol.isNotEmpty()) Text(symbol, style = MaterialTheme.typography.labelLarge, color = fg, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
        }
    }
}

/** 未計測を示す斜線 */
@Composable
private fun Hatch(color: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val step = 8.dp.toPx()
        var x = -size.height
        while (x < size.width) {
            drawLine(color, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = 1.5.dp.toPx())
            x += step
        }
    }
}

@Composable
private fun Legend() {
    val c = LocalStatusColors.current
    val scheme = MaterialTheme.colorScheme
    SectionCard(title = "凡例") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LegendItem(c.achieved, c.onAchieved, "✓", "達成")
            LegendItem(c.partial, c.onPartial, "△", "学習あり・未達")
            LegendItem(c.missed, c.onMissed, "−", "未学習を確認")
            LegendItem(scheme.surface, scheme.onSurfaceVariant, "?", "未計測（取得できなかった日）", hatch = c.unmeasuredStripe)
            LegendItem(scheme.tertiaryContainer, scheme.onTertiaryContainer, "休", "休息日")
            LegendItem(Color.Transparent, scheme.outline, "", "未来・利用開始前", outlined = true)
        }
    }
}

@Composable
private fun LegendItem(bg: Color, fg: Color, symbol: String, label: String, hatch: Color? = null, outlined: Boolean = false, size: Dp = 24.dp) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        val shape = RoundedCornerShape(8.dp)
        Box(
            Modifier
                .size(size)
                .clip(shape)
                .background(bg)
                .then(if (outlined) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (hatch != null) Hatch(hatch)
            Text(symbol, color = fg, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
