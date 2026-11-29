package com.harugon.manalog.ui.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.harugon.manalog.R
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harugon.manalog.domain.model.CoverageStatus
import com.harugon.manalog.domain.model.DayStats
import com.harugon.manalog.domain.model.DayStatus
import com.harugon.manalog.ui.MainViewModel
import com.harugon.manalog.ui.StatsBundle
import com.harugon.manalog.ui.SystemStatus
import com.harugon.manalog.ui.common.AppIcon
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.ManualEntryDialog
import com.harugon.manalog.ui.common.SectionCard
import com.harugon.manalog.ui.mascot.ConfettiOverlay
import com.harugon.manalog.ui.mascot.MascotCard
import com.harugon.manalog.ui.theme.LocalStatusColors
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: MainViewModel,
    onOpenApps: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onOpenGroups: () -> Unit = {},
    onOpenTimer: () -> Unit = {},
    onOpenForest: () -> Unit = {},
) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()
    val system by vm.systemStatus.collectAsStateWithLifecycle()
    val syncing by vm.syncing.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showManual by remember { mutableStateOf(false) }
    val cheer by vm.cheer.collectAsStateWithLifecycle()
    val celebration by vm.celebration.collectAsStateWithLifecycle()
    var celebrateKey by remember { mutableIntStateOf(0) }
    // 目標を達成した日に初めてホームを開いたら、お祝いを1回再生する
    LaunchedEffect(cheer?.shouldCelebrate, cheer?.date) {
        val c = cheer ?: return@LaunchedEffect
        if (c.shouldCelebrate) {
            celebrateKey++
            vm.markCelebrated(c.date)
        }
    }

    fun launch(pkg: String?) {
        scope.launch {
            val intent = vm.startStudy(pkg)
            if (intent == null || !context.tryStart(intent)) onOpenApps()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("まなログ", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { vm.sync() }, enabled = !syncing) {
                        Icon(Icons.Outlined.Sync, contentDescription = "記録を更新")
                    }
                },
            )
        },
        floatingActionButton = {
            androidx.compose.material3.ExtendedFloatingActionButton(
                onClick = { showManual = true },
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("手動で記録") },
            )
        },
    ) { padding ->
        val s = stats
        if (s == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusBanners(s, system, onGrant = { context.tryStart(vm.usageSettingsIntent()) }, onOpenApps = onOpenApps)
            timer?.let { t -> ActiveTimerCard(t, s, onOpenTimer) }
            cheer?.let { c ->
                val growthPrefs = s.snapshot.settings.growth
                val onTap = {
                    vm.nextCheer()
                    if (s.today.achieved) celebrateKey++
                }
                if (growthPrefs.homeVisible) {
                    com.harugon.manalog.ui.forest.GrowthCard(
                        growth = s.growth,
                        scene = vm.forestScene(s),
                        message = c.message,
                        mood = c.mood,
                        aiGenerated = c.aiGenerated,
                        celebrateKey = celebrateKey,
                        collapsed = growthPrefs.homeCollapsed,
                        animate = growthPrefs.animation,
                        onTapMascot = onTap,
                        onToggleCollapsed = { vm.setGrowthHomeCollapsed(!growthPrefs.homeCollapsed) },
                        onOpenForest = onOpenForest,
                    )
                } else {
                    MascotCard(
                        message = c.message,
                        mood = c.mood,
                        aiGenerated = c.aiGenerated,
                        celebrateKey = celebrateKey,
                        onTap = onTap,
                        level = s.growth.level.level,
                    )
                }
            }
            StreakCard(s)
            TodayCard(s, onOpenDetail = { onOpenDay(s.calc.today) })
            if (s.today.groups.isNotEmpty()) GroupsCard(s, onOpenGroups)
            StudyCard(s, vm, onLaunch = ::launch, onOpenApps = onOpenApps, onOpenTimer = onOpenTimer, timerActive = timer != null)
            WeekCard(s, onOpenDay)
            Spacer(Modifier.height(88.dp))
        }
        ConfettiOverlay(trigger = celebrateKey, modifier = Modifier.padding(padding))
        // 成長演出（育成カードを表示しているときだけ。非表示でも学習の森で確認できる）
        val growthCelebration = celebration
        if (growthCelebration != null && s.snapshot.settings.growth.homeVisible) {
            com.harugon.manalog.ui.forest.GrowthCelebrationDialog(
                celebration = growthCelebration,
                growth = s.growth,
                animate = s.snapshot.settings.growth.animation,
                onDismiss = { vm.acknowledgeCelebration(growthCelebration) },
                onOpenForest = {
                    vm.acknowledgeCelebration(growthCelebration)
                    onOpenForest()
                },
            )
        }
        if (showManual) {
            ManualEntryDialog(
                zone = s.zone,
                now = System.currentTimeMillis(),
                initialDate = s.calc.today,
                existing = null,
                onDismiss = { showManual = false },
                groups = s.snapshot.groups,
                onSave = { start, end, memo, groupId ->
                    vm.saveManual(null, start, end, memo, groupId)
                    showManual = false
                },
            )
        }
    }
}

