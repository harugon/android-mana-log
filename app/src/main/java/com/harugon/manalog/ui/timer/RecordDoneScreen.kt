package com.harugon.manalog.ui.timer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harugon.manalog.R
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.logic.RecapCheer
import com.harugon.manalog.domain.logic.StudyRecap
import com.harugon.manalog.domain.model.DayStats
import com.harugon.manalog.ui.MainViewModel
import com.harugon.manalog.ui.common.DayBadge
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.WavyProgressBar
import com.harugon.manalog.haptics.HapticScore
import com.harugon.manalog.ui.common.rememberHaptics
import com.harugon.manalog.ui.common.rememberReducedMotion
import com.harugon.manalog.ui.mascot.ConfettiOverlay
import com.harugon.manalog.ui.mascot.PhraseLineBreak
import com.harugon.manalog.ui.mascot.Tomoshibi
import com.harugon.manalog.ui.mascot.TomoshibiAppearsHere
import com.harugon.manalog.ui.theme.LocalAccentColors
import com.harugon.manalog.ui.theme.LocalStatusColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 演出の時間割（ミリ秒）。ともしびが跳ぶ → 分数 → カード → バーが伸びる → 今週の並びに今日が入る → 連続日数。
 * 一度に全部を動かさず、見てほしい順に1つずつ動かす。
 */
private object Beat {
    val HEADLINE = 180f..620f
    val COUNT = 260f..960f
    val LINE = 640f..920f
    val CARD = 820f..1220f
    val BAR = 1160f..1820f
    val STAMP = 1840f..2220f
    val STREAK = 2060f..2440f
    const val END = 2500f
}

/** 勉強タイマーで記録した直後の「できた！」画面 */
@Composable
fun RecordDoneScreen(vm: MainViewModel, onClose: () -> Unit) {
    val current by vm.recap.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    // 閉じる途中も中身を消さない
    var shown by remember { mutableStateOf(current) }
    current?.let { shown = it }
    LaunchedEffect(current == null) { if (current == null) onClose() }
    BackHandler(enabled = current != null) { vm.consumeRecap() }
    shown?.let { RecordDoneContent(it, animate = stats?.snapshot?.settings?.growth?.animation ?: true, onClose = vm::consumeRecap) }
}

