package com.harugon.manalog.ui.forest

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.harugon.manalog.domain.model.GrowthState
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.WavyProgressBar
import com.harugon.manalog.ui.common.animateProgress
import com.harugon.manalog.ui.theme.LocalAccentColors
import com.harugon.manalog.ui.theme.LocalStatusColors

/** ともしびのレベル・称号と、次のレベルまでの進み具合（ホーム） */
@Composable
internal fun GrowthProgress(growth: GrowthState, animate: Boolean, modifier: Modifier = Modifier) {
    val remaining = growth.next?.let { "次のLv.まで あと${Format.duration(growth.secondsToNext)}" } ?: "最大レベル！"
    val summary = "ともしび Lv.${growth.level.level} ${growth.level.title}。${growth.exp} EXP。$remaining。"
    val expProgress by animateProgress(growth.progress, label = "exp")
    Column(modifier.clearAndSetSemantics { contentDescription = summary }) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Lv.${growth.level.level}", style = MaterialTheme.typography.titleLargeEmphasized, color = LocalAccentColors.current.flameText)
            Spacer(Modifier.width(6.dp))
            Text(growth.level.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(4.dp))
        WavyProgressBar(progress = { expProgress }, color = LocalStatusColors.current.flame, animate = animate)
        Spacer(Modifier.height(4.dp))
        Text(remaining, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
