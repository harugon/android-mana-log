package com.harugon.manalog.ui.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.harugon.manalog.R
import com.harugon.manalog.domain.model.GroupDayStats
import com.harugon.manalog.domain.model.StudyGroup
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.animateProgress

/**
 * 教科（学習グループ）ごとの今日の進み具合（ホーム・勉強タイマーで共通）。
 * @param pendingSeconds タイマーで計測中の時間（まだ記録していない分）。1分以上なら「＋」で表示する
 * @param streak 連続達成日数（0なら表示しない）
 */
@Composable
fun GoalProgressRow(
    group: GroupDayStats,
    modifier: Modifier = Modifier,
    pendingSeconds: Long = 0,
    streak: Int = 0,
) {
    val pending = pendingSeconds.takeIf { it >= 60 } ?: 0L
    val shown = group.seconds + pending
    val done = shown >= group.goalSeconds
    val ratio by animateProgress(shown.toFloat() / group.goalSeconds.coerceAtLeast(1), label = "group")
    val label = buildString {
        append("${group.name}、${Format.duration(group.seconds)}")
        if (pending > 0) append("、計測中 ${Format.duration(pending)}")
        append("、目標 ${Format.duration(group.goalSeconds.toLong())}")
        append(if (done) "、達成" else "、あと${Format.duration((group.goalSeconds - shown).coerceAtLeast(0))}")
        if (streak > 0) append("、${streak}日連続")
    }
    val amount = when {
        done && pending == 0L -> "達成！"
        else -> Format.minutesShort(group.seconds) + (if (pending > 0) " ＋${Format.minutesShort(pending)}" else "") + " / ${group.goalSeconds / 60}分"
    }
    Column(modifier.padding(vertical = 6.dp).clearAndSetSemantics { contentDescription = label }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GroupDot(group.colorKey)
            Spacer(Modifier.width(8.dp))
            Text(group.name, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (streak > 0) {
                Icon(painterResource(R.drawable.ic_flame), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(2.dp))
                Text("${streak}日", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                amount,
                style = MaterialTheme.typography.labelLarge,
                color = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = GroupColors.of(group.colorKey),
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
            drawStopIndicator = {},
        )
    }
}

/**
 * 教科（学習グループ）を1つ選ぶチップ（勉強タイマー・タイマーの記録・手動記録で共通）。
 * 先頭は「なし」。[trailing] には「教科を追加」などを並べられる。
 */
@Composable
fun SubjectChips(
    groups: List<StudyGroup>,
    selected: Long?,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text("なし") })
        groups.forEach { g ->
            FilterChip(
                selected = selected == g.id,
                onClick = { onSelect(g.id) },
                label = { Text(g.name) },
                leadingIcon = { GroupDot(g.colorKey, 10.dp) },
            )
        }
        trailing()
    }
}
