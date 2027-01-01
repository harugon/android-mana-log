package com.harugon.manalog.ui.forest

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harugon.manalog.domain.logic.GrowthTable
import com.harugon.manalog.domain.logic.Memories
import com.harugon.manalog.domain.logic.Memory
import com.harugon.manalog.domain.model.GrowthState
import com.harugon.manalog.domain.model.UnlockCondition
import com.harugon.manalog.ui.MainViewModel
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.ScreenLoading
import com.harugon.manalog.ui.common.SectionCard
import com.harugon.manalog.ui.common.tryStart
import com.harugon.manalog.ui.theme.LocalAccentColors
import com.harugon.manalog.ui.theme.LocalStatusColors
import java.time.LocalDate

/** 学習の森（仕様 8.2）。ホームから遷移する */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForestScreen(vm: MainViewModel, onBack: () -> Unit, onOpenCollection: () -> Unit, onOpenDay: (LocalDate) -> Unit = {}) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val cheer by vm.cheer.collectAsStateWithLifecycle()
    val celebration by vm.celebration.collectAsStateWithLifecycle()
    val share by vm.shareRequests.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // 「はじめの一歩」の「学習の森をのぞいてみる」
    LaunchedEffect(Unit) { vm.markForestVisited() }
    LaunchedEffect(share) {
        share?.let { context.tryStart(it); vm.consumeShareRequest() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("学習の森", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "戻る") } },
                actions = {
                    val s = stats
                    if (s != null) {
                        IconButton(onClick = { vm.saveForestImage(ForestImage.compose(vm.forestScene(s), s.growth), share = false) }) {
                            Icon(Icons.Rounded.Download, contentDescription = "森の画像を保存")
                        }
                        IconButton(onClick = { vm.saveForestImage(ForestImage.compose(vm.forestScene(s), s.growth), share = true) }) {
                            Icon(Icons.Rounded.Share, contentDescription = "森の画像を共有")
                        }
                    }
                },
            )
        },
    ) { padding ->
        val s = stats
        if (s == null) {
            ScreenLoading(Modifier.padding(padding))
            return@Scaffold
        }
        val g = s.growth
        val prefs = s.snapshot.settings.growth
        var celebrateKey by remember { mutableIntStateOf(0) }
        var speech by remember { mutableStateOf<String?>(null) }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val scene = vm.forestScene(s)
            ForestView(
                scene = scene,
                level = g.level.level,
                mood = cheer?.mood ?: com.harugon.manalog.domain.logic.MascotMood.IDLE,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f).heightIn(max = 480.dp),
                animate = prefs.animation,
                celebrateKey = celebrateKey,
                speech = speech,
                onTomoshibiTap = {
                    celebrateKey++
                    vm.nextCheer()
                    speech = vm.cheer.value?.plain
                },
                description = forestDescription(g, scene),
            )
            Text(
                "ともしびをタップすると、話しかけてくれます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LevelCard(g)
            MemoriesCard(s.memories, onOpenDay)
            NextSceneryCard(g)
            CollectionCard(g, onOpenCollection)
            LevelHistoryCard(g)
            Spacer(Modifier.height(24.dp))
        }
        celebration?.let { c ->
            GrowthCelebrationDialog(
                celebration = c,
                growth = g,
                animate = prefs.animation,
                onDismiss = { vm.acknowledgeCelebration(c) },
                onOpenForest = null,
            )
        }
    }
}

private fun forestDescription(g: GrowthState, scene: ForestScene): String = buildString {
    append("学習の森「${g.stage.name}」。${scene.timeOfDay.label}の景色")
    scene.season?.let { append("、${it.label}") }
    append("。ともしび Lv.${g.level.level} ${g.level.title}、${g.level.appearance}。")
    append("解放済みのアイテム ${g.unlockedItems.size}個：${g.unlockedItems.joinToString("、") { it.name }}。")
}

