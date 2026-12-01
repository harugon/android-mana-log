package com.harugon.manalog.ui.forest

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.model.GrowthState
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.SectionCard
import com.harugon.manalog.ui.common.animateProgress
import com.harugon.manalog.ui.mascot.MascotCard
import com.harugon.manalog.ui.theme.LocalStatusColors

/**
 * ホームの育成カード（仕様 8.1）。既存のともしびと吹き出しに、レベル・進捗・森の簡易プレビューを加える。
 * 学習開始ボタンや日次目標の視認性を損なわないよう、折りたたむと1行の進捗だけになる。
 */
@Composable
fun GrowthCard(
    growth: GrowthState,
    scene: ForestScene,
    message: String,
    mood: MascotMood,
    aiGenerated: Boolean,
    celebrateKey: Int,
    collapsed: Boolean,
    animate: Boolean,
    onTapMascot: () -> Unit,
    onToggleCollapsed: () -> Unit,
    onOpenForest: () -> Unit,
) {
    SectionCard {
        MascotCard(
            message = message,
            mood = mood,
            aiGenerated = aiGenerated,
            celebrateKey = celebrateKey,
            onTap = onTapMascot,
            level = growth.level.level,
            animate = animate,
        )
        Spacer(Modifier.height(12.dp))
        val remaining = growth.next?.let { "次のLv.まで あと${Format.duration(growth.secondsToNext)}" } ?: "最大レベル！"
        val summary = "ともしび Lv.${growth.level.level} ${growth.level.title}。${growth.exp} EXP。$remaining。"
        val expProgress by animateProgress(growth.progress, label = "exp")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = summary }) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("Lv.${growth.level.level}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = LocalStatusColors.current.flame)
                    Spacer(Modifier.width(6.dp))
                    Text(growth.level.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { expProgress },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = LocalStatusColors.current.flame,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                )
                Spacer(Modifier.height(4.dp))
                Row {
                    Text("${"%,d".format(growth.exp)} EXP", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    Text(remaining, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = onToggleCollapsed) {
                Icon(
                    if (collapsed) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess,
                    contentDescription = if (collapsed) "学習の森のプレビューを開く" else "学習の森のプレビューを折りたたむ",
                )
            }
        }
        AnimatedVisibility(visible = !collapsed, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column {
                Spacer(Modifier.height(12.dp))
                // 幅が広い端末でも横に間延びしないよう、高さは幅に合わせて 120〜200dp にする
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val previewHeight = (maxWidth / 2.6f).coerceIn(120.dp, 200.dp)
                    ForestView(
                        scene = scene,
                        level = growth.level.level,
                        mood = mood,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(previewHeight)
                            .clickable(onClickLabel = "学習の森を開く", onClick = onOpenForest),
                        animate = animate,
                        description = "学習の森「${growth.stage.name}」のプレビュー",
                    )
                }
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(onClick = onOpenForest, modifier = Modifier.fillMaxWidth()) {
                    Text("森を見に行く")
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null)
                }
            }
        }
    }
}
