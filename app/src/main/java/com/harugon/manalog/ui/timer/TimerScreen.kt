package com.harugon.manalog.ui.timer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlarmOn
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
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
import com.harugon.manalog.domain.logic.MascotHabit
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.logic.MascotTouch
import com.harugon.manalog.domain.logic.StudyTimer
import com.harugon.manalog.domain.logic.StudyTimerState
import com.harugon.manalog.domain.logic.TimerCheer
import com.harugon.manalog.domain.logic.TimerConfig
import com.harugon.manalog.domain.logic.TimerMode
import com.harugon.manalog.domain.logic.TimerPhase
import com.harugon.manalog.domain.model.StudyGroup
import com.harugon.manalog.ui.MainViewModel
import com.harugon.manalog.ui.StatsBundle
import com.harugon.manalog.ui.common.ConfirmDialog
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.ProgressRing
import com.harugon.manalog.ui.common.ScreenLoading
import com.harugon.manalog.ui.common.SectionCard
import com.harugon.manalog.ui.common.rememberHaptics
import com.harugon.manalog.ui.common.rememberNow
import com.harugon.manalog.ui.common.tryStart
import com.harugon.manalog.ui.groups.GoalProgressRow
import com.harugon.manalog.ui.groups.GroupColors
import com.harugon.manalog.ui.groups.GroupDot
import com.harugon.manalog.ui.groups.SubjectChips
import com.harugon.manalog.ui.mascot.MascotCard
import com.harugon.manalog.ui.mascot.Tomoshibi
import com.harugon.manalog.ui.mascot.mascotSemantics
import com.harugon.manalog.ui.mascot.rememberMascotChat
import com.harugon.manalog.ui.mascot.rememberTomoshibiController
import com.harugon.manalog.ui.mascot.tomoshibiTouch
import com.harugon.manalog.ui.theme.LocalStatusColors

