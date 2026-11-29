package com.harugon.manalog.ui.timer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AlarmOn
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harugon.manalog.domain.logic.StudyTimer
import com.harugon.manalog.domain.logic.StudyTimerState
import com.harugon.manalog.domain.logic.TimerConfig
import com.harugon.manalog.domain.logic.TimerMode
import com.harugon.manalog.domain.logic.TimerPhase
import com.harugon.manalog.domain.model.StudyGroup
import com.harugon.manalog.ui.MainViewModel
import com.harugon.manalog.ui.StatsBundle
import com.harugon.manalog.ui.common.ConfirmDialog
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.SectionCard
import com.harugon.manalog.ui.groups.GroupColors
import com.harugon.manalog.ui.groups.GroupDot
import com.harugon.manalog.ui.home.tryStart
import kotlinx.coroutines.delay

/** 休憩中の色 */
private val BreakColor = Color(0xFF1E9A9A)

/**
 * 勉強タイマー（教科ごと）。ストップウォッチ・ポモドーロ・カウントダウンから選び、
 * 集中した時間を教科（学習グループ）の記録として保存する。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerScreen(vm: MainViewModel, onAddSubject: () -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val active by vm.timer.collectAsStateWithLifecycle()
    val system by vm.systemStatus.collectAsStateWithLifecycle()
    val s = stats
    if (s == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val prefs = s.snapshot.settings.timer
    val groups = s.snapshot.groups
    val context = LocalContext.current

    var mode by rememberSaveable { mutableStateOf(prefs.lastMode) }
    var groupId by rememberSaveable { mutableStateOf(prefs.lastGroupId?.takeIf { id -> groups.any { it.id == id } }) }
    var showSettings by remember { mutableStateOf(false) }
    var finishing by remember { mutableStateOf(false) }
    var resumeAfterFinish by remember { mutableStateOf(false) }
    var autoFinishShownFor by rememberSaveable { mutableStateOf<Long?>(null) }

    // 動いている間だけ細かく時計を進める
    val now by produceState(System.currentTimeMillis(), active?.isRunning) {
        value = System.currentTimeMillis()
        while (active?.isRunning == true) {
            delay(250)
            value = System.currentTimeMillis()
        }
    }
    val timer = active
    val display = timer?.let { StudyTimer.normalize(it, now).first }

    // 画面の時計がフェーズの切り替わりに達したら、保存・お知らせを更新する
    val transitioned = timer != null && display != timer
    LaunchedEffect(transitioned, timer) { if (transitioned) vm.reconcileTimer() }

    // カウントダウンが終わったら、記録の確認を1回だけ出す
    LaunchedEffect(display?.completed, display?.startedAt) {
        val d = display ?: return@LaunchedEffect
        if (d.completed && autoFinishShownFor != d.startedAt) {
            autoFinishShownFor = d.startedAt
            resumeAfterFinish = false
            finishing = true
        }
    }

    // 動いている間は画面を消さない（設定でオフにできる）
    val view = LocalView.current
    val keepOn = prefs.keepScreenOn && display?.isRunning == true
    DisposableEffect(keepOn) {
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = false }
    }

    val activeGroupId = display?.groupId ?: groupId
    val accent = activeGroupId?.let { id -> groups.firstOrNull { it.id == id } }?.let { GroupColors.of(it.colorKey) }
        ?: MaterialTheme.colorScheme.primary

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("勉強タイマー", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { showSettings = true }) { Icon(Icons.Outlined.Tune, contentDescription = "タイマーの設定") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (display == null) {
                ModeSelector(mode) {
                    mode = it
                    vm.setTimerSelection(it, groupId)
                }
                SubjectSelector(
                    groups = groups,
                    selected = groupId,
                    onSelect = {
                        groupId = it
                        vm.setTimerSelection(mode, it)
                    },
                    onAdd = onAddSubject,
                )
            } else {
                ActiveHeader(display, groups)
            }

            TimerDial(
                state = display,
                idleMode = mode,
                config = prefs.config,
                now = now,
                accent = accent,
                todaySeconds = s.today.totalSeconds,
                goalSeconds = s.today.progressGoalSeconds,
            )

            Controls(
                state = display,
                onStart = { vm.startTimer(mode, groupId) },
                onPause = vm::pauseTimer,
                onResume = vm::resumeTimer,
                onSkipBreak = vm::skipBreak,
                onFinish = {
                    resumeAfterFinish = display?.isRunning == true
                    if (display?.isRunning == true) vm.pauseTimer()
                    finishing = true
                },
            )

            if (display == null) {
                IdleOptions(mode, prefs.config, onCountdown = { vm.setTimerConfig(prefs.config.copy(countdownMinutes = it)) }, onEdit = { showSettings = true })
            } else if (display.mode != TimerMode.COUNTDOWN || display.segments.size > 1) {
                Text(
                    "集中した時間 ${Format.duration(display.focusMillis(now) / 1000)}" +
                        (if (display.mode == TimerMode.POMODORO && display.round > 0) "（${display.round}回完了）" else "") +
                        "・終了すると記録されます",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            val needsAlarm = (display?.mode ?: mode) != TimerMode.STOPWATCH
            if (needsAlarm && !system.exactAlarmAllowed) {
                ExactAlarmHint(onOpen = { context.tryStart(vm.exactAlarmSettingsIntent()) })
            }

            TodaySubjects(s, pendingMillis = display?.focusMillis(now) ?: 0L, pendingGroupId = display?.groupId)
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showSettings) {
        TimerSettingsDialog(
            config = prefs.config,
            keepScreenOn = prefs.keepScreenOn,
            timerActive = display != null,
            onDismiss = { showSettings = false },
            onSave = { c, keep ->
                vm.setTimerConfig(c)
                vm.setTimerKeepScreenOn(keep)
                showSettings = false
            },
        )
    }

    if (finishing && display != null) {
        FinishDialog(
            state = display,
            now = now,
            groups = groups,
            canContinue = !display.completed,
            onRecord = { memo, gid ->
                finishing = false
                vm.finishTimer(memo, record = true, groupId = gid)
            },
            onDiscard = {
                finishing = false
                vm.finishTimer(null, record = false)
            },
            onContinue = {
                finishing = false
                if (resumeAfterFinish) vm.resumeTimer()
            },
            onDismiss = { finishing = false },
        )
    }
}

private data class ModeItem(val mode: TimerMode, val label: String, val icon: ImageVector, val description: String)

private val modeItems = listOf(
    ModeItem(TimerMode.POMODORO, "ポモドーロ", Icons.Outlined.Autorenew, "集中と休憩をくり返す"),
    ModeItem(TimerMode.COUNTDOWN, "タイマー", Icons.Outlined.HourglassBottom, "決めた時間で終わる"),
    ModeItem(TimerMode.STOPWATCH, "ストップウォッチ", Icons.Outlined.Timer, "止めるまで計る"),
)

@Composable
private fun ModeSelector(selected: TimerMode, onSelect: (TimerMode) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        modeItems.forEach { item ->
            val isSel = item.mode == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow)
                    .then(if (isSel) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)) else Modifier)
                    .selectable(selected = isSel, role = Role.RadioButton) { onSelect(item.mode) }
                    .padding(vertical = 10.dp, horizontal = 4.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "${item.label}、${item.description}" },
            ) {
                Icon(
                    item.icon,
                    contentDescription = null,
                    tint = if (isSel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    item.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    color = if (isSel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun SubjectSelector(groups: List<StudyGroup>, selected: Long?, onSelect: (Long?) -> Unit, onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text("教科", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text("なし") })
            groups.forEach { g ->
                FilterChip(
                    selected = selected == g.id,
                    onClick = { onSelect(g.id) },
                    label = { Text(g.name) },
                    leadingIcon = { GroupDot(g.colorKey, 10.dp) },
                )
            }
            AssistChip(
                onClick = onAdd,
                label = { Text("教科を追加") },
                leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
        }
        if (groups.isEmpty()) {
            Text(
                "教科（学習グループ）を作ると、教科ごとの時間・目標・連続日数がわかります。アプリを登録していなくても使えます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ActiveHeader(state: StudyTimerState, groups: List<StudyGroup>) {
    val group = state.groupId?.let { id -> groups.firstOrNull { it.id == id } }
    val modeLabel = modeItems.first { it.mode == state.mode }.label
    Row(
        Modifier
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (group != null) {
            GroupDot(group.colorKey, 12.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(group?.name ?: "教科なし", fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("  ・  $modeLabel", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 大きな時計（残り時間はリングが減っていく。ストップウォッチは今日の目標までの進み具合） */