@Composable
private fun LevelCard(g: GrowthState) {
    val desc = buildString {
        append("ともしび Lv.${g.level.level} ${g.level.title}。累計学習 ${Format.duration(g.confirmedSeconds)}、${g.exp} EXP。")
        if (g.next != null) append("次のレベルまで あと${Format.duration(g.secondsToNext)}。") else append("最大レベルに到達。")
    }
    SectionCard(Modifier.clearAndSetSemantics { contentDescription = desc }) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Lv.${g.level.level}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = LocalAccentColors.current.flameText)
            Spacer(Modifier.width(8.dp))
            Text(g.level.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 2.dp))
        }
        Text(g.level.appearance, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { g.progress },
            modifier = Modifier.fillMaxWidth().height(10.dp),
            color = LocalStatusColors.current.flame,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
            drawStopIndicator = {},
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("${"%,d".format(g.exp)} EXP", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(
                g.next?.let { "次のLv.まで あと${Format.duration(g.secondsToNext)}" } ?: "最大レベル！",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text("累計学習時間 ${Format.duration(g.confirmedSeconds)}", style = MaterialTheme.typography.bodyMedium)
        if (g.provisionalMillis >= 60_000L) {
            Text(
                "計測中の${Format.duration(g.provisionalMillis / 1000)}は、記録が確定すると加わります。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (g.isMaxLevel) {
            Text(
                "最大レベルに到達しても、学習時間と経験値の記録は続きます。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 閉じているときに出す、思い出の数 */
private const val FEW_MEMORIES = 4

/** ともしびと過ごした日々。思い出をタップすると、その日の記録をひらく */
@Composable
private fun MemoriesCard(m: Memories, onOpenDay: (LocalDate) -> Unit) {
    if (m.all.isEmpty()) return
    var showAll by rememberSaveable { mutableStateOf(false) }
    SectionCard(title = "ともしびとの思い出") {
        Text("出会って${m.daysTogether}日目", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            if (m.studyDays > 0) "そのうち${m.studyDays}日、一緒に学びました" else "一緒に学んだ日が、ここに増えていきます",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        (if (showAll) m.all else m.all.take(FEW_MEMORIES)).forEach { memory ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(onClickLabel = "この日の記録を見る") { onOpenDay(memory.date) }
                    .heightIn(min = 52.dp)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(memoryIcon(memory.kind), contentDescription = null, tint = LocalAccentColors.current.flameText, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(memory.title, style = MaterialTheme.typography.bodyLarge)
                    Text(Format.dateLong(memory.date), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (m.all.size > FEW_MEMORIES) {
            TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "閉じる" else "すべて見る（${m.all.size}）") }
        }
    }
}

private fun memoryIcon(kind: Memory.Kind) = when (kind) {
    Memory.Kind.MEET -> Icons.Rounded.Favorite
    Memory.Kind.FIRST_STUDY -> Icons.AutoMirrored.Rounded.MenuBook
    Memory.Kind.FIRST_GOAL -> Icons.Rounded.EmojiEvents
    Memory.Kind.STREAK -> Icons.Rounded.Whatshot
    Memory.Kind.TOTAL_HOURS -> Icons.Rounded.Schedule
    Memory.Kind.BEST_DAY -> Icons.Rounded.WbSunny
}

@Composable
private fun NextSceneryCard(g: GrowthState) {
    SectionCard(title = "次に解放される風景") {
        val next = g.nextStage
        if (next == null) {
            Text("すべての景色が解放されました。「${g.stage.name}」をゆっくり眺めてね。", style = MaterialTheme.typography.bodyMedium)
        } else {
            Text("Lv.${next.level}「${next.name}」", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("${next.scenery}が現れます", style = MaterialTheme.typography.bodyMedium)
            Text("あと${Format.duration(g.secondsToNext)}の学習で解放", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val nextStreak = GrowthTable.STREAK_ITEMS.firstOrNull { !g.isUnlocked(it) }
        Spacer(Modifier.height(12.dp))
        if (nextStreak != null) {
            val days = (nextStreak.condition as UnlockCondition.LongestStreak).days
            Text("次の記念アイテム：${nextStreak.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                "最長 ${days}日連続で達成すると解放（いまの最長記録 ${g.longestStreak}日）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text("連続達成の記念アイテムをすべて集めました！", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun CollectionCard(g: GrowthState, onOpenCollection: () -> Unit) {
    val total = GrowthTable.ALL_ITEMS.size
    val got = g.unlockedItems.size
    SectionCard(title = "アイテム収集") {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) { }) {
            Text("$got / $total", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(12.dp))
            LinearProgressIndicator(
                progress = { got / total.toFloat() },
                modifier = Modifier.weight(1f).height(8.dp),
                color = LocalStatusColors.current.achieved,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
                drawStopIndicator = {},
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            g.unlockedItems.takeLast(5).forEach { ItemIcon(it.id, unlocked = true, modifier = Modifier.size(48.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        FilledTonalButton(onClick = onOpenCollection, modifier = Modifier.fillMaxWidth()) { Text("アイテム図鑑を見る") }
    }
}

@Composable
private fun LevelHistoryCard(g: GrowthState) {
    SectionCard(title = "成長の記録") {
        GrowthTable.LEVELS.forEach { l ->
            val reached = g.level.level >= l.level
            val stage = GrowthTable.stage(l.level)
            val label = "Lv.${l.level} ${l.title}、${stage.name}、累計${GrowthTable.durationLabel(l.requiredExp)}。" + if (reached) "到達済み" else "未到達"
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp).clearAndSetSemantics { contentDescription = label },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (reached) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (reached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Lv.${l.level} ${l.title}", style = MaterialTheme.typography.bodyMedium, fontWeight = if (l.level == g.level.level) FontWeight.Bold else FontWeight.Normal)
                    Text(stage.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(if (l.requiredExp == 0L) "はじめから" else GrowthTable.durationLabel(l.requiredExp), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
