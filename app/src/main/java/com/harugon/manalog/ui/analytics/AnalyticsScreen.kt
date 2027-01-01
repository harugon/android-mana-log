package com.harugon.manalog.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harugon.manalog.domain.logic.ChartInsight.Spot
import com.harugon.manalog.domain.logic.ChartInsights
import com.harugon.manalog.domain.logic.NotificationPlanner
import com.harugon.manalog.domain.logic.PatternAnalyzer
import com.harugon.manalog.domain.logic.StudyHeatmap
import com.harugon.manalog.domain.logic.StudyWeek
import com.harugon.manalog.domain.logic.WeeklyReview
import com.harugon.manalog.domain.logic.ScreenTalk
import com.harugon.manalog.ui.MainViewModel
import com.harugon.manalog.ui.StatsBundle
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.SectionCard
import com.harugon.manalog.ui.common.StatTile
import com.harugon.manalog.ui.mascot.ChartGuide
import com.harugon.manalog.ui.mascot.MascotReplies
import com.harugon.manalog.ui.mascot.ScreenMascot
import com.harugon.manalog.ui.mascot.tomoshibiNotices
import com.harugon.manalog.ui.groups.GroupColors
import com.harugon.manalog.ui.groups.GroupDot
import com.harugon.manalog.ui.theme.LocalStatusColors
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(vm: MainViewModel, onOpenDay: (LocalDate) -> Unit = {}) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val s = stats ?: return
    val scope = rememberCoroutineScope()
    // ともしびが、グラフを順に指さして説明する（null=いちばん上で出迎えている）
    val insights = s.insights
    var step by remember { mutableStateOf<Int?>(null) }
    val weekSpot = remember { BringIntoViewRequester() }
    val patternSpot = remember { BringIntoViewRequester() }
    fun show(next: Int) {
        val insight = insights.getOrNull(next) ?: return
        val spot = if (insight.spot is Spot.Day) weekSpot else patternSpot
        scope.launch {
            // グラフが見えるところまで送ってから、ともしびが跳んでくる
            spot.bringIntoView()
            step = next
            withFrameNanos { }
            spot.bringIntoView()
        }
    }
    val requested by vm.chartTour.collectAsStateWithLifecycle()
    LaunchedEffect(requested) {
        if (requested) {
            vm.consumeChartTour()
            show(0)
        }
    }
    val now = step?.let(insights::getOrNull)
    val guide: @Composable (Float) -> Unit = { target ->
        now?.let {
            ChartGuide(
                line = it.line,
                target = target,
                last = it === insights.last(),
                level = s.growth.level.level,
                animate = s.snapshot.settings.growth.animation,
                onNext = { show(insights.indexOf(it) + 1) },
                onClose = { step = null },
            )
        }
    }
    Scaffold(topBar = { TopAppBar(title = { Text("分析") }) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                ScreenMascot(ScreenTalk.Place.ANALYTICS, s, opening = ChartInsights.INVITE.takeIf { insights.isNotEmpty() }, asks = insights.isNotEmpty(), away = now != null)
                if (insights.isNotEmpty() && now == null) MascotReplies("見せて", onYes = { show(0) }, Modifier.align(Alignment.End))
            }
            WeeklyReviewCard(s.weeklyReview)
            SevenDaysCard(s, (now?.spot as? Spot.Day)?.date, guide, Modifier.bringIntoViewRequester(weekSpot))
            HeatmapCard(s, onOpenDay)
            Totals(s)
            AppBreakdown(s)
            if (s.snapshot.groups.isNotEmpty()) GroupBreakdown(s)
            Badges(s)
            Pattern(s, now?.spot, guide, Modifier.bringIntoViewRequester(patternSpot))
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** 今週のふりかえり：先週の同じ期間と比べた増減と、今週の学習日・達成日 */
@Composable
private fun WeeklyReviewCard(r: WeeklyReview) {
    val scheme = MaterialTheme.colorScheme
    val diff = Format.duration(abs(r.diffSeconds))
    val headline = when (r.trend) {
        WeeklyReview.Trend.UP -> "先週の同じ時期より${diff}多く学習しています。いい調子！"
        WeeklyReview.Trend.DOWN -> "先週の同じ時期より${diff}少なめです。少しずつで大丈夫。"
        WeeklyReview.Trend.SAME -> "先週の同じ時期と同じくらいのペースです。"
        WeeklyReview.Trend.NEW -> if (r.totalSeconds > 0) "今週の学習をここにまとめていきます。" else "今週はこれから。まずは5分だけでも。"
    }
    SectionCard(title = "今週のふりかえり", icon = Icons.Rounded.Insights) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${Format.dateShort(r.weekStart)}〜（${r.elapsedDays}日目）",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                Text(Format.duration(r.totalSeconds), style = MaterialTheme.typography.headlineMedium)
            }
            if (r.trend != WeeklyReview.Trend.NEW) TrendChip(r)
        }
        Spacer(Modifier.height(4.dp))
        Text(headline, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("学習した日", "${r.learningDays}/${r.elapsedDays}日", Modifier.weight(1f), icon = Icons.Rounded.DateRange)
            StatTile("達成", "${r.achievedDays}日", Modifier.weight(1f), icon = Icons.Rounded.TaskAlt)
            StatTile("1日平均", Format.minutesShort(r.averagePerLearningDay), Modifier.weight(1f), icon = Icons.Rounded.Schedule)
        }
        val best = r.bestDay
        if (best != null && r.learningDays > 1) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = LocalStatusColors.current.flame, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "いちばん学習した日：${Format.dateShort(best)}(${Format.dayOfWeekShort(best.dayOfWeek)}) ${Format.duration(r.bestDaySeconds)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 先週比の増減（↑12分 / ↓5分 / →） */