fun Context.tryStart(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

@Composable
private fun StatusBanners(s: StatsBundle, system: SystemStatus, onGrant: () -> Unit, onOpenApps: () -> Unit) {
    if (!system.usageGranted) {
        Banner(
            title = "自動計測が停止しています",
            text = "使用状況へのアクセスが許可されていないため、学習時間を自動で記録できません。この間は「未計測」として扱い、未学習の通知は送りません。手動記録は利用できます。",
            action = "許可する",
            onAction = onGrant,
            warning = true,
        )
    } else if (s.enabledApps.isEmpty()) {
        Banner(
            title = "学習アプリを登録しましょう",
            text = "登録したアプリの利用時間が自動で記録されます。",
            action = "アプリを選ぶ",
            onAction = onOpenApps,
            warning = false,
        )
    } else if (system.coverageStatus == CoverageStatus.ERROR) {
        Banner(
            title = "記録を取得できませんでした",
            text = "時間をおいて自動で再試行します。取得できなかった時間は未計測として扱います。",
            action = null,
            onAction = {},
            warning = true,
        )
    }
}

@Composable
private fun Banner(title: String, text: String, action: String?, onAction: () -> Unit, warning: Boolean) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (warning) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (warning) Icons.Outlined.WarningAmber else Icons.Outlined.Info, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(4.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
            if (action != null) {
                TextButton(onClick = onAction, modifier = Modifier.align(Alignment.End)) { Text(action) }
            }
        }
    }
}

