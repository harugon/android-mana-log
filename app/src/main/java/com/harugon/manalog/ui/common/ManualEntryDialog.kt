package com.harugon.manalog.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.harugon.manalog.domain.model.ManualSessionData
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * 手動記録の追加・修正（日付、開始時刻、時間、学習内容（任意））。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualEntryDialog(
    zone: ZoneId,
    now: Long,
    initialDate: LocalDate,
    existing: ManualSessionData?,
    groups: List<com.harugon.manalog.domain.model.StudyGroup> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (start: Long, end: Long, memo: String?, groupId: Long?) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val initStart = existing?.let { Instant.ofEpochMilli(it.start).atZone(zone) }
    val nowZoned = Instant.ofEpochMilli(now).atZone(zone)
    var date by rememberSaveable { mutableStateOf(initStart?.toLocalDate() ?: initialDate) }
    var startMinute by rememberSaveable {
        mutableIntStateOf(
            initStart?.let { it.hour * 60 + it.minute }
                ?: if (initialDate == nowZoned.toLocalDate()) ((nowZoned.hour * 60 + nowZoned.minute) - 15).coerceAtLeast(0) else 20 * 60
        )
    }
    var durationText by rememberSaveable {
        mutableStateOf(existing?.let { ((it.end - it.start) / 60_000).toString() } ?: "15")
    }
    var memo by rememberSaveable { mutableStateOf(existing?.memo.orEmpty()) }
    var groupId by rememberSaveable { mutableStateOf(existing?.groupId?.takeIf { id -> groups.any { it.id == id } }) }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val duration = durationText.toIntOrNull()
    val start = date.atStartOfDay(zone).plusMinutes(startMinute.toLong()).toInstant().toEpochMilli()
    val end = duration?.let { start + it * 60_000L }
    val error = when {
        duration == null || duration !in 1..MAX_MINUTES -> "時間は1〜${MAX_MINUTES}分で入力してください"
        end != null && end > now + 60_000 -> "まだ来ていない時間は記録できません"
        memo.length > 100 -> "学習内容は100文字以内で入力してください"
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "手動で記録" else "記録を編集") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { showDate = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
                        Text(" ${Format.dateShort(date)}")
                    }
                    OutlinedButton(onClick = { showTime = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Schedule, contentDescription = null)
                        Text(" ${Format.minuteOfDay(startMinute)}")
                    }
                }
                OutlinedTextField(
                    value = durationText,
                    onValueChange = { v -> durationText = v.filter { it.isDigit() }.take(3) },
                    label = { Text("学習時間（分）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = memo,
                    onValueChange = { memo = it },
                    label = { Text("学習内容（任意）") },
                    placeholder = { Text("例：単語帳 50語") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (groups.isNotEmpty()) {
                    Text("学習グループ", style = MaterialTheme.typography.labelLarge)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        androidx.compose.material3.FilterChip(selected = groupId == null, onClick = { groupId = null }, label = { Text("なし") })
                        groups.forEach { g ->
                            androidx.compose.material3.FilterChip(
                                selected = groupId == g.id,
                                onClick = { groupId = g.id },
                                label = { Text(g.name) },
                                leadingIcon = { com.harugon.manalog.ui.groups.GroupDot(g.colorKey, 10.dp) },
                            )
                        }
                    }
                }
                if (error != null) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("この記録を削除", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (error == null && end != null) onSave(start, end, memo, groupId) }, enabled = error == null) {
                Text("保存")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )

    if (showDate) {
        val today = nowZoned.toLocalDate()
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(today)
            },
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("キャンセル") } },
        ) { DatePicker(state = pickerState) }
    }
    if (showTime) {
        TimePickerDialog("開始時刻", startMinute, { showTime = false }) {
            startMinute = it
            showTime = false
        }
    }
    if (confirmDelete && onDelete != null) {
        ConfirmDialog(
            title = "記録を削除しますか？",
            text = "この手動記録を削除します。該当日の集計と連続記録は再計算されます。",
            confirmLabel = "削除",
            destructive = true,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
        )
    }
}

private const val MAX_MINUTES = 720
