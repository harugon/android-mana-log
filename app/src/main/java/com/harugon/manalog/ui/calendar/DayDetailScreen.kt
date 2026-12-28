package com.harugon.manalog.ui.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harugon.manalog.domain.logic.SessionQuality
import com.harugon.manalog.domain.model.DayStatus
import com.harugon.manalog.domain.model.ManualSessionData
import com.harugon.manalog.ui.MainViewModel
import com.harugon.manalog.ui.common.AppIcon
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.ManualEntryDialog
import com.harugon.manalog.ui.common.SectionCard
import com.harugon.manalog.ui.mascot.DayMascot
import java.time.LocalDate

private sealed interface TimelineItem {
    val start: Long
    val end: Long

    data class Auto(val pkg: String, override val start: Long, override val end: Long, val quality: SessionQuality) : TimelineItem
    data class Manual(val data: ManualSessionData) : TimelineItem {
        override val start get() = data.start
        override val end get() = data.end
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayDetailScreen(vm: MainViewModel, date: LocalDate, onBack: () -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val s = stats ?: return
    val day = s.calc.day(date)
    var editing by remember { mutableStateOf<ManualSessionData?>(null) }
    var adding by remember { mutableStateOf(false) }

    val dayStart = s.calc.dayStart(date)
    val dayEnd = s.calc.dayStart(date.plusDays(1))
    val items: List<TimelineItem> = (
        s.snapshot.usage.filter { it.end > dayStart && it.start < dayEnd }
            .map { TimelineItem.Auto(it.packageName, it.start, it.end, it.quality) } +
            s.snapshot.manual.filter { it.end > dayStart && it.start < dayEnd }.map { TimelineItem.Manual(it) }
        ).sortedBy { it.start }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Format.dateLong(date)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "戻る") }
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DayMascot(day.status, learned = day.totalSeconds > 0, s)
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AssistChip(onClick = {}, label = { Text(Format.statusLabel(day.status)) })
                    if (day.hasProvisional) {
                        Spacer(Modifier.width(8.dp))
                        Text("暫定値を含む", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (day.status != DayStatus.FUTURE && day.status != DayStatus.BEFORE_START) {
                    Text(Format.duration(day.totalSeconds), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
                Text("目標 ${Format.duration(day.goalSeconds.toLong())}", style = MaterialTheme.typography.bodyMedium)
                val note = when (day.status) {
                    DayStatus.UNMEASURED -> "この日は計測できなかった時間があります。学習していた場合は手動で記録してください。"
                    DayStatus.BEFORE_START -> "利用開始前の日です。"
                    DayStatus.FUTURE -> "まだ来ていない日です。"
                    else -> if (!day.measured && date == s.calc.today) "今日は一部の時間を計測できていません。" else null
                }
                if (note != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (day.groups.isNotEmpty() && day.status != DayStatus.FUTURE && day.status != DayStatus.BEFORE_START) {
                SectionCard(title = "学習グループ") {
                    day.groups.forEach { g ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {},
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            com.harugon.manalog.ui.groups.GroupDot(g.colorKey)
                            Spacer(Modifier.width(10.dp))
                            Text(g.name, modifier = Modifier.weight(1f))
                            Text("${Format.duration(g.seconds)} / ${g.goalSeconds / 60}分")
                            if (g.achieved) {
                                Spacer(Modifier.width(6.dp))
                                Text("達成", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            if (day.apps.isNotEmpty()) {
                SectionCard(title = "アプリ別") {
                    day.apps.forEach { a ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(a.packageName, vm::appIcon, size = 32.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.appName(a.packageName))
                                Text("${a.sessionCount}回", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(Format.duration(a.seconds))
                        }
                    }
                    if (day.manualSeconds > 0) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Text("手動記録・タイマー", modifier = Modifier.weight(1f))
                            Text(Format.duration(day.manualSeconds))
                        }
                    }
                    Text(
                        "同時に使った時間や手動記録との重なりは合計で二重に数えないため、内訳の合計と一致しない場合があります。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SectionCard(title = "記録") {
                if (items.isEmpty()) {
                    Text("記録はありません", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items.forEachIndexed { i, item ->
                    if (i > 0) HorizontalDivider()
                    TimelineRow(item, s.zone, appName = s::appName, onEdit = { editing = it })
                }
                if (date <= s.calc.today) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { adding = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("手動記録を追加")
                    }
                }
            }

            if (date >= s.calc.today && s.calc.setupDate != null) {
                SectionCard(title = "休息日") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("この日を休息日にする")
                            Text(
                                "休息日は連続記録を維持しますが、達成日数には加算されません。過去の日は変更できません。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = day.isRestDay, onCheckedChange = { vm.setRestDay(date, it) })
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (adding || editing != null) {
        val existing = editing
        ManualEntryDialog(
            zone = s.zone,
            now = System.currentTimeMillis(),
            initialDate = date,
            existing = existing,
            onDismiss = { adding = false; editing = null },
            groups = s.snapshot.groups,
                onSave = { start, end, memo, groupId ->
                vm.saveManual(existing?.id, start, end, memo, groupId)
                adding = false
                editing = null
            },
            onDelete = existing?.let { e -> { vm.deleteManual(e.id); editing = null } },
        )
    }
}

@Composable
private fun TimelineRow(
    item: TimelineItem,
    zone: java.time.ZoneId,
    appName: (String) -> String,
    onEdit: (ManualSessionData) -> Unit,
) {
    val range = "${Format.time(item.start, zone)}〜${Format.time(item.end, zone)}"
    val dur = Format.duration((item.end - item.start) / 1000)
    when (item) {
        is TimelineItem.Auto -> {
            val suffix = when (item.quality) {
                SessionQuality.OPEN -> "（計測中・暫定）"
                SessionQuality.CUT -> "（終了時刻を推定できず打ち切り）"
                SessionQuality.CLOSED -> ""
            }
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
                Text(appName(item.pkg), fontWeight = FontWeight.Medium)
                Text("$range  $dur$suffix", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        is TimelineItem.Manual -> {
            val kind = if (item.data.fromTimer) "勉強タイマー" else "手動記録"
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = "編集") { onEdit(item.data) }
                    .padding(vertical = 8.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "$kind $range $dur ${item.data.memo.orEmpty()}" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(kind + (item.data.memo?.let { "：$it" } ?: ""), fontWeight = FontWeight.Medium)
                    Text("$range  $dur", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Rounded.Edit, contentDescription = null)
            }
        }
    }
}