@Composable
private fun StreakCard(s: StatsBundle) {
    val colors = LocalStatusColors.current
    val streak = s.streak
    val label = "連続達成 ${streak.current}日。最長記録 ${streak.longest}日。"
    SectionCard(Modifier.semantics(mergeDescendants = true) { contentDescription = label }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(colors.flame.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Image(painterResource(R.drawable.ic_flame), contentDescription = null, modifier = Modifier.size(40.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("連続達成", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${streak.current}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                    Text(" 日", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 6.dp))
                }
                Text(
                    "最長 ${streak.longest}日・累計達成 ${streak.achievedDays}日",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (streak.hasPendingDay) {
            Spacer(Modifier.height(8.dp))
            Text(
                "未計測の日があるため、連続記録は確認待ちです。学習していた場合は手動で記録すると反映されます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (!s.today.achieved && streak.currentBeforeToday > 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                "今日も達成すると ${streak.currentBeforeToday + 1}日連続です。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TodayCard(s: StatsBundle, onOpenDetail: () -> Unit) {
    val today = s.today
    val progress = if (today.achieved) 1f else (today.totalSeconds.toFloat() / today.progressGoalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)
    val statusText = when {
        today.achieved -> "今日の目標達成！おめでとう！"
        today.totalSeconds > 0 -> "あと${Format.duration(today.remainingSeconds)}で目標達成"
        else -> "今日も、少しだけ前へ。"
    }
    val goalLabel = if (today.groups.isNotEmpty() && s.snapshot.settings.achievementMode == com.harugon.manalog.domain.model.AchievementMode.ALL_GROUPS) "すべてのグループの目標" else "目標 ${Format.duration(today.goalSeconds.toLong())}"
    val desc = "今日の学習 ${Format.duration(today.totalSeconds)}、$goalLabel。$statusText"
    SectionCard(
        Modifier.clickable(onClickLabel = "今日の内訳を表示", onClick = onOpenDetail),
        title = "今日の学習",
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clearAndSetSemantics { contentDescription = desc }) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(120.dp)) {
                CircularProgressIndicator(
                    progress = { 1f },
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    strokeWidth = 12.dp,
                )
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxSize(),
                    color = if (today.achieved) MaterialTheme.colorScheme.primary else LocalStatusColors.current.flame,
                    strokeWidth = 12.dp,
                    strokeCap = StrokeCap.Round,
                    trackColor = androidx.compose.ui.graphics.Color.Transparent,
                )
                Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                Text(Format.duration(today.totalSeconds), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(goalLabel, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (today.achieved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (today.achieved) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
        if (today.hasProvisional) {
            Spacer(Modifier.height(8.dp))
            Text("計測中の区間を含む暫定値です", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!today.measured) {
            Spacer(Modifier.height(4.dp))
            Text(
                "今日は一部の時間を計測できていません（未計測）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (today.apps.isNotEmpty() || today.manualSeconds > 0) {
            Spacer(Modifier.height(12.dp))
            today.apps.take(3).forEach { a ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text(s.appName(a.packageName), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(Format.duration(a.seconds))
                }
            }
            if (today.manualSeconds > 0) {
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text("手動記録・タイマー", modifier = Modifier.weight(1f))
                    Text(Format.duration(today.manualSeconds))
                }
            }
        }
    }
}

@Composable
private fun StudyCard(
    s: StatsBundle,
    vm: MainViewModel,
    onLaunch: (String?) -> Unit,
    onOpenApps: () -> Unit,
    onOpenTimer: () -> Unit,
    timerActive: Boolean,
) {
    SectionCard(title = "学習アプリ") {
        if (s.enabledApps.isEmpty()) {
            Text(
                "紙の教材で勉強するときは、勉強タイマーで教科ごとに記録できます。学習アプリを登録すると利用時間も自動で記録されます。",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onOpenTimer) {
                    Icon(Icons.Outlined.Timer, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("勉強タイマー")
                }
                OutlinedButton(onClick = onOpenApps) { Text("アプリを選ぶ") }
            }
        } else {
            Button(onClick = { onLaunch(null) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("学習をはじめる")
            }
            if (!timerActive) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onOpenTimer, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Timer, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("勉強タイマーで記録する")
                }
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
                        AppIcon(app.packageName, vm::appIcon, size = 48.dp)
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
    }
}

@Composable
private fun WeekCard(s: StatsBundle, onOpenDay: (LocalDate) -> Unit) {
    val weekStart = s.calc.today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
    val days = s.calc.days(weekStart, weekStart.plusDays(6))
    val total = days.sumOf { it.totalSeconds }
    SectionCard(title = "今週の記録") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            days.forEach { d -> WeekDay(d, isToday = d.date == s.calc.today, onClick = { onOpenDay(d.date) }) }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Outlined.EventNote, contentDescription = null, modifier = Modifier.size(18.dp))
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
    val c = LocalStatusColors.current
    val (bg, fg) = when (d.status) {
        DayStatus.ACHIEVED -> c.achieved to c.onAchieved
        DayStatus.PARTIAL -> c.partial to c.onPartial
        DayStatus.TODAY -> (if (d.totalSeconds > 0) c.partial else MaterialTheme.colorScheme.surface) to c.onPartial
        DayStatus.MISSED, DayStatus.REST -> c.missed to c.onMissed
        DayStatus.UNMEASURED -> c.missed.copy(alpha = 0.5f) to c.onMissed
        else -> MaterialTheme.colorScheme.surface to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val label = "${Format.dateShort(d.date)} ${Format.statusLabel(d.status)} ${Format.duration(d.totalSeconds)}"
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(2.dp)
            .clearAndSetSemantics { contentDescription = label },
    ) {
        Text(Format.dayOfWeekShort(d.date.dayOfWeek), style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(bg)
                .then(if (isToday) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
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
private fun GroupsCard(s: StatsBundle, onOpenGroups: () -> Unit) {
    val allMode = s.snapshot.settings.achievementMode == com.harugon.manalog.domain.model.AchievementMode.ALL_GROUPS
    SectionCard(Modifier.clickable(onClickLabel = "学習グループを開く", onClick = onOpenGroups), title = "学習グループ") {
        if (allMode) {
            Text(
                "すべてのグループの目標を達成すると、今日の達成になります。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
        s.today.groups.forEach { g ->
            val streak = s.groupStreaks[g.groupId] ?: 0
            val ratio = (g.seconds.toFloat() / g.goalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)
            val label = buildString {
                append("${g.name}、${Format.duration(g.seconds)}、目標 ${Format.duration(g.goalSeconds.toLong())}")
                append(if (g.achieved) "、達成" else "、あと${Format.duration(g.remainingSeconds)}")
                if (streak > 0) append("、${streak}日連続")
            }
            Column(Modifier.padding(vertical = 6.dp).clearAndSetSemantics { contentDescription = label }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    com.harugon.manalog.ui.groups.GroupDot(g.colorKey)
                    Spacer(Modifier.width(8.dp))
                    Text(g.name, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (streak > 0) {
                        Icon(
                            painterResource(R.drawable.ic_flame),
                            contentDescription = null,
                            tint = androidx.compose.ui.graphics.Color.Unspecified,
                            modifier = Modifier.size(16.dp),
                        )
                        Text("${streak}日", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        if (g.achieved) "達成！" else "${Format.minutesShort(g.seconds)} / ${g.goalSeconds / 60}分",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (g.achieved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.height(6.dp))
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { ratio },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = com.harugon.manalog.ui.groups.GroupColors.of(g.colorKey),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                )
            }
        }
    }
}

/** 動いている勉強タイマー（タップでタイマー画面へ） */
@Composable
private fun ActiveTimerCard(state: com.harugon.manalog.domain.logic.StudyTimerState, s: StatsBundle, onOpen: () -> Unit) {
    val now by androidx.compose.runtime.produceState(System.currentTimeMillis(), state) {
        while (true) {
            value = System.currentTimeMillis()
            kotlinx.coroutines.delay(1_000)
        }
    }
    val d = com.harugon.manalog.domain.logic.StudyTimer.normalize(state, now).first
    val subject = d.groupId?.let { id -> s.snapshot.groups.firstOrNull { it.id == id } }
    val status = when {
        d.completed -> "終了・記録待ち"
        d.phase == com.harugon.manalog.domain.logic.TimerPhase.BREAK -> "休憩中"
        d.isWaitingFocus -> "次の集中を待っています"
        !d.isRunning -> "一時停止中"
        else -> "集中中"
    }
    val clock = (d.remaining(now) ?: d.phaseElapsed(now)) / 1000
    val clockText = if (clock >= 3600) "%d:%02d:%02d".format(clock / 3600, clock % 3600 / 60, clock % 60) else "%02d:%02d".format(clock / 60, clock % 60)
    val label = "勉強タイマー、${subject?.name ?: "教科なし"}、$status、$clockText"
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (subject != null) {
                        com.harugon.manalog.ui.groups.GroupDot(subject.colorKey, 10.dp)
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