@Composable
private fun TrendChip(r: WeeklyReview) {
    val scheme = MaterialTheme.colorScheme
    val (icon, container, content, text) = when (r.trend) {
        WeeklyReview.Trend.UP -> TrendStyle(Icons.AutoMirrored.Rounded.TrendingUp, scheme.primaryContainer, scheme.onPrimaryContainer, "+${Format.minutesShort(r.diffSeconds)}")
        WeeklyReview.Trend.DOWN -> TrendStyle(Icons.AutoMirrored.Rounded.TrendingDown, scheme.secondaryContainer, scheme.onSecondaryContainer, "−${Format.minutesShort(-r.diffSeconds)}")
        else -> TrendStyle(Icons.AutoMirrored.Rounded.TrendingFlat, scheme.surfaceContainerHighest, scheme.onSurfaceVariant, "±0")
    }
    Row(
        Modifier
            .clip(CircleShape)
            .background(container)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clearAndSetSemantics { contentDescription = "先週の同じ時期との差 $text" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = content)
        Spacer(Modifier.width(2.dp))
        Text("先週比", style = MaterialTheme.typography.labelSmall, color = content)
    }
}

private data class TrendStyle(val icon: ImageVector, val container: Color, val content: Color, val text: String)

/** 7日間のグラフ。矢印で1週間ずつさかのぼれる（利用開始日まで） */
@Composable
private fun SevenDaysCard(s: StatsBundle, focus: LocalDate?, guide: @Composable (Float) -> Unit, modifier: Modifier) {
    var weeksAgo by rememberSaveable { mutableIntStateOf(0) }
    // 説明するのは、今日までの7日間
    LaunchedEffect(focus) { if (focus != null) weeksAgo = 0 }
    val end = s.calc.today.minusWeeks(weeksAgo.toLong())
    val start = end.minusDays(6)
    val days = s.calc.days(start, end)
    val canGoBack = s.setupDate?.let { start > it } ?: false
    val title = if (weeksAgo == 0) "過去7日間" else "${weeksAgo}週前の7日間"
    SectionCard(
        modifier.tomoshibiNotices(weeksAgo),
        title = title,
        icon = Icons.Rounded.BarChart,
        action = {
            IconButton(onClick = { weeksAgo++ }, enabled = canGoBack) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "前の7日間")
            }
            IconButton(onClick = { weeksAgo-- }, enabled = weeksAgo > 0) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "次の7日間")
            }
        },
    ) {
        val total = days.sumOf { it.totalSeconds }
        Text(
            "${Format.dateShort(start)}〜${Format.dateShort(end)}・合計 ${Format.duration(total)}・達成 ${days.count { it.achieved }}日",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        val spot = days.indexOfFirst { it.date == focus }
        if (spot >= 0) guide((spot + 0.5f) / days.size)
        WeekBarChart(days, today = s.calc.today, focus = focus.takeIf { spot >= 0 })
    }
}

