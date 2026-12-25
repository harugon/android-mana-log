package com.harugon.manalog.ui.home

import android.graphics.Bitmap
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.harugon.manalog.R
import com.harugon.manalog.domain.logic.StudyTimer
import com.harugon.manalog.domain.logic.StudyWeek
import com.harugon.manalog.domain.logic.StudyTimerState
import com.harugon.manalog.domain.logic.TimerPhase
import com.harugon.manalog.domain.model.DayStats
import com.harugon.manalog.ui.StatsBundle
import com.harugon.manalog.ui.common.AnimatedCount
import com.harugon.manalog.ui.common.AppIcon
import com.harugon.manalog.ui.common.Dot
import com.harugon.manalog.ui.common.ExpressiveShapes
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.ProgressRing
import com.harugon.manalog.ui.common.SectionCard
import com.harugon.manalog.ui.common.animateProgress
import com.harugon.manalog.ui.common.dayCellColors
import com.harugon.manalog.ui.common.rememberNow
import com.harugon.manalog.ui.common.rememberReducedMotion
import com.harugon.manalog.ui.groups.GoalProgressRow
import com.harugon.manalog.ui.groups.GroupDot
import com.harugon.manalog.ui.theme.LocalStatusColors
import com.harugon.manalog.ui.theme.heroBrush
import java.time.LocalDate

/** ホームの「まずは少しだけ」で選べるタイマーの時間（分） */
internal val QUICK_START_MINUTES = listOf(5, 10, 25)

/**
 * ホームの主役。「今日の学習」（進捗リング・時間・目標）と「連続達成」をひとつにまとめ、
 * 開いてすぐに今日の状況がわかるようにする。タップで今日の内訳へ。
 */
