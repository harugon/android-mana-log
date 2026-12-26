package com.harugon.manalog.ui.home

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.harugon.manalog.domain.logic.TodayStart
import com.harugon.manalog.domain.logic.TodayStart.Stage
import com.harugon.manalog.domain.logic.TodayStart.Way
import com.harugon.manalog.ui.common.AppIcon
import com.harugon.manalog.ui.common.SinkButton

/**
 * 「今日やること」：大きなボタンは1つだけ。もう一方の始め方と手動の記録は、下に小さく置く。
 * @param start null のときは大きなボタンを出さない（タイマーが動いているあいだ。いちばん上のタイマーのカードが次にやること）
 * @param subjectName タイマーで記録する教科（前回の教科。なければ null）
 */
@Composable
internal fun TodayStartSection(
    start: TodayStart?,
    subjectName: String?,
    appIcon: (String) -> Bitmap?,
    onOpenApp: (String) -> Unit,
    onQuickStart: (Int) -> Unit,
    onManual: () -> Unit,
) {
    fun go(way: Way) = when (way) {
        is Way.OpenApp -> onOpenApp(way.packageName)
        is Way.Timer -> onQuickStart(way.minutes)
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (start != null) {
            val way = start.primary
            SinkButton(
                onClick = { go(way) },
                title = primaryLabel(start.stage, way),
                supporting = when (way) {
                    is Way.OpenApp -> "学習時間は自動で記録されます"
                    is Way.Timer -> subjectName?.let { "${it}のタイマー" } ?: "タイマーで記録します"
                },
                modifier = Modifier.fillMaxWidth(),
                quiet = start.stage == Stage.EASY,
            ) {
                when (way) {
                    is Way.OpenApp -> AppIcon(way.packageName, appIcon, size = 36.dp)
                    is Way.Timer -> Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(32.dp))
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.Center) {
            start?.secondary?.let { way ->
                TextButton(onClick = { go(way) }) {
                    Text(
                        when (way) {
                            is Way.OpenApp -> "${short(way.name)}をひらく"
                            is Way.Timer -> "${way.minutes}分だけタイマー"
                        },
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            TextButton(onClick = onManual) {
                Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("手動で記録", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** 残りの多さを急かさず、いまの状態に合う言い方にする */
private fun primaryLabel(stage: Stage, way: Way): String = when (way) {
    is Way.OpenApp -> when (stage) {
        Stage.FIRST -> "${short(way.name)}ではじめる"
        Stage.MORE -> "${short(way.name)}でつづける"
        Stage.EASY -> "${short(way.name)}をひらく"
    }
    is Way.Timer -> when (stage) {
        Stage.FIRST -> "${way.minutes}分だけはじめる"
        Stage.MORE -> "もう${way.minutes}分だけ"
        Stage.EASY -> "${way.minutes}分だけ学ぶ"
    }
}

/** 長いアプリ名は途中で切り、「ではじめる」まで読めるようにする */
private fun short(name: String): String = if (name.length > 12) name.take(11).trimEnd() + "…" else name