@Composable
private fun TimerDial(
    state: StudyTimerState?,
    idleMode: TimerMode,
    config: TimerConfig,
    now: Long,
    accent: Color,
    todaySeconds: Long,
    goalSeconds: Int,
) {
    val mode = state?.mode ?: idleMode
    val inBreak = state?.phase == TimerPhase.BREAK
    val remaining = state?.remaining(now)
    val elapsed = state?.phaseElapsed(now) ?: 0L
    val target = state?.phaseTargetMs ?: when (mode) {
        TimerMode.POMODORO -> config.focusMinutes * 60_000L
        TimerMode.COUNTDOWN -> config.countdownMinutes * 60_000L
        TimerMode.STOPWATCH -> null
    }
    val shown = when {
        state == null -> target ?: 0L
        remaining != null -> remaining
        else -> elapsed
    }
    val focusSec = (state?.focusMillis(now) ?: 0L) / 1000
    val goalProgress = if (goalSeconds > 0) ((todaySeconds + focusSec).toFloat() / goalSeconds).coerceIn(0f, 1f) else 0f
    val progress = when {
        target != null -> if (state == null) 1f else ((remaining ?: 0L).toFloat() / target).coerceIn(0f, 1f)
        else -> goalProgress
    }
    val ringColor = when {
        inBreak -> BreakColor
        state != null && !state.isRunning && !state.isWaitingFocus -> MaterialTheme.colorScheme.outline
        else -> accent
    }
    val label = when {
        state == null -> when (mode) {
            TimerMode.POMODORO -> "集中 ${config.focusMinutes}分"
            TimerMode.COUNTDOWN -> "タイマー"
            TimerMode.STOPWATCH -> "ストップウォッチ"
        }
        state.completed -> "終了"
        inBreak -> "休憩中"
        state.isWaitingFocus && state.round > 0 -> "次の集中"
        mode == TimerMode.POMODORO -> "集中 ${state.round + 1}回目"
        mode == TimerMode.COUNTDOWN -> "残り"
        else -> "経過"
    }
    val sub = when {
        state == null && mode == TimerMode.STOPWATCH -> "今日 ${Format.duration(todaySeconds)}"
        state == null -> null
        state.completed -> "おつかれさまでした"
        !state.isRunning && !state.isWaitingFocus -> "一時停止中"
        inBreak -> "ひと休みしましょう"
        mode == TimerMode.STOPWATCH && goalSeconds > todaySeconds + focusSec -> "目標まで あと${Format.duration(goalSeconds - todaySeconds - focusSec)}"
        mode == TimerMode.STOPWATCH && goalSeconds > 0 -> "今日の目標達成！"
        else -> null
    }
    val track = MaterialTheme.colorScheme.surfaceVariant
    val clock = clockText(shown, roundUp = target != null)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(264.dp)
            .clearAndSetSemantics { contentDescription = "$label ${Format.duration(shown / 1000)}" + (sub?.let { "、$it" } ?: "") },
    ) {
        Canvas(Modifier.fillMaxSize().padding(8.dp)) {
            val stroke = 14.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(track, startAngle = 0f, sweepAngle = 360f, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke))
            if (progress > 0f) {
                drawArc(
                    ringColor, startAngle = -90f, sweepAngle = 360f * progress, useCenter = false,
                    topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = if (inBreak) BreakColor else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                clock,
                fontSize = if (clock.length > 5) 50.sp else 60.sp,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
            )
            if (sub != null) {
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** 25:00 / 1:05:09。残り時間は切り上げ（「00:00」になるのは終わったとき）、経過時間は切り捨て */
private fun clockText(millis: Long, roundUp: Boolean): String {
    val total = if (roundUp) (millis + 999) / 1000 else millis / 1000
    val h = total / 3600
    val m = total % 3600 / 60
    val sec = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

@Composable
private fun Controls(
    state: StudyTimerState?,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSkipBreak: () -> Unit,
    onFinish: () -> Unit,
) {
    val big = Modifier.height(56.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            state == null -> Button(onClick = onStart, modifier = big.width(220.dp)) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("スタート", style = MaterialTheme.typography.titleMedium)
            }
            state.completed -> Button(onClick = onFinish, modifier = big.width(220.dp)) {
                Text("記録する", style = MaterialTheme.typography.titleMedium)
            }
            else -> {
                when {
                    state.isRunning && state.phase == TimerPhase.BREAK -> FilledTonalButton(onClick = onSkipBreak, modifier = big) {
                        Icon(Icons.Filled.SkipNext, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("休憩をスキップ")
                    }
                    state.isRunning -> FilledTonalButton(onClick = onPause, modifier = big) {
                        Icon(Icons.Filled.Pause, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("一時停止")
                    }
                    else -> Button(onClick = onResume, modifier = big) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.isWaitingFocus && state.round > 0) "次の集中をはじめる" else "再開")
                    }
                }
                OutlinedButton(onClick = onFinish, modifier = big) {
                    Icon(Icons.Filled.Stop, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("終了")
                }
            }
        }
    }
}

@Composable
private fun IdleOptions(mode: TimerMode, config: TimerConfig, onCountdown: (Int) -> Unit, onEdit: () -> Unit) {
    when (mode) {
        TimerMode.COUNTDOWN -> FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            modifier = Modifier.fillMaxWidth(),
        ) {
            val presets = (listOf(10, 15, 25, 30, 45, 60, 90) + config.countdownMinutes).distinct().sorted()
            presets.forEach { m ->
                FilterChip(selected = config.countdownMinutes == m, onClick = { onCountdown(m) }, label = { Text("${m}分") })
            }
            AssistChip(onClick = onEdit, label = { Text("ほかの時間") })
        }
        TimerMode.POMODORO -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "集中 ${config.focusMinutes}分 → 休憩 ${config.shortBreakMinutes}分（${config.longBreakEvery}回ごとに ${config.longBreakMinutes}分）",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f, fill = false),
            )
            TextButton(onClick = onEdit) { Text("変更") }
        }
        TimerMode.STOPWATCH -> Text(
            "止めるまでの時間を記録します（最長12時間）",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ExactAlarmHint(onOpen: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AlarmOn, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(
                "画面を消していると、終わりのお知らせが少し遅れることがあります。記録される時間は正確です。",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpen) { Text("許可する") }
        }
    }
}

