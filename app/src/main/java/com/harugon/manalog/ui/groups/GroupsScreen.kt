package com.harugon.manalog.ui.groups

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harugon.manalog.domain.model.AchievementMode
import com.harugon.manalog.domain.model.StudyGroup
import com.harugon.manalog.domain.logic.ScreenTalk
import com.harugon.manalog.ui.MainViewModel
import com.harugon.manalog.ui.common.AppIcon
import com.harugon.manalog.ui.common.ConfirmDialog
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.SectionHeader
import com.harugon.manalog.ui.mascot.ScreenMascot
import com.harugon.manalog.ui.settings.GoalPicker

/** 学習グループの色。白いカードの上でも、暗いカードの上でも見分けられる明るさにそろえる */
object GroupColors {
    val keys = listOf("green", "orange", "blue", "purple", "pink", "teal")

    fun of(key: String): Color = when (key) {
        "orange" -> Color(0xFFD97A33)
        "blue" -> Color(0xFF5488CC)
        "purple" -> Color(0xFF8F75C6)
        "pink" -> Color(0xFFD66D88)
        "teal" -> Color(0xFF3F9695)
        else -> Color(0xFF479166)
    }

    fun label(key: String): String = when (key) {
        "orange" -> "オレンジ"
        "blue" -> "青"
        "purple" -> "紫"
        "pink" -> "ピンク"
        "teal" -> "青緑"
        else -> "緑"
    }
}

@Composable
fun GroupDot(colorKey: String, size: androidx.compose.ui.unit.Dp = 12.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(GroupColors.of(colorKey)))
}