/** 休憩中の色 */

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
        ScreenLoading()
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
    val haptics = rememberHaptics()

    // 動いている間だけ細かく時計を進める
    val now by rememberNow(intervalMillis = 250, active = active?.isRunning == true)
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
        ?: LocalStatusColors.current.achieved

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("勉強タイマー", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { showSettings = true }) { Icon(Icons.Rounded.Tune, contentDescription = "タイマーの設定") }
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
                onStart = {
                    haptics.confirm()
                    vm.startTimer(mode, groupId)
                },
                onPause = {
                    haptics.toggle(on = false)
                    vm.pauseTimer()
                },
                onResume = {
                    haptics.toggle(on = true)
                    vm.resumeTimer()
                },
                onSkipBreak = {
                    haptics.tap()
                    vm.skipBreak()
                },
                onFinish = {
                    haptics.tap()
                    resumeAfterFinish = display?.isRunning == true
                    if (display?.isRunning == true) vm.pauseTimer()
                    finishing = true
                },
            )

            TimerCompanion(
                state = display,
                idleMode = mode,
                focusMinutes = display?.let { (it.phaseElapsed(now) / 60_000).toInt() } ?: 0,
                level = s.growth.level.level,
                animate = s.snapshot.settings.growth.animation,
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
            level = s.growth.level.level,
            animate = s.snapshot.settings.growth.animation,
            onRecord = { memo, gid ->
                haptics.confirm()
                finishing = false
                vm.finishTimer(memo, record = true, groupId = gid)
            },
            onDiscard = {
                haptics.reject()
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
    ModeItem(TimerMode.POMODORO, "ポモドーロ", Icons.Rounded.Autorenew, "集中と休憩をくり返す"),
    ModeItem(TimerMode.COUNTDOWN, "タイマー", Icons.Rounded.HourglassBottom, "決めた時間で終わる"),
    ModeItem(TimerMode.STOPWATCH, "ストップウォッチ", Icons.Rounded.Timer, "止めるまで計る"),
)

/**
 * 計り方の選択。Material 3 Expressive の「つながったボタングループ」で、
 * 選んでいるものは丸く、押した瞬間は角が締まって、触れた手ごたえが形でも伝わる。
 */
@Composable
private fun ModeSelector(selected: TimerMode, onSelect: (TimerMode) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        modeItems.forEachIndexed { index, item ->
            val isSel = item.mode == selected
            ToggleButton(
                checked = isSel,
                onCheckedChange = { onSelect(item.mode) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 64.dp)
                    .semantics { contentDescription = "${item.label}、${item.description}" },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    modeItems.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                // 選んでいないモードは白い面にして、選んだものだけに色を付ける
                colors = FilledTonalToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                elevation = null,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(item.icon, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.height(2.dp))
                    Text(
                        item.label,
                        style = if (isSel) MaterialTheme.typography.labelMediumEmphasized else MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SubjectSelector(groups: List<StudyGroup>, selected: Long?, onSelect: (Long?) -> Unit, onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text("教科", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(4.dp))
        SubjectChips(groups = groups, selected = selected, onSelect = onSelect) {
            AssistChip(
                onClick = onAdd,
                label = { Text("教科を追加") },
                leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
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
    val ringColor by animateColorAsState(
        when {
            inBreak -> MaterialTheme.colorScheme.tertiary
            state != null && !state.isRunning && !state.isWaitingFocus -> MaterialTheme.colorScheme.outline
            else -> accent
        },
        label = "ringColor",
    )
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
    val clock = Format.clock(shown, roundUp = target != null)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(264.dp)
            .clearAndSetSemantics { contentDescription = "$label ${Format.duration(shown / 1000)}" + (sub?.let { "、$it" } ?: "") },
    ) {
        // 時計は細かく進むので、次の更新までの間をつなぐ短い動きにする
        ProgressRing(
            progress = progress,
            color = ringColor,
            modifier = Modifier.fillMaxSize().padding(8.dp),
            strokeWidth = 14.dp,
            animationSpec = tween(300, easing = LinearEasing),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = if (inBreak) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                clock,
                fontSize = if (clock.length > 5) 50.sp else 60.sp,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.displayLargeEmphasized.copy(fontFeatureSettings = "tnum"),
            )
            if (sub != null) {
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * 開始・一時停止・終了のボタン。Material 3 Expressive の大きめのボタンで、押すと角が締まる。
 */
@Composable
private fun Controls(
    state: StudyTimerState?,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSkipBreak: () -> Unit,
    onFinish: () -> Unit,
) {
    val height = ButtonDefaults.MediumContainerHeight
    val big = Modifier.heightIn(min = height)
    val shapes = ButtonDefaults.shapesFor(height)
    val padding = ButtonDefaults.contentPaddingFor(height)
    val textStyle = ButtonDefaults.textStyleFor(height)
    val iconSize = Modifier.size(ButtonDefaults.iconSizeFor(height))
    val iconGap = Modifier.width(ButtonDefaults.iconSpacingFor(height))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            state == null -> Button(onClick = onStart, modifier = big.width(220.dp), shapes = shapes, contentPadding = padding) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = iconSize)
                Spacer(iconGap)
                Text("スタート", style = textStyle)
            }
            state.completed -> Button(onClick = onFinish, modifier = big.width(220.dp), shapes = shapes, contentPadding = padding) {
                Text("記録する", style = textStyle)
            }
            else -> {
                when {
                    state.isRunning && state.phase == TimerPhase.BREAK ->
                        FilledTonalButton(onClick = onSkipBreak, modifier = big, shapes = shapes, contentPadding = padding) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = iconSize)
                            Spacer(iconGap)
                            Text("休憩をスキップ", style = textStyle)
                        }
                    state.isRunning -> FilledTonalButton(onClick = onPause, modifier = big, shapes = shapes, contentPadding = padding) {
                        Icon(Icons.Rounded.Pause, contentDescription = null, modifier = iconSize)
                        Spacer(iconGap)
                        Text("一時停止", style = textStyle)
                    }
                    else -> Button(onClick = onResume, modifier = big, shapes = shapes, contentPadding = padding) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = iconSize)
                        Spacer(iconGap)
                        Text(if (state.isWaitingFocus && state.round > 0) "次の集中をはじめる" else "再開", style = textStyle)
                    }
                }
                OutlinedButton(onClick = onFinish, modifier = big, shapes = shapes, contentPadding = padding) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = iconSize)
                    Spacer(iconGap)
                    Text("終了", style = textStyle)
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
            Icon(Icons.Rounded.AlarmOn, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(
                "画面を消していると、終わりのお知らせが少し遅れることがあります。記録される時間は正確です。",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpen, colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)) { Text("許可する") }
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
                Spacer(Modifier.height(4.dp))
            }
            GoalProgressRow(g, pendingSeconds = if (g.groupId == pendingGroupId) pendingSec else 0L)
        }
    }
}