@Composable
internal fun RecordDoneContent(recap: StudyRecap, animate: Boolean, onClose: () -> Unit) {
    // 画面を回転したときは、演出を繰り返さない
    var played by rememberSaveable { mutableStateOf(false) }
    TomoshibiAppearsHere()
    val still = rememberReducedMotion() || !animate || remember { played }
    val clock = remember { Animatable(if (still) Beat.END else 0f) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    LaunchedEffect(Unit) {
        if (played) return@LaunchedEffect
        played = true
        haptics.play(if (still) HapticScore.SHORT else HapticScore.RECORD)
        if (!still) clock.animateTo(Beat.END, tween(Beat.END.toInt(), easing = LinearEasing))
    }
    LaunchedEffect(Unit) {
        // 今日のマスが押される瞬間に、手ごたえを添える。この記録で目標に届いたら、いちばん豪華に
        if (still) return@LaunchedEffect
        snapshotFlow { clock.value >= Beat.STAMP.start + 120f }.first { it }
        haptics.play(if (recap.outcome == StudyRecap.Outcome.GOAL) HapticScore.GOAL else HapticScore.STAMP)
    }

    val scroll = rememberScrollState()
    LaunchedEffect(Unit) {
        // 横向きや大きな文字で収まらないときは、動くところ（カード）が見えるまで送る
        if (still) return@LaunchedEffect
        snapshotFlow { clock.value >= Beat.CARD.endInclusive }.first { it }
        scroll.animateScrollTo(scroll.maxValue, tween(480))
    }

    val scheme = MaterialTheme.colorScheme
    val scene = SceneColors(LocalAccentColors.current.glowSky, scheme.background, scheme.primaryContainer, LocalStatusColors.current.achieved)
    // 丘の高さ（ともしびの足もと）。スクロールしても足もとについてくる
    var sceneTop by remember { mutableFloatStateOf(0f) }
    var ground by remember { mutableFloatStateOf(0f) }
    var glowRadius by remember { mutableFloatStateOf(0f) }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { sceneTop = it.positionInWindow().y }
            .drawBehind { drawScene(scene, ground - sceneTop, glowRadius, swell(clock.value, 0f..700f)) }
            // 待たずに先へ進みたい人は、どこかをタップすると最後まで進む
            .pointerInput(Unit) { detectTapGestures { scope.launch { clock.snapTo(Beat.END) } } },
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val viewport = maxHeight
                // 小さい画面では、今週の並びまで1画面に収まるようにともしびを小さくする
                val mascot = (viewport - 350.dp).coerceIn(96.dp, 212.dp)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(scroll)
                        .heightIn(min = viewport)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // 跳んだときに切れないよう、頭の上をあけておく
                    Spacer(Modifier.height(mascot * 0.16f))
                    Tomoshibi(
                        mood = if (recap.outcome == StudyRecap.Outcome.STEP) MascotMood.CHEER else MascotMood.CELEBRATE,
                        celebrateKey = if (still) 0 else 1,
                        size = mascot,
                        level = recap.level,
                        animate = animate,
                        modifier = Modifier.onGloballyPositioned {
                            ground = it.positionInWindow().y + it.size.height * 0.84f
                            glowRadius = it.size.height * 0.95f
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    Headline(recap) { clock.value }
                    Spacer(Modifier.height(20.dp))
                    RecapCard(recap, animate = !still) { clock.value }
                    Spacer(Modifier.height(8.dp))
                }
            }
            val height = ButtonDefaults.MediumContainerHeight
            Button(
                onClick = onClose,
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).heightIn(min = height),
                shapes = ButtonDefaults.shapesFor(height),
                contentPadding = ButtonDefaults.contentPaddingFor(height),
            ) {
                Text("とじる", style = ButtonDefaults.textStyleFor(height))
            }
        }
        ConfettiOverlay(trigger = if (still) 0 else 1)
    }
}

/** 「12分できた！」と、ともしびのひとこと */
@Composable
private fun Headline(recap: StudyRecap, clock: () -> Float) {
    val minutes by remember(recap) {
        derivedStateOf { lerp(1f, (recap.recordedSeconds / 60).toFloat(), FastOutSlowInEasing.transform(progress(clock(), Beat.COUNT))).toInt() }
    }
    val total = Format.duration(recap.recordedSeconds / 60 * 60)
    val line = RecapCheer.line(recap)
    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    Column(
        Modifier.clearAndSetSemantics {
            contentDescription = listOfNotNull(recap.subjectName, "${total}できた！", line).joinToString("、")
            heading()
            liveRegion = LiveRegionMode.Polite
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.graphicsLayer {
                val p = pop(clock(), Beat.HEADLINE)
                scaleX = lerp(0.7f, 1f, p)
                scaleY = scaleX
                alpha = progress(clock(), Beat.HEADLINE.start..Beat.HEADLINE.start + 160f)
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (recap.subjectName != null) {
                Text(recap.subjectName, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1)
            }
            Text(
                "${Format.duration(minutes * 60L)}できた！",
                // 文字を大きくしている人には、折り返さずに読める大きさで
                style = if (LocalDensity.current.fontScale > 1.25f) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = ink,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            line,
            style = MaterialTheme.typography.bodyLarge.copy(lineBreak = PhraseLineBreak),
            color = ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.graphicsLayer { alpha = progress(clock(), Beat.LINE) },
        )
    }
}

/** 今日の時間・今週の並び・連続日数。記録する前の状態から、いま変わったところだけが動く */
@Composable
private fun RecapCard(recap: StudyRecap, animate: Boolean, clock: () -> Float) {
    val colors = LocalStatusColors.current
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = scheme.surfaceContainerLow,
        contentColor = scheme.onSurface,
        modifier = Modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .graphicsLayer {
                val p = swell(clock(), Beat.CARD)
                alpha = progress(clock(), Beat.CARD.start..Beat.CARD.start + 180f)
                translationY = (1f - p) * 48.dp.toPx()
            },
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val goal = if (recap.allGroupsMode) "すべてのグループの目標" else "目標 ${Format.duration(recap.after.goalSeconds.toLong())}"
            val todayText = "今日 ${Format.duration(recap.after.totalSeconds / 60 * 60)}"
            Column(Modifier.clearAndSetSemantics { contentDescription = "$todayText、$goal" }) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(todayText, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(goal, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(8.dp))
                val done by remember(recap) { derivedStateOf { recap.after.achieved && clock() >= Beat.BAR.endInclusive - 120f || recap.before.achieved } }
                val barColor by animateColorAsState(if (done) colors.achieved else colors.flame, label = "bar")
                WavyProgressBar(
                    progress = { lerp(recap.progressBefore, recap.progressAfter, FastOutSlowInEasing.transform(progress(clock(), Beat.BAR))) },
                    color = barColor,
                    thickness = 12.dp,
                    animate = animate,
                )
            }
            Spacer(Modifier.height(20.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val cell = minOf(38.dp, (maxWidth - 18.dp) / 7)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    recap.week.forEach { d -> WeekCell(recap, d, cell, clock) }
                }
            }
            Spacer(Modifier.height(16.dp))
            StreakLine(recap, clock)
        }
    }
}

