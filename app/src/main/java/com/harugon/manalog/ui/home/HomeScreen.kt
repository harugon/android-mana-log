package com.harugon.manalog.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.harugon.manalog.domain.logic.Greeting
import com.harugon.manalog.domain.logic.HomeLife
import com.harugon.manalog.domain.logic.StudyTimerState
import com.harugon.manalog.domain.logic.TodayStart
import com.harugon.manalog.domain.logic.TomoshibiAgent
import com.harugon.manalog.domain.model.CoverageStatus
import com.harugon.manalog.ui.CheerUi
import com.harugon.manalog.ui.MainViewModel
import com.harugon.manalog.ui.StatsBundle
import com.harugon.manalog.ui.SystemStatus
import com.harugon.manalog.ui.common.Format
import com.harugon.manalog.ui.common.ManualEntryDialog
import com.harugon.manalog.ui.common.NoticeCard
import com.harugon.manalog.ui.common.ScreenLoading
import com.harugon.manalog.ui.common.rememberHaptics
import com.harugon.manalog.ui.common.rememberReducedMotion
import com.harugon.manalog.ui.common.tryStart
import com.harugon.manalog.ui.forest.GrowthCelebrationDialog
import com.harugon.manalog.ui.mascot.ConfettiOverlay
import com.harugon.manalog.ui.mascot.MascotCard
import com.harugon.manalog.ui.mascot.TomoshibiDay
import com.harugon.manalog.ui.mascot.tomoshibiNotices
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
    onOpenAnalytics: () -> Unit = {},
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
    val reduced = rememberReducedMotion()
    var showManual by remember { mutableStateOf(false) }
    var celebrateKey by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }

    // 目標を達成した日に初めてホームを開いたら、お祝いを1回再生する
    LaunchedEffect(cheer?.shouldCelebrate, cheer?.date) {
        val c = cheer ?: return@LaunchedEffect
        if (c.shouldCelebrate) {
            celebrateKey++
            haptics.celebrate(still = reduced || stats?.snapshot?.settings?.growth?.animation == false)
            vm.markCelebrated(c.date)
        }
    }

    // ともしびの登場：朝いちばんは目を覚ますところから、しばらくぶりなら奥から駆けてくる
    var entrance by remember { mutableStateOf(HomeLife.Entrance.NONE) }
    var arrivals by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(stats != null && cheer != null) {
        val s = stats
        val c = cheer
        if (s != null && c != null) {
            val last = vm.lastHomeVisit(s)
            val e = HomeLife.entrance(HomeLife.scene(s.hourOfDay, c.mood), last, System.currentTimeMillis(), sameDay = last != null && s.calc.dateOf(last) == s.calc.today)
            if (e != HomeLife.Entrance.NONE) {
                entrance = e
                arrivals++
            }
        }
        onPauseOrDispose { if (s != null) vm.markHomeVisited() }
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
                title = { HomeTitle(stats) },
                actions = {
                    IconButton(onClick = { refresh() }, enabled = !syncing) {
                        Icon(Icons.Rounded.Sync, contentDescription = "記録を更新")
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
        val pullState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { refresh() },
            modifier = Modifier.fillMaxSize().padding(padding),
            state = pullState,
            // Material 3 Expressive：形が変わりながら回るインジケーター
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = pullState,
                    isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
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
                // ここがともしびの居場所。開いていちばんに目が合う
                cheer?.let { c ->
                    MascotSection(
                        s, c, vm, timer, celebrateKey, entrance, arrivals,
                        onTap = {
                            vm.nextCheer()
                            if (s.today.achieved) celebrateKey++
                        },
                        reply = HelpReply(
                            help = c.help,
                            onYes = { help ->
                                when (help) {
                                    is TomoshibiAgent.Help.Study -> quickStart(help.minutes)
                                    TomoshibiAgent.Help.Charts -> {
                                        vm.requestChartTour()
                                        onOpenAnalytics()
                                    }
                                    TomoshibiAgent.Help.Memories -> onOpenForest()
                                }
                            },
                            onNo = {
                                haptics.tap()
                                vm.declineOffer()
                            },
                        ),
                        onOpenForest = onOpenForest,
                    )
                }
                // 使い始めの人には、次にやることを今日の状況より先に出す
                if (s.guideVisible) {
                    GettingStartedCard(
                        progress = s.guide,
                        onOpenApps = onOpenApps,
                        onQuickStart = ::quickStart,
                        onOpenForest = onOpenForest,
                        onDismiss = vm::dismissGuide,
                    )
                }
                // 今日の状況（進み具合・連続達成）
                TodayHeroCard(s, onOpenDetail = { onOpenDay(s.calc.today) }, Modifier.tomoshibiNotices(s.today.totalSeconds / 60))
                // 次にやることを1つだけ、すぐ下に
                val measuring = system.usageGranted
                val start = remember(s, measuring) {
                    TodayStart.plan(
                        today = s.today,
                        apps = s.enabledApps.map { TodayStart.App(it.packageName, it.displayName) },
                        usage = s.snapshot.usage,
                        manual = s.snapshot.manual,
                        canMeasure = measuring,
                    )
                }
                TodayStartSection(
                    start = start.takeIf { timer == null },
                    subjectName = s.snapshot.settings.timer.lastGroupId?.let { id -> s.snapshot.groups.firstOrNull { it.id == id }?.name },
                    appIcon = vm::appIcon,
                    onOpenApp = {
                        haptics.confirm()
                        launchApp(it)
                    },
                    onQuickStart = ::quickStart,
                    onManual = { showManual = true },
                )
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
                Spacer(Modifier.height(24.dp))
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

/** ともしび（森の居場所・折りたたんだカード・育成を非表示にしている場合はキャラクターと吹き出しだけ） */
@Composable
private fun MascotSection(
    s: StatsBundle,
    c: CheerUi,
    vm: MainViewModel,
    timer: StudyTimerState?,
    celebrateKey: Int,
    entrance: HomeLife.Entrance,
    arrivals: Int,
    onTap: () -> Unit,
    reply: HelpReply,
    onOpenForest: () -> Unit,
) {
    val growthPrefs = s.snapshot.settings.growth
    val day = TomoshibiDay.of(s, c.mood, timer)
    val scene = day.scene
    val life = HomeMascot(
        scene = scene,
        habit = day.atHome,
        radiance = HomeLife.radiance(s.today),
        lantern = HomeLife.lantern(scene, s.hourOfDay),
        entrance = entrance,
        arrivals = arrivals,
    )
    val level = s.growth.level.level
    when {
        !growthPrefs.homeVisible -> Column {
            MascotCard(
                message = c.message,
                mood = c.mood,
                aiGenerated = c.aiGenerated,
                celebrateKey = celebrateKey,
                onTap = onTap,
                size = 112.dp,
                level = level,
                animate = growthPrefs.animation,
                habit = life.habit,
                pace = HomeLife.pace(scene),
                asks = reply.help != null,
            )
            HelpReplies(reply)
        }
        growthPrefs.homeCollapsed -> TomoshibiCompactCard(
            growth = s.growth,
            cheer = c,
            life = life,
            reply = reply,
            celebrateKey = celebrateKey,
            animate = growthPrefs.animation,
            onTap = onTap,
            onExpand = { vm.setGrowthHomeCollapsed(false) },
        )
        else -> TomoshibiStage(
            growth = s.growth,
            forest = vm.forestScene(s),
            cheer = c,
            life = life,
            reply = reply,
            celebrateKey = celebrateKey,
            animate = growthPrefs.animation,
            onTap = onTap,
            onCollapse = { vm.setGrowthHomeCollapsed(true) },
            onOpenForest = onOpenForest,
        )
    }
}

/** 見出し：アプリ名と、時間帯のあいさつ・今日の日付 */
@Composable
private fun HomeTitle(s: StatsBundle?) {
    Column {
        Text("ともしびログ", fontWeight = FontWeight.Bold)
        if (s != null) {
            Text(
                "${Greeting.of(s.hourOfDay)}・${Format.dateLong(s.calc.today)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
        NoticeCard(
            title = "自動計測が停止しています",
            text = "使用状況へのアクセスが許可されていないため、学習時間を自動で記録できません。この間は「未計測」として扱い、未学習の通知は送りません。手動記録は利用できます。",
            action = "許可する",
            onAction = onGrant,
            warning = true,
        )
    } else if (s.enabledApps.isEmpty() && showRegisterHint) {
        NoticeCard(
            title = "学習アプリを登録しましょう",
            text = "登録したアプリの利用時間が自動で記録されます。",
            action = "アプリを選ぶ",
            onAction = onOpenApps,
        )
    } else if (system.coverageStatus == CoverageStatus.ERROR) {
        NoticeCard(
            title = "記録を取得できませんでした",
            text = "時間をおいて自動で再試行します。取得できなかった時間は未計測として扱います。",
            warning = true,
        )
    }
}
