package com.harugon.manalog.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harugon.manalog.domain.model.CoverageStatus
import com.harugon.manalog.ui.CheerUi
import com.harugon.manalog.ui.MainViewModel
import com.harugon.manalog.ui.StatsBundle
import com.harugon.manalog.ui.SystemStatus
import com.harugon.manalog.ui.common.ManualEntryDialog
import com.harugon.manalog.ui.common.rememberHaptics
import com.harugon.manalog.ui.common.tryStart
import com.harugon.manalog.ui.forest.GrowthCard
import com.harugon.manalog.ui.forest.GrowthCelebrationDialog
import com.harugon.manalog.ui.mascot.ConfettiOverlay
import com.harugon.manalog.ui.mascot.MascotCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

/** 引っ張って更新したとき、くるくるを最低限表示しておく時間（一瞬で消えると更新できたか分かりにくい） */
private const val MIN_REFRESH_MILLIS = 600L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: MainViewModel,
    onOpenApps: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onOpenGroups: () -> Unit = {},
    onOpenTimer: () -> Unit = {},
    onOpenForest: () -> Unit = {},
) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()
    val system by vm.systemStatus.collectAsStateWithLifecycle()
    val syncing by vm.syncing.collectAsStateWithLifecycle()
    val cheer by vm.cheer.collectAsStateWithLifecycle()
    val celebration by vm.celebration.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var showManual by remember { mutableStateOf(false) }
    var celebrateKey by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }

    // 目標を達成した日に初めてホームを開いたら、お祝いを1回再生する
    LaunchedEffect(cheer?.shouldCelebrate, cheer?.date) {
        val c = cheer ?: return@LaunchedEffect
        if (c.shouldCelebrate) {
            celebrateKey++
            haptics.celebrate()
            vm.markCelebrated(c.date)
        }
    }

    fun launchApp(pkg: String?) {
        scope.launch {
            val intent = vm.startStudy(pkg)
            if (intent == null || !context.tryStart(intent)) onOpenApps()
        }
    }

    fun quickStart(minutes: Int) {
        haptics.confirm()
        vm.quickStartTimer(minutes)
        onOpenTimer()
    }

    // 引っ張って更新：自分で引っ張ったときだけくるくるを出す（画面復帰時の自動取得では出さない）
    fun refresh() {
        scope.launch {
            refreshing = true
            val minimum = launch { delay(MIN_REFRESH_MILLIS) }
            vm.sync()
            vm.syncing.first { !it }
            minimum.join()
            refreshing = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("まなログ", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { refresh() }, enabled = !syncing) {
                        Icon(Icons.Outlined.Sync, contentDescription = "記録を更新")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showManual = true },
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("手動で記録") },
            )
        },
    ) { padding ->
        val s = stats
        if (s == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { refresh() },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatusBanners(
                    s, system,
                    // 「はじめの一歩」を出している間は、アプリ登録の案内をそちらにまとめる
                    showRegisterHint = !s.guideVisible,
                    onGrant = { context.tryStart(vm.usageSettingsIntent()) },
                    onOpenApps = onOpenApps,
                )
                timer?.let { t -> ActiveTimerCard(t, s, onOpenTimer) }
                // 使い始めの人には、次にやることをいちばん上に出す
                if (s.guideVisible) {
                    GettingStartedCard(
                        progress = s.guide,
                        onOpenApps = onOpenApps,
                        onQuickStart = ::quickStart,
                        onOpenForest = onOpenForest,
                        onDismiss = vm::dismissGuide,
                    )
                }
                cheer?.let { c ->
                    MascotSection(
                        s, c, vm, celebrateKey,
                        onTap = {
                            vm.nextCheer()
                            if (s.today.achieved) celebrateKey++
                        },
                        onOpenForest = onOpenForest,
                    )
                }
                StreakCard(s)
                TodayCard(s, onOpenDetail = { onOpenDay(s.calc.today) })
                if (s.today.groups.isNotEmpty()) GroupsCard(s, onOpenGroups)
                StudyCard(
                    s,
                    appIcon = vm::appIcon,
                    timerActive = timer != null,
                    onLaunch = ::launchApp,
                    onOpenApps = onOpenApps,
                    onOpenTimer = onOpenTimer,
                    onQuickStart = ::quickStart,
                )
                WeekCard(s, onOpenDay)
                Spacer(Modifier.height(88.dp))
            }
        }
        ConfettiOverlay(trigger = celebrateKey, modifier = Modifier.padding(padding))
        // 成長演出（育成カードを表示しているときだけ。非表示でも学習の森で確認できる）
        val growthCelebration = celebration
        if (growthCelebration != null && s.snapshot.settings.growth.homeVisible) {
            GrowthCelebrationDialog(
                celebration = growthCelebration,
                growth = s.growth,
                animate = s.snapshot.settings.growth.animation,
                onDismiss = { vm.acknowledgeCelebration(growthCelebration) },
                onOpenForest = {
                    vm.acknowledgeCelebration(growthCelebration)
                    onOpenForest()
                },
            )
        }
        if (showManual) {
            ManualEntryDialog(
                zone = s.zone,
                now = System.currentTimeMillis(),
                initialDate = s.calc.today,
                existing = null,
                onDismiss = { showManual = false },
                groups = s.snapshot.groups,
                onSave = { start, end, memo, groupId ->
                    vm.saveManual(null, start, end, memo, groupId)
                    showManual = false
                },
            )
        }
    }
}