@Composable
private fun WeekCell(recap: StudyRecap, d: DayStats, size: Dp, clock: () -> Float) {
    val isToday = d.date == recap.today
    val label = "${Format.dateShort(d.date)} ${Format.statusLabel(d.status)} ${Format.duration(d.totalSeconds)}"
    val spark = LocalStatusColors.current.flame
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clearAndSetSemantics { contentDescription = label },
    ) {
        Text(
            Format.dayOfWeekShort(d.date.dayOfWeek),
            style = MaterialTheme.typography.labelSmall,
            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
        )
        Spacer(Modifier.height(4.dp))
        if (!isToday) {
            DayBadge(d, isToday = false, size = size)
        } else {
            // 記録する前のマスの上から、いまの状態がぽんと押される
            Box(
                Modifier.drawBehind { if (recap.outcome == StudyRecap.Outcome.GOAL) drawBurst(progress(clock(), Beat.STAMP.start + 140f..Beat.END), spark) },
                contentAlignment = Alignment.Center,
            ) {
                DayBadge(recap.before, isToday = true, size = size, modifier = Modifier.graphicsLayer { alpha = if (clock() < Beat.STAMP.start + 140f) 1f else 0f })
                DayBadge(
                    d, isToday = true, size = size,
                    modifier = Modifier.graphicsLayer {
                        val p = pop(clock(), Beat.STAMP)
                        scaleX = lerp(1.9f, 1f, p)
                        scaleY = scaleX
                        rotationZ = lerp(-18f, 0f, p)
                        alpha = progress(clock(), Beat.STAMP.start..Beat.STAMP.start + 120f)
                    },
                )
            }
        }
    }
}