@Composable
internal fun TodayHeroCard(s: StatsBundle, onOpenDetail: () -> Unit) {
    val today = s.today
    val scheme = MaterialTheme.colorScheme
    val progress = if (today.achieved) 1f else (today.totalSeconds.toFloat() / today.progressGoalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)
    val shownProgress by animateProgress(progress, label = "today")
    val statusText = when {
        today.achieved -> "今日の目標達成！おめでとう！"
        today.totalSeconds > 0 -> "あと${Format.duration(today.remainingSeconds)}で目標達成"
        else -> "今日も、少しだけ前へ。"
    }
    val goalLabel = if (s.allGroupsMode) "すべてのグループの目標" else "目標 ${Format.duration(today.goalSeconds.toLong())}"
    val desc = "今日の学習 ${Format.duration(today.totalSeconds)}、$goalLabel。$statusText"
    // 主役のカードは Expressive のいちばん大きな角丸で、ほかのカードより一段やわらかく
    val shape = MaterialTheme.shapes.extraLargeIncreased
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(heroBrush())
            .clickable(onClickLabel = "今日の内訳を表示", onClick = onOpenDetail)
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("今日の学習", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
            Text("内訳", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clearAndSetSemantics { contentDescription = desc }) {
            ProgressRing(
                progress = progress,
                color = if (today.achieved) LocalStatusColors.current.achieved else LocalStatusColors.current.flame,
                trackColor = scheme.surfaceContainerLowest.copy(alpha = 0.7f),
                strokeWidth = 14.dp,
                modifier = Modifier.size(128.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${(shownProgress.coerceIn(0f, 1f) * 100).toInt()}%", style = MaterialTheme.typography.headlineSmallEmphasized)
                    Text(if (today.achieved) "達成" else "目標まで", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                Text(Format.duration(today.totalSeconds), style = MaterialTheme.typography.displaySmallEmphasized)
                Text(goalLabel, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                if (today.achieved) {
                    Row(
                        Modifier.clip(CircleShape).background(scheme.primary).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("目標達成！", style = MaterialTheme.typography.labelLarge, color = scheme.onPrimary)
                    }
                } else {
                    Text(statusText, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (today.hasProvisional) {
            Spacer(Modifier.height(8.dp))
            Text("計測中の区間を含む暫定値です", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        if (!today.measured) {
            Spacer(Modifier.height(4.dp))
            Text("今日は一部の時間を計測できていません（未計測）。", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        if (today.apps.isNotEmpty() || today.manualSeconds > 0) {
            Spacer(Modifier.height(12.dp))
            today.apps.take(3).forEach { a -> BreakdownLine(s.appName(a.packageName), a.seconds) }
            if (today.manualSeconds > 0) BreakdownLine("手動記録・タイマー", today.manualSeconds)
        }
        Spacer(Modifier.height(16.dp))
        StreakStrip(s)
    }
}

@Composable
private fun BreakdownLine(name: String, seconds: Long) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Dot(LocalStatusColors.current.achieved, size = 8.dp)
        Spacer(Modifier.width(8.dp))
        Text(name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        Text(Format.duration(seconds), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

/** 連続達成・最長記録・累計達成を横に並べた帯（ヒーローカードの下段） */
@Composable
private fun StreakStrip(s: StatsBundle) {
    val streak = s.streak
    val colors = LocalStatusColors.current
    val label = "連続達成 ${streak.current}日。最長記録 ${streak.longest}日。累計達成 ${streak.achievedDays}日。"
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.65f))
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(ExpressiveShapes.sunny).background(colors.flame.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                Image(painterResource(R.drawable.ic_flame), contentDescription = null, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1.2f)) {
                Text("連続達成", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.Bottom) {
                    AnimatedCount(streak.current, style = MaterialTheme.typography.headlineMediumEmphasized)
                    Text(" 日", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 4.dp))
                }
            }
            StripStat("最長記録", "${streak.longest}日", Modifier.weight(1f))
            StripStat("累計達成", "${streak.achievedDays}日", Modifier.weight(1f))
        }
        val note = when {
            streak.hasPendingDay -> "未計測の日があるため、連続記録は確認待ちです。学習していた場合は手動で記録すると反映されます。"
            !s.today.achieved && streak.currentBeforeToday > 0 -> "今日も達成すると ${streak.currentBeforeToday + 1}日連続です。"
            streak.current == 0 && streak.longest == 0 -> "目標を達成した日から、連続記録が始まります。"
            else -> null
        }
        if (note != null) {
            Spacer(Modifier.height(8.dp))
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StripStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

/**
 * 学習の始め方。学習アプリを開くほか、タイマーで「5分だけ」などをワンタップで始められる
 * （始めるハードルを下げる）。
 */
@Composable
internal fun StudyCard(
    s: StatsBundle,
    appIcon: (String) -> Bitmap?,
    timerActive: Boolean,
    onLaunch: (String?) -> Unit,
    onOpenApps: () -> Unit,
    onOpenTimer: () -> Unit,
    onQuickStart: (Int) -> Unit,
) {
    SectionCard(title = "学習をはじめよう", icon = Icons.Rounded.RocketLaunch) {
        if (s.enabledApps.isEmpty()) {
            Text(
                "紙の教材で勉強するときは、勉強タイマーで教科ごとに記録できます。学習アプリを登録すると利用時間も自動で記録されます。",
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            // 押すと角が締まる Expressive のボタン（少し背の高いサイズで主役の操作だとわかるように）
            Button(
                onClick = { onLaunch(null) },
                modifier = Modifier.fillMaxWidth().heightIn(min = ButtonDefaults.MediumContainerHeight),
                shapes = ButtonDefaults.shapes(),
                contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.iconSizeFor(ButtonDefaults.MediumContainerHeight)),
                )
                Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(ButtonDefaults.MediumContainerHeight)))
                Text("学習をはじめる", style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight))
            }
            Spacer(Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(s.enabledApps, key = { it.packageName }) { app ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(72.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(onClickLabel = "${app.displayName}を起動") { onLaunch(app.packageName) }
                            .padding(4.dp),
                    ) {
                        AppIcon(app.packageName, appIcon, size = 48.dp)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            app.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        if (!timerActive) {
            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))
            Text(
                "タイマーで、まずは少しだけ",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QUICK_START_MINUTES.forEach { m ->
                    AssistChip(
                        onClick = { onQuickStart(m) },
                        label = { Text("${m}分") },
                        modifier = Modifier.semantics { contentDescription = "${m}分のタイマーをすぐに始める" },
                    )
                }
                AssistChip(
                    onClick = onOpenTimer,
                    label = { Text("ほかの時間") },
                    leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
                )
            }
        }
        if (s.enabledApps.isEmpty()) {
            Spacer(Modifier.height(4.dp))
            OutlinedButton(onClick = onOpenApps) { Text("アプリを選ぶ") }
        }
    }
}

@Composable
internal fun WeekCard(s: StatsBundle, onOpenDay: (LocalDate) -> Unit) {
    val weekStart = StudyWeek.startOf(s.calc.today)
    val days = s.calc.days(weekStart, weekStart.plusDays(6))
    val total = days.sumOf { it.totalSeconds }
    SectionCard(title = "今週の記録", icon = Icons.Rounded.DateRange) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            days.forEach { d -> WeekDay(d, isToday = d.date == s.calc.today, onClick = { onOpenDay(d.date) }) }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Rounded.EventNote, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                "今週の合計 ${Format.duration(total)}・達成 ${days.count { it.achieved }}日",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun WeekDay(d: DayStats, isToday: Boolean, onClick: () -> Unit) {
    val (bg, fg) = dayCellColors(d)
    val label = "${Format.dateShort(d.date)} ${Format.statusLabel(d.status)} ${Format.duration(d.totalSeconds)}"
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(2.dp)
            .clearAndSetSemantics { contentDescription = label },
    ) {
        Text(
            Format.dayOfWeekShort(d.date.dayOfWeek),
            style = MaterialTheme.typography.labelSmall,
            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
        )
        Spacer(Modifier.height(4.dp))
        // 達成した日はクッキー型にして、色だけでなく形でも達成がわかるようにする
        val cellShape = if (d.achieved) ExpressiveShapes.badge else CircleShape
        Box(
            Modifier
                .size(38.dp)
                .clip(cellShape)
                .background(bg)
                .border(
                    width = if (isToday) 2.dp else 1.dp,
                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    shape = cellShape,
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
        if (isToday) {
            Spacer(Modifier.height(2.dp))
            Box(Modifier.size(width = 16.dp, height = 3.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
    }
}

/** 学習グループごとの今日の進み具合 */
@Composable
internal fun GroupsCard(s: StatsBundle, onOpenGroups: () -> Unit) {
    SectionCard(Modifier.clickable(onClickLabel = "学習グループを開く", onClick = onOpenGroups), title = "学習グループ", icon = Icons.Rounded.Category) {
        if (s.allGroupsMode) {
            Text(
                "すべてのグループの目標を達成すると、今日の達成になります。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
        s.today.groups.forEach { g -> GoalProgressRow(g, streak = s.groupStreaks[g.groupId] ?: 0) }
    }
}

/** 動いている勉強タイマー（タップでタイマー画面へ） */
@Composable
internal fun ActiveTimerCard(state: StudyTimerState, s: StatsBundle, onOpen: () -> Unit) {
    val now by rememberNow(intervalMillis = 1_000)
    val d = StudyTimer.normalize(state, now).first
    val subject = d.groupId?.let { id -> s.snapshot.groups.firstOrNull { it.id == id } }
    val status = when {
        d.completed -> "終了・記録待ち"
        d.phase == TimerPhase.BREAK -> "休憩中"
        d.isWaitingFocus -> "次の集中を待っています"
        !d.isRunning -> "一時停止中"
        else -> "集中中"
    }
    val remaining = d.remaining(now)
    val clockText = Format.clock(remaining ?: d.phaseElapsed(now), roundUp = remaining != null)
    val label = "勉強タイマー、${subject?.name ?: "教科なし"}、$status、$clockText"
    Card(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                if (d.isRunning) LiveDot(Modifier.align(Alignment.TopEnd))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (subject != null) {
                        GroupDot(subject.colorKey, 10.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(subject?.name ?: "教科なし", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    status + "・集中 ${Format.minutesShort(d.focusMillis(now) / 1000)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Text(
                clockText,
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

/** 動いていることを示す、ゆっくり明滅する点 */
@Composable
private fun LiveDot(modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val pulse by rememberInfiniteTransition(label = "live").animateFloat(
        initialValue = 1f, targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "liveAlpha",
    )
    Box(
        modifier
            .size(8.dp)
            .alpha(if (reduced) 1f else pulse)
            .clip(CircleShape)
            .background(LocalStatusColors.current.flame),
    )
}
