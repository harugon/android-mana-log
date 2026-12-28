package com.harugon.manalog.ui.settings

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harugon.manalog.data.prefs.SettingsRepository.Rule
import com.harugon.manalog.domain.logic.MinuteWindow
import com.harugon.manalog.domain.logic.NotificationConfig
import com.harugon.manalog.domain.logic.NotificationPlanner
import com.harugon.manalog.domain.logic.ReminderRule
import com.harugon.manalog.domain.logic.StudyRhythm
import com.harugon.manalog.domain.logic.StudyRhythmAnalyzer
import com.harugon.manalog.domain.logic.ScreenTalk
import com.harugon.manalog.ui.MainViewModel
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.SectionHeader
import com.harugon.manalog.ui.common.TimeRangeSelector
import com.harugon.manalog.ui.common.tryStart
import com.harugon.manalog.ui.mascot.ScreenMascot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val system by vm.systemStatus.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val n: NotificationConfig = stats?.snapshot?.settings?.notification ?: return
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshPermissions() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("応援通知") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "戻る") } },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            stats?.let { ScreenMascot(ScreenTalk.Place.NOTIFICATIONS, it, Modifier.padding(horizontal = 16.dp)) }
            SwitchRow("応援通知を受け取る", null, n.enabled) { vm.setNotificationsEnabled(it) }
            if (n.enabled && !system.notificationGranted) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                ) {
                    val buttonColors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)
                    Column(Modifier.padding(16.dp)) {
                        Text("通知が許可されていません。学習の記録は通知なしでも続きます。")
                        TextButton(onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }, colors = buttonColors) { Text("通知を許可する") }
                        TextButton(onClick = {
                            context.tryStart(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            )
                        }, colors = buttonColors) { Text("システムの通知設定を開く") }
                    }
                }
            }

            HorizontalDivider(Modifier.padding(top = 8.dp))
            SectionHeader("学習セッション（Live Update）")
            val liveEnabled = stats?.snapshot?.settings?.liveUpdateEnabled ?: true
            SwitchRow(
                "学習中のライブ表示",
                "ホームから学習アプリを開くと、目標までの残り時間・今日の学習時間・連続日数をロック画面やステータスバーに表示します。目標を達成すると自動で終わります。",
                liveEnabled,
            ) { vm.setLiveUpdateEnabled(it) }
            if (liveEnabled && !system.promotedAllowed) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        "ステータスバーへのライブ表示がオフになっています。オフの場合は通常の通知として表示されます。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { context.tryStart(vm.promotionSettingsIntent()) }) { Text("ライブ表示を許可する") }
                }
            }

            HorizontalDivider(Modifier.padding(top = 8.dp))
            SectionHeader("学習リズム")
            stats?.let { s -> SmartTimingRow(s.rhythm, n, vm) }

            HorizontalDivider(Modifier.padding(top = 8.dp))
            SectionHeader("通知の種類と時間帯")
            RuleRow(
                "朝の学習促進",
                if (n.smartTiming) "まだ学習していない朝に（いつもの時間がわかると、そちらのお知らせに置き換えます）" else "まだ学習していない朝に",
                n.morning, n.enabled, Rule.MORNING, vm,
            )
            RuleRow("未学習", "夕方までに学習アプリを開いていないとき", n.notStarted, n.enabled, Rule.NOT_STARTED, vm)
            RuleRow("目標未達", "学習したが目標に届いていないとき", n.goalRemaining, n.enabled, Rule.GOAL_REMAINING, vm)
            RuleRow("継続維持", "連続記録があり、今日まだ未達のとき", n.streakKeep, n.enabled, Rule.STREAK_KEEP, vm)
            RuleRow("再開", "3日以上お休みが続いたとき", n.resume, n.enabled, Rule.RESUME, vm)
            SwitchRow("達成のお知らせ", "その日の目標を初めて達成したとき（最大1回/日）", n.achievementEnabled, n.enabled) {
                vm.setAchievementEnabled(it)
            }

            HorizontalDivider(Modifier.padding(top = 8.dp))
            SectionHeader("静音時間")
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("通知を送らない時間")
                    Text(
                        "この時間に達成した場合は通知せず、アプリ内で確認できます",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(Modifier.padding(horizontal = 8.dp)) {
                TimeRangeSelector("静音時間", n.quiet.startMinute, n.quiet.endMinute, enabled = n.enabled) { s, e ->
                    vm.setQuiet(MinuteWindow(s, e))
                }
            }

            HorizontalDivider(Modifier.padding(top = 8.dp))
            SectionHeader("回数")
            StepperRow("リマインダーの上限", "${n.maxRemindersPerDay}回/日", n.enabled,
                onMinus = { vm.setMaxReminders(n.maxRemindersPerDay - 1) },
                onPlus = { vm.setMaxReminders(n.maxRemindersPerDay + 1) })
            StepperRow("リマインダーの間隔", "${n.minReminderIntervalMinutes / 60}時間以上", n.enabled,
                onMinus = { vm.setReminderInterval(n.minReminderIntervalMinutes - 60) },
                onPlus = { vm.setReminderInterval(n.minReminderIntervalMinutes + 60) })
            Text(
                "まったく勉強しない日が${NotificationPlanner.IDLE_REDUCE_DAYS}日続くと1日1回、${NotificationPlanner.IDLE_PAUSE_DAYS}日続くと3日に1回に自動で控えます。連続記録が途切れそうな夜のお知らせは、前の通知から1時間空いていれば届きます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            SwitchRow(
                "連続記録中は朝の通知を省略",
                "夕方・夜の通知の枠を確保します",
                n.skipMorningWhenStreak,
                n.enabled,
            ) { vm.setSkipMorning(it) }

            Text(
                "通知は端末の省電力制御などにより遅れたり届かなかったりすることがあります。時間帯を過ぎた通知は送りません。計測できていないときは「学習していない」と決めつける通知は送りません。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** いつもの時間に知らせる（学習リズム）。割り出した時刻と、その根拠を表示する */
@Composable
private fun SmartTimingRow(rhythm: StudyRhythm, n: NotificationConfig, vm: MainViewModel) {
    val described = Format.rhythm(rhythm)
    val detail = when {
        described != null ->
            "${described}に勉強を始めることが多いようです。その少し前にお知らせし、それより前には「まだ学習していない」の通知を送りません。"
        rhythm.sampleDays >= StudyRhythmAnalyzer.MIN_DAYS_TOTAL ->
            "日によって勉強を始める時刻がばらついているため、いまは決まった時間帯でお知らせしています。"
        else ->
            "勉強した日が${StudyRhythmAnalyzer.MIN_DAYS_TOTAL}日ほどたまると、いつも勉強を始める時刻に合わせてお知らせします（いまは${rhythm.sampleDays}日分）。"
    }
    val quietNote = listOfNotNull(rhythm.weekdayStart, rhythm.weekendStart).any { n.quiet.contains(it) }
    SwitchRow("いつもの時間に知らせる", detail, n.smartTiming, n.enabled) { vm.setSmartTiming(it) }
    Text(
        buildString {
            if (quietNote) append("静音時間と重なる日は、決まった時間帯でお知らせします。")
            append("直近${StudyRhythmAnalyzer.LOOKBACK_DAYS / 7}週間の、この端末の学習記録（登録した学習アプリの利用時間・手動記録・タイマー）だけを使い、平日と休日を分けて求めます。")
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 4.dp),
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun RuleRow(title: String, subtitle: String, rule: ReminderRule, masterEnabled: Boolean, key: Rule, vm: MainViewModel) {
    SwitchRow(title, subtitle, rule.enabled, masterEnabled) { vm.setRuleEnabled(key, it) }
    Row(Modifier.padding(start = 8.dp, bottom = 4.dp)) {
        TimeRangeSelector(title, rule.window.startMinute, rule.window.endMinute, enabled = masterEnabled && rule.enabled) { s, e ->
            vm.setRuleWindow(key, MinuteWindow(s, e))
        }
    }
}

@Composable
private fun StepperRow(title: String, value: String, enabled: Boolean, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).semantics { stateDescription = value },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, modifier = Modifier.weight(1f))
        IconButton(onClick = onMinus, enabled = enabled) { Icon(Icons.Rounded.Remove, contentDescription = "$title を減らす") }
        Text(value)
        IconButton(onClick = onPlus, enabled = enabled) { Icon(Icons.Rounded.Add, contentDescription = "$title を増やす") }
    }
}