/** 今日の教科別の時間（タイマーで計測中の時間は「＋」で表示） */
@Composable
private fun TodaySubjects(s: StatsBundle, pendingMillis: Long, pendingGroupId: Long?) {
    val pendingSec = pendingMillis / 1000
    SectionCard(title = "今日の教科別") {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("合計", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(Format.duration(s.today.totalSeconds), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (pendingSec >= 60) {
                Text(" ＋${Format.minutesShort(pendingSec)}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        if (s.today.groups.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                "教科を作ると、ここに教科ごとの時間が表示されます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        s.today.groups.forEachIndexed { i, g ->
            if (i == 0) {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
            }
            val extra = if (g.groupId == pendingGroupId) pendingSec else 0L
            val shownSec = g.seconds + extra
            val ratio = (shownSec.toFloat() / g.goalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)
            val done = shownSec >= g.goalSeconds
            Column(
                Modifier
                    .padding(vertical = 8.dp)
                    .clearAndSetSemantics {
                        contentDescription = "${g.name}、${Format.duration(g.seconds)}" +
                            (if (extra >= 60) "、計測中 ${Format.duration(extra)}" else "") +
                            "、目標 ${Format.duration(g.goalSeconds.toLong())}"
                    },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GroupDot(g.colorKey)
                    Spacer(Modifier.width(8.dp))
                    Text(g.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        Format.minutesShort(g.seconds) + (if (extra >= 60) " ＋${Format.minutesShort(extra)}" else "") + " / ${g.goalSeconds / 60}分",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { ratio },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = GroupColors.of(g.colorKey),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                )
            }
        }
    }
}

@Composable
private fun MinuteStepper(label: String, value: Int, range: IntRange, step: Int, unit: String = "分", onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        IconButton(onClick = { onChange((value - step).coerceAtLeast(range.first)) }, enabled = value > range.first) {
            Icon(Icons.Outlined.Remove, contentDescription = "${label}を減らす")
        }
        Text("$value$unit", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(56.dp))
        IconButton(onClick = { onChange((value + step).coerceAtMost(range.last)) }, enabled = value < range.last) {
            Icon(Icons.Outlined.Add, contentDescription = "${label}を増やす")
        }
    }
}

@Composable
private fun TimerSettingsDialog(
    config: TimerConfig,
    keepScreenOn: Boolean,
    timerActive: Boolean,
    onDismiss: () -> Unit,
    onSave: (TimerConfig, Boolean) -> Unit,
) {
    var focus by remember { mutableIntStateOf(config.focusMinutes) }
    var short by remember { mutableIntStateOf(config.shortBreakMinutes) }
    var long by remember { mutableIntStateOf(config.longBreakMinutes) }
    var every by remember { mutableIntStateOf(config.longBreakEvery) }
    var countdown by remember { mutableIntStateOf(config.countdownMinutes) }
    var keep by remember { mutableStateOf(keepScreenOn) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("タイマーの設定") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("ポモドーロ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                MinuteStepper("集中", focus, 5..120, 5) { focus = it }
                MinuteStepper("休憩", short, 1..30, 1) { short = it }
                MinuteStepper("長い休憩", long, 5..60, 5) { long = it }
                MinuteStepper("長い休憩の間隔", every, 2..8, 1, unit = "回") { every = it }
                Spacer(Modifier.height(8.dp))
                Text("タイマー", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                MinuteStepper("時間", countdown, 5..180, 5) { countdown = it }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("動いている間は画面をつけたままにする", modifier = Modifier.weight(1f))
                    Switch(checked = keep, onCheckedChange = { keep = it })
                }
                if (timerActive) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "時間の変更は、次にタイマーを始めたときから反映されます。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(config.copy(focusMinutes = focus, shortBreakMinutes = short, longBreakMinutes = long, longBreakEvery = every, countdownMinutes = countdown), keep)
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

/** 終了：教科と学習内容を確認して記録する */
@Composable
private fun FinishDialog(
    state: StudyTimerState,
    now: Long,
    groups: List<StudyGroup>,
    canContinue: Boolean,
    onRecord: (memo: String?, groupId: Long?) -> Unit,
    onDiscard: () -> Unit,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val focusMillis = StudyTimer.finish(state, now).segments.let { StudyTimer.recordable(it) }.sumOf { it.durationMillis }
    val rawFocus = state.focusMillis(now)
    var memo by rememberSaveable { mutableStateOf("") }
    var groupId by rememberSaveable { mutableStateOf(state.groupId?.takeIf { id -> groups.any { it.id == id } }) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val tooShort = focusMillis == 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (tooShort) "タイマーを終了" else "おつかれさまでした！") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text("集中した時間", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Format.duration(rawFocus / 1000), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    if (state.mode == TimerMode.POMODORO && state.round > 0) {
                        Text("ポモドーロ ${state.round}回", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (tooShort) {
                    Text("1分未満のため記録されません。", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("記録する教科", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = groupId == null, onClick = { groupId = null }, label = { Text("なし") })
                        groups.forEach { g ->
                            FilterChip(
                                selected = groupId == g.id,
                                onClick = { groupId = g.id },
                                label = { Text(g.name) },
                                leadingIcon = { GroupDot(g.colorKey, 10.dp) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = memo,
                        onValueChange = { memo = it.take(100) },
                        label = { Text("学習内容（任意）") },
                        placeholder = { Text("例：問題集 p.20〜35") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { if (tooShort) onDiscard() else confirmDiscard = true }) {
                        Text(if (tooShort) "終了する" else "破棄", color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(Modifier.weight(1f))
                    if (canContinue) TextButton(onClick = onContinue) { Text("続ける") }
                }
            }
        },
        confirmButton = {
            if (!tooShort) {
                Button(onClick = { onRecord(memo, groupId) }, colors = ButtonDefaults.buttonColors()) { Text("記録する") }
            }
        },
    )

    if (confirmDiscard) {
        ConfirmDialog(
            title = "記録せずに終了しますか？",
            text = "このタイマーで計った ${Format.duration(rawFocus / 1000)} は記録されません。",
            confirmLabel = "破棄",
            destructive = true,
            onDismiss = { confirmDiscard = false },
            onConfirm = {
                confirmDiscard = false
                onDiscard()
            },
        )
    }
}
