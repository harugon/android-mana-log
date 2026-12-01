package com.harugon.manalog.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.harugon.manalog.domain.logic.GettingStarted
import com.harugon.manalog.domain.logic.GettingStarted.Step
import com.harugon.manalog.ui.common.SectionCard
import com.harugon.manalog.ui.common.animateProgress

/**
 * 使い始めの「はじめの一歩」。上から順に、次にやることだけボタンとヒントを出す。
 * すべて終わったら「とじる」で消せる（途中でも右上の×で消せる）。
 */
@Composable
internal fun GettingStartedCard(
    progress: GettingStarted.Progress,
    onOpenApps: () -> Unit,
    onQuickStart: (Int) -> Unit,
    onOpenForest: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ratio by animateProgress(progress.ratio, label = "guide")
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "はじめの一歩",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    if (progress.allDone) "ぜんぶできたね！これで準備はばっちり。" else "${progress.total}つのうち ${progress.count}つできました",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, contentDescription = "はじめの一歩を閉じる") }
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            strokeCap = StrokeCap.Round,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            drawStopIndicator = {},
        )
        Spacer(Modifier.height(8.dp))
        val next = progress.next
        Step.entries.forEach { step ->
            val action: Pair<String, () -> Unit>? = when (step) {
                Step.REGISTER -> "登録する" to onOpenApps
                Step.FIRST_RECORD -> "5分だけ" to { onQuickStart(5) }
                Step.GOAL -> null
                Step.FOREST -> "のぞく" to onOpenForest
            }
            StepRow(step, done = step in progress.done, isNext = step == next, action = action)
        }
        if (progress.allDone) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("とじる") }
            }
        }
    }
}

@Composable
private fun StepRow(step: Step, done: Boolean, isNext: Boolean, action: Pair<String, () -> Unit>?) {
    val iconColor by animateColorAsState(
        if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        label = "stepIcon",
    )
    val clickable = !done && action != null
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .then(if (clickable) Modifier.clickable(onClickLabel = action!!.first) { action.second() } else Modifier)
            .padding(vertical = 6.dp, horizontal = 4.dp)
            .clearAndSetSemantics { contentDescription = "${step.title}、${if (done) "完了" else "まだ"}" + if (isNext) "。${step.hint}" else "" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (done) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                step.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (isNext) {
                Text(step.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (action != null) {
                    Spacer(Modifier.height(6.dp))
                    FilledTonalButton(onClick = action.second) { Text(action.first) }
                }
            }
        }
    }
}