/** 学習グループの一覧と達成条件 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupsScreen(vm: MainViewModel, onBack: () -> Unit, onEdit: (Long?) -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val s = stats ?: return
    val groups = s.snapshot.groups
    val mode = s.snapshot.settings.achievementMode
    val today = s.today

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("学習グループ") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "戻る") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            ScreenMascot(ScreenTalk.Place.GROUPS, s, Modifier.padding(horizontal = 16.dp))
            Text(
                "教科や分野ごとにグループを作り、1日の目標を決められます。例：「英語」＝Duolingo・AnkiDroid で10分、「数学」＝勉強タイマーで30分。グループ内のどのアプリで学習しても合計され、勉強タイマー・手動記録の教科としても使えます。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )

            SectionHeader("グループ")
            if (groups.isEmpty()) {
                Text(
                    "まだグループがありません。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            groups.forEach { g ->
                val gs = today.groups.firstOrNull { it.groupId == g.id }
                val appNames = g.packages.map { s.appName(it) }.sorted()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onEdit(g.id) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GroupDot(g.colorKey, 16.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(g.name, fontWeight = FontWeight.Medium)
                        Text(
                            "目標 ${(gs?.goalSeconds ?: currentGoal(g)) / 60}分・" +
                                (if (appNames.isEmpty()) "アプリなし（タイマー・手動記録）" else appNames.joinToString("、")),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (gs != null) {
                        Text("今日 ${Format.minutesShort(gs.seconds)}", style = MaterialTheme.typography.labelMedium)
                        if (gs.achieved) {
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Rounded.Check, contentDescription = "達成", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                }
            }
            OutlinedButton(onClick = { onEdit(null) }, modifier = Modifier.padding(16.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("グループを追加")
            }

            HorizontalDivider()
            SectionHeader("1日の達成条件")
            ModeOption(
                selected = mode == AchievementMode.TOTAL,
                title = "合計時間で達成（標準）",
                body = "登録したすべてのアプリと手動記録の合計が、1日の目標（${s.today.goalSeconds / 60}分）に届けば達成。グループの目標は進み具合の目安になります。",
            ) { vm.setAchievementMode(AchievementMode.TOTAL) }
            ModeOption(
                selected = mode == AchievementMode.ALL_GROUPS,
                title = "すべてのグループの目標で達成",
                body = "すべてのグループがそれぞれの目標に届いた日を達成とします。連続記録・カレンダー・通知もこの条件で判定します。",
                enabled = groups.isNotEmpty(),
            ) { vm.setAchievementMode(AchievementMode.ALL_GROUPS) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun currentGoal(g: StudyGroup): Int = g.goals.maxByOrNull { it.effectiveDate }?.goalSeconds ?: 600

@Composable
private fun ModeOption(selected: Boolean, title: String, body: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 学習グループの作成・編集 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupEditScreen(vm: MainViewModel, groupId: Long?, onBack: () -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val s = stats ?: return
    val existing = groupId?.let { id -> s.snapshot.groups.firstOrNull { it.id == id } }
    val nextGoal = existing?.goals?.maxByOrNull { it.effectiveDate }?.goalSeconds
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var colorKey by rememberSaveable { mutableStateOf(existing?.colorKey ?: GroupColors.keys[s.snapshot.groups.size % GroupColors.keys.size]) }
    var goal by rememberSaveable { mutableIntStateOf((nextGoal ?: 600) / 60) }
    var selected by rememberSaveable { mutableStateOf(existing?.packages?.toList().orEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val owners = s.snapshot.groups.flatMap { g -> g.packages.map { it to g } }.toMap()
    val nameError = name.isBlank() || name.length > 12

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "グループを追加" else "グループを編集") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "戻る") } },
            )
        },
        bottomBar = {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (existing != null) {
                    TextButton(onClick = { confirmDelete = true }) { Text("削除", color = MaterialTheme.colorScheme.error) }
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        vm.saveGroup(existing?.id, name, colorKey, goal, selected.toSet())
                        onBack()
                    },
                    enabled = !nameError,
                ) { Text("保存") }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(20) },
                label = { Text("グループ名") },
                placeholder = { Text("例：英語、数学") },
                singleLine = true,
                isError = name.length > 12,
                supportingText = { Text("12文字まで") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )

            SectionHeader("色")
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GroupColors.keys.forEach { key ->
                    val isSel = key == colorKey
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(GroupColors.of(key))
                            .then(if (isSel) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                            .selectable(selected = isSel, role = Role.RadioButton) { colorKey = key }
                            .semantics { contentDescription = GroupColors.label(key) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSel) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White)
                    }
                }
            }

            SectionHeader("1日の目標")
            Column(Modifier.padding(horizontal = 16.dp)) {
                GoalPicker(
                    goal,
                    onChange = { goal = it },
                    note = if (existing != null) "目標の変更は明日から適用されます。" else null,
                )
            }

            SectionHeader("アプリ")
            val apps = s.enabledApps
            if (apps.isEmpty()) {
                Text(
                    "学習アプリが登録されていません。アプリを入れなくても、勉強タイマーや手動記録の教科として使えます。",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            apps.forEach { app ->
                val checked = app.packageName in selected
                val owner = owners[app.packageName]?.takeIf { it.id != existing?.id }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Checkbox) {
                            selected = if (checked) selected - app.packageName else selected + app.packageName
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(app.packageName, vm::appIcon, size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(app.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (owner != null) {
                            Text(
                                if (checked) "「${owner.name}」から移動します" else "「${owner.name}」に所属",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Checkbox(checked = checked, onCheckedChange = null)
                }
            }
            Text(
                "アプリは1つのグループにだけ入れられます（入れなくてもかまいません）。勉強タイマー・手動記録は、記録するときにグループを選べます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }

    if (confirmDelete && existing != null) {
        ConfirmDialog(
            title = "「${existing.name}」を削除しますか？",
            text = "グループの設定を削除します。学習の記録は残り、このグループを指定した手動記録は「グループなし」になります。",
            confirmLabel = "削除",
            destructive = true,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                vm.deleteGroup(existing.id)
                onBack()
            },
        )
    }
}
