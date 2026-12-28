package com.harugon.manalog.ui.forest

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.harugon.manalog.domain.logic.CheerBank
import com.harugon.manalog.domain.logic.CheerSituation
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.model.GrowthCelebration
import com.harugon.manalog.domain.model.GrowthState
import com.harugon.manalog.ui.mascot.Tomoshibi
import com.harugon.manalog.ui.mascot.drawSparkle
import com.harugon.manalog.ui.common.rememberHaptics
import com.harugon.manalog.ui.common.rememberReducedMotion
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** 演出の長さ（仕様 8.4：原則3秒以内） */
private const val DURATION_MS = 2600

/**
 * 成長演出（仕様 8.4）。
 * 1. ともしびが喜ぶ 2. 光の粒が広がる 3. 新しいレベルと称号 4. 新しい風景・アイテム。
 * 演出中のタップでスキップできる。複数レベルを通過したときは最終レベルと解放内容をまとめて表示する。
 * 既存ユーザーの初回は、過去の学習で育った姿をまとめて案内する。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GrowthCelebrationDialog(
    celebration: GrowthCelebration,
    growth: GrowthState,
    animate: Boolean,
    onDismiss: () -> Unit,
    onOpenForest: (() -> Unit)?,
) {
    val still = rememberReducedMotion() || !animate
    val progress = remember(celebration.rewardIds) { Animatable(if (still) 1f else 0f) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    LaunchedEffect(celebration.rewardIds) {
        haptics.celebrate(still)
        if (!still) progress.animateTo(1f, tween(DURATION_MS, easing = LinearEasing))
    }
    fun skip() { scope.launch { progress.snapTo(1f) } }

    val level = celebration.level ?: growth.level
    val heading = when {
        celebration.isIntroduction -> "ともしびの森へようこそ"
        celebration.level != null -> "レベルアップ！"
        else -> "新しい宝物"
    }
    val line = when {
        celebration.isIntroduction -> "これまでの学びで、ぼくはここまで大きくなったよ！"
        celebration.level != null -> CheerBank.pick(CheerSituation.LEVEL_UP, LocalDate.now())
        else -> CheerBank.pick(CheerSituation.TREASURE, LocalDate.now())
    }
    val a11y = buildString {
        append(heading).append("。")
        append("ともしび Lv.${level.level} ${level.title}。")
        (celebration.stage ?: growth.stage).let { append("森は${it.name}。") }
        if (celebration.newItems.isNotEmpty()) append("新しく解放：${celebration.newItems.joinToString("、") { it.name }}。")
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xCC0E1530))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    if (progress.value < 1f) skip()
                },
            contentAlignment = Alignment.Center,
        ) {
            // 光の粒と光の筋が広がる
            Canvas(Modifier.fillMaxSize()) {
                val p = progress.value
                val c = Offset(size.width / 2, size.height * 0.36f)
                val reach = size.minDimension * 0.55f
                val burst = (p / 0.6f).coerceIn(0f, 1f)
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xFFFFE7A4).copy(alpha = 0.55f), Color.Transparent), center = c, radius = reach * (0.4f + 0.6f * burst)),
                    radius = reach * (0.4f + 0.6f * burst), center = c,
                )
                repeat(12) { i ->
                    val ang = i / 12f * 6.283f + p * 1.2f
                    val end = c + Offset(cos(ang) * reach * burst, sin(ang) * reach * burst)
                    drawLine(Color(0xFFFFF1B0).copy(alpha = 0.3f * (1f - p * 0.6f)), c, end, strokeWidth = size.minDimension * 0.02f, cap = StrokeCap.Round)
                }
                val rnd = Random(celebration.rewardIds.hashCode())
                repeat(40) { i ->
                    val ang = rnd.nextFloat() * 6.283f
                    val dist = reach * (0.3f + rnd.nextFloat() * 0.9f) * burst
                    val pos = c + Offset(cos(ang) * dist, sin(ang) * dist + p * p * 40f)
                    val alpha = (1f - ((p - 0.5f) / 0.5f).coerceIn(0f, 1f) * 0.7f)
                    val col = listOf(Color(0xFFFFE45C), Color.White, Color(0xFFFFB0CF), Color(0xFF8FD8FF))[i % 4]
                    if (i % 3 == 0) drawSparkle(pos, size.minDimension * 0.018f, col.copy(alpha = alpha))
                    else drawCircle(col.copy(alpha = alpha), size.minDimension * 0.007f, pos)
                }
            }
            Column(
                Modifier
                    .widthIn(max = 460.dp)
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState())
                    .semantics(mergeDescendants = true) {
                        contentDescription = a11y
                        liveRegion = LiveRegionMode.Polite
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Tomoshibi(
                    mood = MascotMood.CELEBRATE,
                    celebrateKey = if (still) 0 else 1,
                    size = 168.dp,
                    level = level.level,
                    animate = !still,
                )
                Spacer(Modifier.height(8.dp))
                val textAlpha = ((progress.value - 0.25f) / 0.25f).coerceIn(0f, 1f)
                Column(Modifier.graphicsLayer { alpha = textAlpha }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(heading, style = MaterialTheme.typography.titleMedium, color = Color(0xFFFFE7A4), fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Lv.${level.level} ${level.title}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(line, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.9f), textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(16.dp))
                val cardAlpha = ((progress.value - 0.5f) / 0.3f).coerceIn(0f, 1f)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = cardAlpha; translationY = (1f - cardAlpha) * 40f },
                ) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val stage = celebration.stage ?: growth.stage
                        Text(
                            if (celebration.level != null || celebration.isIntroduction) "新しい景色「${stage.name}」" else "森に宝物が増えたよ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        if (celebration.isIntroduction) {
                            Text(
                                "これまでの学習時間から、ともしびと森を育てました。これからも普段どおり学ぶだけで育っていきます。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        if (celebration.newItems.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            val items = celebration.newItems.take(12)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items.forEach { item ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(min = 64.dp, max = 80.dp)) {
                                        ItemIcon(item.id, unlocked = true, modifier = Modifier.size(52.dp))
                                        Text(item.name, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2)
                                    }
                                }
                            }
                            if (celebration.newItems.size > items.size) {
                                Text("ほか${celebration.newItems.size - items.size}個", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = onDismiss) { Text("とじる") }
                            if (onOpenForest != null) Button(onClick = onOpenForest) { Text("森を見に行く") }
                        }
                    }
                }
                if (progress.value < 1f) {
                    Spacer(Modifier.height(8.dp))
                    Text("タップでスキップ", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.6f))
                }
            }
        }
    }
}