/** ともしび（育成カード、または育成を非表示にしている場合はキャラクターと吹き出しだけ） */
@Composable
private fun MascotSection(
    s: StatsBundle,
    c: CheerUi,
    vm: MainViewModel,
    celebrateKey: Int,
    onTap: () -> Unit,
    onOpenForest: () -> Unit,
) {
    val growthPrefs = s.snapshot.settings.growth
    if (growthPrefs.homeVisible) {
        GrowthCard(
            growth = s.growth,
            scene = vm.forestScene(s),
            message = c.message,
            mood = c.mood,
            aiGenerated = c.aiGenerated,
            celebrateKey = celebrateKey,
            collapsed = growthPrefs.homeCollapsed,
            animate = growthPrefs.animation,
            onTapMascot = onTap,
            onToggleCollapsed = { vm.setGrowthHomeCollapsed(!growthPrefs.homeCollapsed) },
            onOpenForest = onOpenForest,
        )
    } else {
        MascotCard(
            message = c.message,
            mood = c.mood,
            aiGenerated = c.aiGenerated,
            celebrateKey = celebrateKey,
            onTap = onTap,
            level = s.growth.level.level,
        )
    }
}

@Composable
private fun StatusBanners(
    s: StatsBundle,
    system: SystemStatus,
    showRegisterHint: Boolean,
    onGrant: () -> Unit,
    onOpenApps: () -> Unit,
) {
    if (!system.usageGranted) {
        Banner(
            title = "自動計測が停止しています",
            text = "使用状況へのアクセスが許可されていないため、学習時間を自動で記録できません。この間は「未計測」として扱い、未学習の通知は送りません。手動記録は利用できます。",
            action = "許可する",
            onAction = onGrant,
            warning = true,
        )
    } else if (s.enabledApps.isEmpty() && showRegisterHint) {
        Banner(
            title = "学習アプリを登録しましょう",
            text = "登録したアプリの利用時間が自動で記録されます。",
            action = "アプリを選ぶ",
            onAction = onOpenApps,
            warning = false,
        )
    } else if (system.coverageStatus == CoverageStatus.ERROR) {
        Banner(
            title = "記録を取得できませんでした",
            text = "時間をおいて自動で再試行します。取得できなかった時間は未計測として扱います。",
            action = null,
            onAction = {},
            warning = true,
        )
    }
}

@Composable
private fun Banner(title: String, text: String, action: String?, onAction: () -> Unit, warning: Boolean) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (warning) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (warning) Icons.Outlined.WarningAmber else Icons.Outlined.Info, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(4.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
            if (action != null) {
                TextButton(onClick = onAction, modifier = Modifier.align(Alignment.End)) { Text(action) }
            }
        }
    }
}
