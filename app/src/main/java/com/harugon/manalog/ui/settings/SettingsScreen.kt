package com.harugon.manalog.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harugon.manalog.BuildConfigInfo
import com.harugon.manalog.data.ai.ErrorCodes
import com.harugon.manalog.data.repository.ManaLogRepository
import com.harugon.manalog.domain.logic.GoalAdvice
import com.harugon.manalog.domain.model.CoverageStatus
import com.harugon.manalog.domain.usecase.CheerService
import com.harugon.manalog.domain.logic.ScreenTalk
import com.harugon.manalog.ui.MainViewModel
import com.harugon.manalog.ui.common.ClickableRow
import com.harugon.manalog.ui.common.ConfirmDialog
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.SectionHeader
import com.harugon.manalog.ui.common.tryStart
import com.harugon.manalog.ui.mascot.ScreenMascot
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onOpenApps: () -> Unit, onOpenNotifications: () -> Unit, onOpenGroups: () -> Unit = {}) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val system by vm.systemStatus.collectAsStateWithLifecycle()
    val syncing by vm.syncing.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val s = stats ?: return
    var goalDialog by remember { mutableStateOf(false) }
    var confirmHistory by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsv(uri)
    }

    Scaffold(topBar = { TopAppBar(title = { Text("設定") }) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            ScreenMascot(ScreenTalk.Place.SETTINGS, s, Modifier.padding(horizontal = 16.dp))
            SectionHeader("学習")
            NavRow("登録アプリ", "${s.enabledApps.size}件のアプリを計測中", onClick = onOpenApps)
            NavRow(
                "学習グループ",
                if (s.snapshot.groups.isEmpty()) "アプリをまとめてグループごとに目標を決める" else
                    "${s.snapshot.groups.size}グループ・" + if (s.snapshot.settings.achievementMode == com.harugon.manalog.domain.model.AchievementMode.ALL_GROUPS) "すべてのグループで達成" else "合計時間で達成",
                onClick = onOpenGroups,
            )
            val pending = s.pendingGoalMinutes
            NavRow(
                "1日の目標",
                "${s.today.goalSeconds / 60}分" + (pending?.let { "（明日から${it}分）" } ?: ""),
            ) { goalDialog = true }
            val deviceZone = ZoneId.systemDefault()
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("学習タイムゾーン")
                Text(s.zone.id, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (deviceZone.id != s.zone.id) {
                    Text(
                        "端末のタイムゾーン（${deviceZone.id}）と異なります。日付の区切りは学習タイムゾーンで計算します。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { vm.setZoneToDevice() }) { Text("端末のタイムゾーンに合わせる") }
                }
            }

            var iconDialog by remember { mutableStateOf(false) }
            val currentIcon = vm.currentIcon()
            ClickableRow(onClick = { iconDialog = true }) {
                AppIconPreview(currentIcon, size = 40.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("アプリアイコン")
                    Text(
                        "「${currentIcon.label}」・実績バッジで新しいアイコンが解放されます",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
            }
            if (iconDialog) {
                AppIconDialog(
                    current = currentIcon,
                    longestStreak = s.streak.longest,
                    onDismiss = { iconDialog = false },
                    onSelect = {
                        vm.selectIcon(it)
                        iconDialog = false
                    },
                )
            }

            HorizontalDivider()
            SectionHeader("通知")
            val n = s.snapshot.settings.notification
            NavRow(
                "応援通知",
                when {
                    !n.enabled -> "オフ"
                    !system.notificationGranted -> "オン（通知が許可されていません）"
                    else -> "オン・静音 ${Format.minuteOfDay(n.quiet.startMinute)}〜${Format.minuteOfDay(n.quiet.endMinute)}"
                },
                onClick = onOpenNotifications,
            )

            HorizontalDivider()
            SectionHeader("応援キャラクター")
            val aiState by vm.aiCheerState.collectAsStateWithLifecycle()
            val aiEnabled = s.snapshot.settings.aiCheerEnabled
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("AIでひとことを作る（Gemini Nano）")
                    Text(
                        "対応端末では、端末内のAI（Gemini Nano）がその日の状況に合わせて「ともしび」のひとことを作ります。" +
                            "処理はすべて端末内で行われ、学習記録が外部に送られることはありません。非対応の端末ではあらかじめ用意したひとことを使います。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                androidx.compose.material3.Switch(checked = aiEnabled, onCheckedChange = { vm.setAiCheerEnabled(it) })
            }
            if (aiEnabled) {
                val aiError by vm.aiCheerError.collectAsStateWithLifecycle()
                val aiDetails by vm.aiCheerDetails.collectAsStateWithLifecycle()
                AiCheerStatus(aiState, aiError, aiDetails, onRetry = { vm.refreshCheer(force = true) })
            }

            HorizontalDivider()
            SectionHeader("ともしびと学習の森")
            val gp = s.snapshot.settings.growth
            GrowthSwitch("ホームに育成カードを表示", "オフにしても学習記録と成長は続きます", gp.homeVisible) { vm.setGrowthHomeVisible(it) }
            GrowthSwitch("ともしびからの誘い", "今日まだ勉強していないとき、ホームで「少しだけ一緒に」と誘います。断った日はもう誘いません", s.snapshot.settings.offersEnabled) { vm.setOffersEnabled(it) }
            GrowthSwitch("成長アニメーション", "ともしびや森の動き、レベルアップの演出", gp.animation) { vm.setGrowthAnimation(it) }
            GrowthSwitch("森の時間帯演出", "朝・昼・夕方・夜で森の景色が変わります", gp.timeOfDay) { vm.setForestTimeOfDay(it) }
            GrowthSwitch("季節演出", "春の桜・夏のひまわり・秋の紅葉・冬の雪", gp.season) { vm.setForestSeason(it) }

            HorizontalDivider()
            SectionHeader("計測状態")
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusLine("使用状況へのアクセス", if (system.usageGranted) "許可済み" else "未許可")
                StatusLine(
                    "状態",
                    when (system.coverageStatus) {
                        CoverageStatus.OK -> "正常に記録中"
                        CoverageStatus.NO_PERMISSION -> "権限がないため未計測"
                        CoverageStatus.NO_APPS -> "対象アプリ未登録"
                        CoverageStatus.ERROR -> "取得エラー（自動で再試行）"
                        CoverageStatus.NEVER -> "まだ取得していません"
                    },
                )
                StatusLine("最終取得", system.collection?.lastSuccessAt?.let { Format.dateTime(it, s.zone) } ?: "—")
                Text(
                    "バックグラウンドでは約15分ごとに取得を試みます。端末の省電力設定により遅れることがあります。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row {
                    if (!system.usageGranted) {
                        TextButton(onClick = { context.tryStart(vm.usageSettingsIntent()) }) { Text("アクセスを許可") }
                    }
                    TextButton(onClick = { vm.sync() }, enabled = !syncing) { Text(if (syncing) "更新中…" else "今すぐ更新") }
                }
            }

            HorizontalDivider()
            SectionHeader("データ")
            NavRow("CSVに書き出す", "学習履歴を選んだ場所に保存します") {
                exportLauncher.launch("tomoshibilog_${LocalDate.now()}.csv")
            }
            NavRow("学習履歴を削除", "自動・手動の記録をすべて削除します", destructive = true) { confirmHistory = true }
            NavRow("全データを初期化", "設定を含むすべてのデータを削除し、初期設定に戻ります", destructive = true) { confirmReset = true }

            HorizontalDivider()
            // 自動アップデート（配信コントローラーの URL を渡したビルドだけ）
            com.harugon.updater.Updater.getOrNull()?.let { UpdateSection(it) }

            SectionHeader("このアプリについて")
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ともしびログ ${BuildConfigInfo.versionName(context)}", fontWeight = FontWeight.Medium)
                Text(
                    "ともしびログは、選んだ学習アプリの利用時間をAndroidの使用状況から記録します。利用時間は学習の目安であり、教材の内容・正答率・集中度は取得しません。\n\n" +
                        "記録したデータはこの端末の中だけに保存され、外部に送信されません。端末のバックアップや機種変更時の移行の対象外です。\n\n" +
                        "インターネットとの通信は、自動アップデートで更新の配信サーバーとやり取りするときだけに使います。ほかの宛先とは通信できないようにしてあります。\n\n" +
                        "本アプリは個人利用を目的とした独立した開発プロジェクトであり、旧名称「まなログ」と同名の学習サービスとは一切関係ありません。\n\n" +
                        "書体：M PLUS Rounded 1c（SIL Open Font License 1.1）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (goalDialog) {
        GoalDialog(
            initial = s.pendingGoalMinutes ?: (s.today.goalSeconds / 60),
            note = "変更は明日から適用されます。今日までの目標と記録はそのまま保持されます。",
            onDismiss = { goalDialog = false },
            onConfirm = {
                vm.setGoal(it)
                goalDialog = false
            },
        )
    }
    if (confirmHistory) {
        ConfirmDialog(
            title = "学習履歴を削除しますか？",
            text = "自動計測・手動記録・通知の履歴をすべて削除し、今から記録をやり直します。登録アプリと目標は残ります。" +
                "ともしびのレベルと学習の森、集めたアイテムも初期状態に戻ります。この操作は取り消せません。",
            confirmLabel = "削除する",
            destructive = true,
            onDismiss = { confirmHistory = false },
            onConfirm = {
                confirmHistory = false
                vm.deleteHistory()
            },
        )
    }
    if (confirmReset) {
        ConfirmDialog(
            title = "全データを初期化しますか？",
            text = "記録・設定・通知をすべて削除し、バックグラウンド処理を停止して初期設定に戻ります。この操作は取り消せません。",
            confirmLabel = "初期化する",
            destructive = true,
            onDismiss = { confirmReset = false },
            onConfirm = {
                confirmReset = false
                vm.resetAll { }
            },
        )
    }
}

@Composable
private fun GrowthSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun NavRow(title: String, subtitle: String?, destructive: Boolean = false, onClick: () -> Unit) {
    ClickableRow(onClick = onClick) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
    }
}

@Composable
private fun StatusLine(label: String, value: String) {
    // 値が長いときは、名前を縮めずに値のほうを折り返す
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
    }
}

/** 端末内 AI の状態。使えないときは、理由・詳しい情報（写して送れる）・調べ直すボタンを出す */
@Composable
internal fun AiCheerStatus(state: CheerService.AiState, error: Int?, details: String?, onRetry: () -> Unit) {
    val context = LocalContext.current
    val problem = state in CheerService.PROBLEM_STATES
    Column(Modifier.padding(horizontal = 16.dp)) {
        StatusLine(
            "状態",
            when (state) {
                CheerService.AiState.OFF, CheerService.AiState.CHECKING -> "確認中…"
                CheerService.AiState.UNSUPPORTED -> "この端末では利用できません"
                CheerService.AiState.UNAVAILABLE -> "まだ使えません"
                CheerService.AiState.CHECK_FAILED -> "確認できませんでした"
                CheerService.AiState.DOWNLOADING -> "AIモデルを準備中"
                CheerService.AiState.READY -> "利用できます"
                CheerService.AiState.GENERATING -> "ひとことを作成中…"
                CheerService.AiState.ACTIVE -> "今日のひとことを作成済み"
                CheerService.AiState.FAILED -> "作成できませんでした（用意したひとことを使用中）"
            },
        )
        val reason = ErrorCodes.describe(error)
        if (reason != null && (problem || state == CheerService.AiState.DOWNLOADING)) {
            Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (problem && details != null) {
            Spacer(Modifier.height(8.dp))
            SelectionContainer {
                Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                problem -> TextButton(onClick = onRetry) { Text("もう一度調べる") }
                state == CheerService.AiState.READY || state == CheerService.AiState.ACTIVE ->
                    TextButton(onClick = onRetry) { Text("今日のひとことを作り直す") }
            }
            if (problem && details != null) {
                TextButton(onClick = {
                    // コピーしたことは Android が画面に出す
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText("ともしびログ AIの状態", "${reason.orEmpty()}\n$details"))
                }) { Text("詳しい情報をコピー") }
            }
        }
    }
}

/** 1日の目標（1〜180分） */
@Composable
fun GoalDialog(initial: Int, note: String?, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var value by remember { mutableIntStateOf(initial.coerceIn(ManaLogRepository.MIN_GOAL_MIN, ManaLogRepository.MAX_GOAL_MIN)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("1日の目標") },
        text = { GoalPicker(value, onChange = { value = it }, note = note) },
        confirmButton = { TextButton(onClick = { onConfirm(value) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

@Composable
fun GoalPicker(value: Int, onChange: (Int) -> Unit, note: String? = null) {
    val min = ManaLogRepository.MIN_GOAL_MIN
    val max = ManaLogRepository.MAX_GOAL_MIN
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onChange((value - 1).coerceAtLeast(min)) }) { Icon(Icons.Rounded.Remove, contentDescription = "1分減らす") }
            Text(
                "${value}分",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(140.dp).semantics { contentDescription = "目標 ${value}分" },
            )
            IconButton(onClick = { onChange((value + 1).coerceAtMost(max)) }) { Icon(Icons.Rounded.Add, contentDescription = "1分増やす") }
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt().coerceIn(min, max)) },
            valueRange = min.toFloat()..max.toFloat(),
        )
        Row(Modifier.fillMaxWidth()) {
            Text("${min}分", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
            Text("${max}分", style = MaterialTheme.typography.labelSmall)
        }
        // よく使う時間はタップで選べる
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            modifier = Modifier.fillMaxWidth(),
        ) {
            GoalAdvice.PRESETS.filter { it in min..max }.forEach { m ->
                FilterChip(
                    selected = value == m,
                    onClick = { onChange(m) },
                    label = { Text("${m}分") },
                )
            }
        }
        if (note != null) {
            Spacer(Modifier.height(8.dp))
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun AppIconPreview(variant: com.harugon.manalog.launcher.AppIconVariant, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Box(
        modifier
            .size(size)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(size * 0.23f))
            .background(androidx.compose.ui.res.colorResource(variant.background)),
        contentAlignment = Alignment.Center,
    ) {
        // 108dp中72dpが可視領域のため1.5倍で描画してはみ出しを切り取る
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(variant.foreground),
            contentDescription = null,
            modifier = Modifier.requiredSize(size * 1.5f),
        )
    }
}

@Composable
private fun AppIconDialog(
    current: com.harugon.manalog.launcher.AppIconVariant,
    longestStreak: Int,
    onDismiss: () -> Unit,
    onSelect: (com.harugon.manalog.launcher.AppIconVariant) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("アプリアイコン") },
        text = {
            Column {
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    com.harugon.manalog.launcher.AppIconVariant.entries.forEach { v ->
                        val unlocked = v.isUnlocked(longestStreak)
                        val selected = v == current
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(76.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .then(
                                    if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium) else Modifier
                                )
                                .clickable(enabled = unlocked) { onSelect(v) }
                                .padding(4.dp)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = buildString {
                                        append("${v.label}のアイコン")
                                        if (selected) append("、使用中")
                                        if (!unlocked) append("、${v.requiredStreak}日連続達成で解放")
                                    }
                                },
                        ) {
                            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                                AppIconPreview(v, 56.dp, Modifier.alpha(if (unlocked) 1f else 0.35f))
                                if (!unlocked) Icon(androidx.compose.material.icons.Icons.Rounded.Lock, contentDescription = null)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(v.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            Text(
                                when {
                                    selected -> "使用中"
                                    unlocked -> " "
                                    else -> "${v.requiredStreak}日で解放"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "アプリを閉じたときに切り替わります。ランチャーによっては、ホーム画面に置いたアイコンが一度消えたり、位置が変わったりすることがあります。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
    )
}