/** 学習の足あと（直近15週間） */
@Composable
private fun HeatmapCard(s: StatsBundle, onOpenDay: (LocalDate) -> Unit) {
    val days = s.heatmapDays
    val learning = days.count { it.totalSeconds > 0 }
    val achieved = days.count { it.achieved }
    SectionCard(title = "学習の足あと", icon = Icons.Rounded.GridView) {
        Text(
            "直近${StudyHeatmap.WEEKS}週間で${learning}日学習・${achieved}日達成。マスをタップすると、その日の内訳を開きます。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        StudyHeatmapGrid(days, today = s.calc.today, onOpenDay = onOpenDay)
    }
}

@Composable
private fun Totals(s: StatsBundle) {
    val today = s.calc.today
    val week = s.calc.days(StudyWeek.startOf(today), today)
    val month = s.calc.days(today.withDayOfMonth(1), today)
    val flame = LocalStatusColors.current.flame
    SectionCard(title = "合計", icon = Icons.Rounded.CalendarMonth) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("今週", Format.duration(week.sumOf { it.totalSeconds }), Modifier.weight(1f), icon = Icons.Rounded.DateRange)
            StatTile("今月", Format.duration(month.sumOf { it.totalSeconds }), Modifier.weight(1f), icon = Icons.Rounded.CalendarMonth)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("最長記録", "${s.streak.longest}日", Modifier.weight(1f), icon = Icons.Rounded.Whatshot, accent = flame)
            StatTile("累計達成", "${s.streak.achievedDays}日", Modifier.weight(1f), icon = Icons.Rounded.TaskAlt)
        }
        Spacer(Modifier.height(8.dp))
        StatTile("累計学習時間", Format.duration(s.streak.totalSeconds), Modifier.fillMaxWidth(), icon = Icons.Rounded.Schedule)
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
    SectionCard(title = "アプリ別（今月）", icon = Icons.Rounded.Apps) {
        if (perApp.isEmpty() && manual == 0L) {
            Text("まだ記録がありません", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        perApp.forEach { (pkg, v) -> BreakdownRow(s.appName(pkg), v.first, "${v.second}回", v.first.toFloat() / max) }
        if (manual > 0) BreakdownRow("手動記録・タイマー", manual, null, manual.toFloat() / max)
    }
}

@Composable
private fun BreakdownRow(name: String, seconds: Long, sub: String?, ratio: Float, color: Color = LocalStatusColors.current.achieved, leading: (@Composable () -> Unit)? = null) {
    Column(Modifier.padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(8.dp))
            }
            Text(name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub + "・", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(Format.duration(seconds), fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            gapSize = 0.dp,
            drawStopIndicator = {},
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
    SectionCard(title = "グループ別（今月）", icon = Icons.Rounded.Category) {
        totals.forEach { (g, sec, achieved) ->
            BreakdownRow(
                name = g.name,
                seconds = sec,
                sub = "達成${achieved}日",
                ratio = sec.toFloat() / max,
                color = GroupColors.of(g.colorKey),
                leading = { GroupDot(g.colorKey) },
            )
        }
    }
}

@Composable
private fun Badges(s: StatsBundle) {
    val flame = LocalStatusColors.current.flame
    SectionCard(title = "実績バッジ", icon = Icons.Rounded.EmojiEvents) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            NotificationPlanner.MILESTONES.forEach { m ->
                val got = s.streak.longest >= m
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.medium)
                        .background(if (got) flame.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(vertical = 12.dp)
                        .clearAndSetSemantics { contentDescription = "${m}日連続達成バッジ、${if (got) "獲得済み" else "未獲得"}" },
                ) {
                    Icon(
                        if (got) Icons.Rounded.EmojiEvents else Icons.Outlined.EmojiEvents,
                        contentDescription = null,
                        tint = if (got) flame else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(40.dp),
                    )
                    Text("${m}日", fontWeight = FontWeight.Bold)
                    val progress = (s.streak.current.toFloat() / m).coerceIn(0f, 1f)
                    if (got) {
                        Text("獲得", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("あと${m - s.streak.current}日", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.width(48.dp).height(4.dp),
                            color = flame,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                        )
                    }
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
private fun Pattern(s: StatsBundle, focus: Spot?, guide: @Composable (Float) -> Unit, modifier: Modifier) {
    val pattern = s.pattern
    SectionCard(modifier, title = "学習パターン（直近14日間）", icon = Icons.Rounded.Schedule) {
        Text("曜日別", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(4.dp))
        if (focus is Spot.Weekday) guide((StudyWeek.ORDER.indexOf(focus.day) + 0.5f) / StudyWeek.ORDER.size)
        WeekdayBars(pattern.byWeekday)
        Spacer(Modifier.height(12.dp))
        Text("時間帯別", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(4.dp))
        if (focus is Spot.Hour) guide((focus.hour + 0.5f) / pattern.byHour.size)
        HourBars(pattern.byHour, focus = (focus as? Spot.Hour)?.hour)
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