@Composable
private fun StreakLine(recap: StudyRecap, clock: () -> Float) {
    if (recap.outcome == StudyRecap.Outcome.STEP) {
        // 残りは分に切り上げる（「あと3分20秒」より「あと4分」のほうが、次の約束にしやすい）
        val left = Format.duration((recap.after.remainingSeconds + 59) / 60 * 60)
        val next = if (recap.streak > 0) "${recap.streak + 1}日連続" else "今日の目標"
        Text(
            "あと${left}で、$next",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        return
    }
    val days by remember(recap) { derivedStateOf { if (clock() < Beat.STREAK.start) recap.streakBefore else recap.streak } }
    Row(
        Modifier
            .graphicsLayer {
                if (recap.streakBefore == 0) alpha = progress(clock(), Beat.STREAK.start..Beat.STREAK.start + 120f)
                if (recap.streakBefore != recap.streak && clock() >= Beat.STREAK.start) {
                    scaleX = lerp(0.72f, 1f, pop(clock(), Beat.STREAK))
                    scaleY = scaleX
                }
            }
            .clearAndSetSemantics { contentDescription = "${recap.streak}日連続達成" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Image(painterResource(R.drawable.ic_flame), contentDescription = null, modifier = Modifier.size(26.dp))
        Text(if (days <= 1) "連続1日目" else "${days}日連続", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

private class SceneColors(val sky: Color, val horizon: Color, val hill: Color, val farHill: Color)

/** 灯りに照らされた空と、ともしびが立つ丘。丘の線は1本ずつの3次ベジェで描く */
private fun DrawScope.drawScene(c: SceneColors, ground: Float, glow: Float, rise: Float) {
    drawRect(Brush.verticalGradient(listOf(c.sky, c.horizon), endY = ground.coerceAtLeast(1f) * 1.25f))
    if (glow <= 0f) return // まだ位置が決まっていない
    val w = size.width
    val center = Offset(w / 2, ground - glow * 0.42f)
    val r = (glow * lerp(0.5f, 1f, rise)).coerceAtLeast(1f)
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.5f * c.glowAlpha), Color.Transparent), center, r), r, center)
    val drop = (1f - rise) * 40.dp.toPx()
    val far = Path().apply {
        val y = ground - 26.dp.toPx() + drop * 1.4f
        moveTo(0f, y + 34.dp.toPx())
        cubicTo(w * 0.26f, y + 34.dp.toPx(), w * 0.58f, y - 34.dp.toPx(), w, y - 22.dp.toPx())
        lineTo(w, size.height); lineTo(0f, size.height); close()
    }
    drawPath(far, c.farHill, alpha = 0.55f)
    val near = Path().apply {
        val y = ground + drop
        moveTo(0f, y + 14.dp.toPx())
        cubicTo(w * 0.3f, y - 14.dp.toPx(), w * 0.62f, y - 8.dp.toPx(), w, y + 30.dp.toPx())
        lineTo(w, size.height); lineTo(0f, size.height); close()
    }
    drawPath(near, c.hill)
}

/** 暗い配色では、灯りの丸をひかえめにする */
private val SceneColors.glowAlpha: Float get() = if (horizon.red < 0.5f) 0.18f else 1f

/** 今日のマスが入った瞬間に、まわりへ短い光の線が飛ぶ */
private fun DrawScope.drawBurst(p: Float, color: Color) {
    if (p <= 0f || p >= 1f) return
    val c = Offset(size.width / 2, size.height / 2)
    val out = 1f - (1f - p) * (1f - p)
    repeat(8) { i ->
        val a = (i + 0.5f) / 8 * 2 * PI.toFloat()
        val dir = Offset(cos(a), sin(a))
        val far = size.minDimension * lerp(0.55f, 0.92f, out)
        val near = size.minDimension * lerp(0.5f, 0.9f, p * p)
        drawLine(color.copy(alpha = 1f - p * p), c + dir * near, c + dir * far, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
    }
}

private fun lerp(from: Float, to: Float, t: Float): Float = from + (to - from) * t

/** 時間割の区間を 0〜1 にする */
private fun progress(t: Float, beat: ClosedFloatingPointRange<Float>): Float =
    ((t - beat.start) / (beat.endInclusive - beat.start)).coerceIn(0f, 1f)

/** ゆっくり止まる動き（入ってくるもの） */
private fun swell(t: Float, beat: ClosedFloatingPointRange<Float>): Float =
    (1f - progress(t, beat)).let { 1f - it * it * it }

/** 少し行きすぎて戻る動き（ぽんと出るもの） */
private fun pop(t: Float, beat: ClosedFloatingPointRange<Float>): Float {
    val q = progress(t, beat) - 1f
    return 1f + 2.70158f * q * q * q + 1.70158f * q * q
}