/** 勉強タイマーの相棒のともしび。タイマーの状態に合わせて声をかける（タップで別のひとこと） */
@Composable
private fun TimerCompanion(state: StudyTimerState?, idleMode: TimerMode, focusMinutes: Int, level: Int, animate: Boolean) {
    var taps by rememberSaveable { mutableIntStateOf(0) }
    val scene = TimerCheer.scene(state)
    MascotCard(
        message = TimerCheer.line(scene, state?.mode ?: idleMode, seed = taps + (state?.round ?: 0)),
        mood = TimerCheer.mood(scene),
        aiGenerated = false,
        celebrateKey = 0,
        onTap = { taps++ },
        level = level,
        animate = animate,
        size = 128.dp,
        // 集中しているあいだは、隣で静かに本を読んだりノートを取ったりする（跳ねたり、話しかけたりはしない）
        calm = scene == TimerCheer.Scene.FOCUS,
        habit = TimerCheer.habit(scene, focusMinutes),
    )
}

/** 終わったときのともしび：跳んで喜んだあと、手を上げてハイタッチを待つ */
@Composable
private fun FinishMascot(cheerful: Boolean, level: Int, animate: Boolean) {
    val mood = if (cheerful) MascotMood.CELEBRATE else MascotMood.IDLE
    val controller = rememberTomoshibiController(mood, level)
    val chat = rememberMascotChat(controller, mood, animate, onTap = {})
    val line = chat.reaction ?: if (cheerful) TimerCheer.HIGH_FIVE_INVITE else TimerCheer.SHORT_REST
    Column(Modifier.mascotSemantics(line, tapLabel = "ハイタッチする", chat), horizontalAlignment = Alignment.CenterHorizontally) {
        Tomoshibi(
            mood = mood,
            celebrateKey = if (cheerful) 1 else 0,
            modifier = Modifier.tomoshibiTouch(controller, lively = !chat.still, onTap = chat::tap, onTouch = chat::touch),
            size = 120.dp,
            level = level,
            animate = animate,
            habit = if (cheerful) MascotHabit.OFFER else null,
            onLand = { chat.touch(MascotTouch.LAND) },
            controller = controller,
        )
        Text(line, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MinuteStepper(label: String, value: Int, range: IntRange, step: Int, unit: String = "分", onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        IconButton(onClick = { onChange((value - step).coerceAtLeast(range.first)) }, enabled = value > range.first) {
            Icon(Icons.Rounded.Remove, contentDescription = "${label}を減らす")
        }
        Text("$value$unit", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(56.dp))
        IconButton(onClick = { onChange((value + step).coerceAtMost(range.last)) }, enabled = value < range.last) {
            Icon(Icons.Rounded.Add, contentDescription = "${label}を増やす")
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
    level: Int,
    animate: Boolean,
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
        icon = {
            FinishMascot(cheerful = !tooShort, level = level, animate = animate)
        },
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
                    SubjectChips(groups = groups, selected = groupId, onSelect = { groupId = it })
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
