package com.harugon.manalog.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harugon.manalog.domain.logic.NotificationPlanner
import com.harugon.manalog.domain.logic.PatternAnalyzer
import com.harugon.manalog.domain.model.DayStats
import com.harugon.manalog.domain.model.DayStatus
import com.harugon.manalog.ui.MainViewModel
import com.harugon.manalog.ui.StatsBundle
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.SectionCard
import com.harugon.manalog.ui.theme.LocalStatusColors
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(vm: MainViewModel) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val s = stats ?: return
    Scaffold(topBar = { TopAppBar(title = { Text("分析") }) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val last7 = s.calc.days(s.calc.today.minusDays(6), s.calc.today)
            SectionCard(title = "過去7日間") { WeekBarChart(last7) }
            Totals(s)
            AppBreakdown(s)
            if (s.snapshot.groups.isNotEmpty()) GroupBreakdown(s)
            Badges(s)
            Pattern(s)
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun WeekBarChart(days: List<DayStats>) {
    val c = LocalStatusColors.current
    val maxSec = maxOf(days.maxOf { it.totalSeconds }, days.maxOf { it.progressGoalSeconds.toLong() }, 60L)
    val desc = days.joinToString("、") { "${Format.dateShort(it.date)} ${Format.duration(it.totalSeconds)}" }
    val goalColor = c.flame
    val track = MaterialTheme.colorScheme.surfaceVariant
    Column(Modifier.clearAndSetSemantics { contentDescription = "過去7日間の学習時間。$desc" }) {
        Row(Modifier.fillMaxWidth().height(160.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            days.forEach { d ->
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (d.totalSeconds > 0) Format.minutesShort(d.totalSeconds) else "",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                    Canvas(Modifier.fillMaxWidth().weight(1f)) {
                        val h = size.height
                        drawRoundRect(track, size = Size(size.width, h), cornerRadius = CornerRadius(8f, 8f), alpha = 0.4f)
                        val barH = h * (d.totalSeconds.toFloat() / maxSec)
                        val color = if (d.status == DayStatus.ACHIEVED) c.achieved else c.partial
                        drawRoundRect(color, topLeft = Offset(0f, h - barH), size = Size(size.width, barH), cornerRadius = CornerRadius(8f, 8f))
                        val goalY = h - h * (d.progressGoalSeconds.toFloat() / maxSec)
                        drawLine(
                            goalColor, Offset(0f, goalY), Offset(size.width, goalY), strokeWidth = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                        )
                    }
                    Text(Format.dayOfWeekShort(d.date.dayOfWeek), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 16.dp, height = 2.dp).background(goalColor))
            Spacer(Modifier.width(6.dp))
            Text("目標", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.width(16.dp))
            Box(Modifier.size(10.dp).clip(CircleShape).background(c.achieved))
            Spacer(Modifier.width(6.dp))
            Text("達成", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.width(16.dp))
            Box(Modifier.size(10.dp).clip(CircleShape).background(c.partial))
            Spacer(Modifier.width(6.dp))
            Text("未達", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun Totals(s: StatsBundle) {
    val today = s.calc.today
    val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
    val week = s.calc.days(weekStart, today)
    val month = s.calc.days(today.withDayOfMonth(1), today)
    SectionCard(title = "合計") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat("今週", Format.duration(week.sumOf { it.totalSeconds }), Modifier.weight(1f))
            Stat("今月", Format.duration(month.sumOf { it.totalSeconds }), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat("最長記録", "${s.streak.longest}日", Modifier.weight(1f))
            Stat("累計達成", "${s.streak.achievedDays}日", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Stat("累計学習時間", Format.duration(s.streak.totalSeconds), Modifier.fillMaxWidth())
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(12.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AppBreakdown(s: StatsBundle) {
    val today = s.calc.today
    val days = s.calc.days(today.withDayOfMonth(1), today)
    val perApp = days.flatMap { it.apps }.groupBy { it.packageName }
        .mapValues { (_, v) -> v.sumOf { it.seconds } to v.sumOf { it.sessionCount } }
        .entries.sortedByDescending { it.value.first }
    val manual = days.sumOf { it.manualSeconds }
    val max = maxOf(perApp.maxOfOrNull { it.value.first } ?: 0L, manual, 1L)
    SectionCard(title = "アプリ別（今月）") {
        if (perApp.isEmpty() && manual == 0L) {
            Text("まだ記録がありません", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        perApp.forEach { (pkg, v) -> BreakdownRow(s.appName(pkg), v.first, "${v.second}回", v.first.toFloat() / max) }
        if (manual > 0) BreakdownRow("手動記録", manual, null, manual.toFloat() / max)
    }
}

@Composable
private fun BreakdownRow(name: String, seconds: Long, sub: String?, ratio: Float) {
    Column(Modifier.padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
        Row {
            Text(name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub + "・", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(Format.duration(seconds))
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth(), drawStopIndicator = {})
    }
}

@Composable
private fun Badges(s: StatsBundle) {
    SectionCard(title = "実績バッジ") {
        Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
            NotificationPlanner.MILESTONES.forEach { m ->
                val got = s.streak.longest >= m
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = "${m}日連続達成バッジ、${if (got) "獲得済み" else "未獲得"}" },
                ) {
                    Icon(
                        if (got) Icons.Filled.EmojiEvents else Icons.Outlined.EmojiEvents,
                        contentDescription = null,
                        tint = if (got) LocalStatusColors.current.flame else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(44.dp),
                    )
                    Text("${m}日", fontWeight = FontWeight.Bold)
                    Text(if (got) "獲得" else "あと${m - s.streak.current}日", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "7日・30日・100日のバッジを獲得すると、新しいアプリアイコンを選べるようになります（設定 > アプリアイコン）。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Pattern(s: StatsBundle) {
    val pattern = remember(s) { PatternAnalyzer.analyze(s.calc.today, s.zone, s.snapshot.usage, s.snapshot.manual) }
    SectionCard(title = "学習パターン（直近14日間）") {
        val weekOrder = listOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)
        val maxW = maxOf(pattern.byWeekday.values.maxOrNull() ?: 0L, 1L)
        Text("曜日別", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth().height(80.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            weekOrder.forEach { dow ->
                val v = pattern.byWeekday[dow] ?: 0L
                Column(
                    Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics { contentDescription = "${Format.dayOfWeekShort(dow)}曜日 ${Format.duration(v)}" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val color = MaterialTheme.colorScheme.primary
                    Canvas(Modifier.fillMaxWidth().weight(1f)) {
                        val bh = size.height * (v.toFloat() / maxW)
                        drawRoundRect(color, topLeft = Offset(0f, size.height - bh), size = Size(size.width, bh), cornerRadius = CornerRadius(6f, 6f))
                    }
                    Text(Format.dayOfWeekShort(dow), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("時間帯別", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(4.dp))
        val maxH = maxOf(pattern.byHour.maxOrNull() ?: 0L, 1L)
        val color = LocalStatusColors.current.flame
        val busiest = pattern.byHour.indices.maxByOrNull { pattern.byHour[it] }?.takeIf { pattern.byHour[it] > 0 }
        Canvas(
            Modifier.fillMaxWidth().height(60.dp).clearAndSetSemantics {
                contentDescription = if (busiest != null) "最も学習している時間帯は${busiest}時台" else "記録がありません"
            },
        ) {
            val w = size.width / 24f
            pattern.byHour.forEachIndexed { h, v ->
                val bh = size.height * (v.toFloat() / maxH)
                drawRect(color, topLeft = Offset(h * w + w * 0.15f, size.height - bh), size = Size(w * 0.7f, bh))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("0", "6", "12", "18", "24").forEachIndexed { i, t ->
                Text(t, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = if (i == 4) TextAlign.End else TextAlign.Start)
            }
        }
        Spacer(Modifier.height(12.dp))
        val suggestion = pattern.suggestedStartMinute
        val rhythm = Format.rhythm(s.rhythm)
        val smart = s.snapshot.settings.notification.smartTiming
        Text(
            if (rhythm != null && smart) {
                "${rhythm}に学習を始めることが多いようです。応援通知はこの時刻に合わせてお知らせします（設定 > 応援通知 > 学習リズム）。"
            } else if (suggestion != null) {
                "学習を始めることが多い時刻は ${Format.minuteOfDay(suggestion)} ごろです。通知の時間帯を合わせると続けやすくなるかもしれません（設定 > 通知 で変更できます）。"
            } else {
                "学習した日が${PatternAnalyzer.MIN_LEARNING_DAYS}日以上になると、学習を始めやすい時刻を提案します（現在 ${pattern.learningDays}日）。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun GroupBreakdown(s: StatsBundle) {
    val today = s.calc.today
    val days = s.calc.days(today.withDayOfMonth(1), today)
    val totals = s.snapshot.groups.map { g ->
        val gd = days.mapNotNull { d -> d.groups.firstOrNull { it.groupId == g.id } }
        Triple(g, gd.sumOf { it.seconds }, gd.count { it.achieved })
    }
    val max = maxOf(totals.maxOfOrNull { it.second } ?: 0L, 1L)
    SectionCard(title = "グループ別（今月）") {
        totals.forEach { (g, sec, achieved) ->
            Column(Modifier.padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    com.harugon.manalog.ui.groups.GroupDot(g.colorKey)
                    Spacer(Modifier.width(8.dp))
                    Text(g.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("達成${achieved}日・", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Format.duration(sec))
                }
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { sec.toFloat() / max },
                    modifier = Modifier.fillMaxWidth(),
                    color = com.harugon.manalog.ui.groups.GroupColors.of(g.colorKey),
                    drawStopIndicator = {},
                )
            }
        }
    }
}
