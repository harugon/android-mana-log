package com.harugon.manalog.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.harugon.manalog.ui.common.tryStart
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.harugon.manalog.AppContainer
import com.harugon.manalog.MainActivity
import com.harugon.manalog.ui.analytics.AnalyticsScreen
import com.harugon.manalog.ui.apps.AppSelectScreen
import com.harugon.manalog.ui.calendar.CalendarScreen
import com.harugon.manalog.ui.calendar.DayDetailScreen
import com.harugon.manalog.ui.forest.CollectionScreen
import com.harugon.manalog.ui.forest.ForestScreen
import com.harugon.manalog.ui.groups.GroupEditScreen
import com.harugon.manalog.ui.groups.GroupsScreen
import com.harugon.manalog.ui.home.HomeScreen
import com.harugon.manalog.ui.mascot.FingerArea
import com.harugon.manalog.ui.mascot.LocalTomoshibiDay
import com.harugon.manalog.ui.mascot.TomoshibiDay
import com.harugon.manalog.ui.mascot.TravelLayer
import com.harugon.manalog.ui.onboarding.OnboardingScreen
import com.harugon.manalog.ui.settings.NotificationSettingsScreen
import com.harugon.manalog.ui.settings.SettingsScreen
import com.harugon.manalog.ui.timer.RecordDoneScreen
import com.harugon.manalog.ui.timer.TimerScreen
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

object Routes {
    const val HOME = "home"
    const val TIMER = MainActivity.ROUTE_TIMER
    /** 記録した直後の「できた！」画面 */
    const val TIMER_DONE = "timer/done"
    const val CALENDAR = "calendar"
    const val ANALYTICS = "analytics"
    const val SETTINGS = "settings"
    const val APPS = MainActivity.ROUTE_APPS
    const val NOTIFICATIONS = "notifications"
    const val DAY = "day/{date}"
    const val GROUPS = "groups"
    const val GROUP_EDIT = "group/{id}"
    const val FOREST = MainActivity.ROUTE_FOREST
    const val COLLECTION = "forest/collection"
    fun groupEdit(id: Long?) = "group/${id ?: 0}"
    fun day(date: LocalDate) = "day/$date"
}

private data class TopLevel(val route: String, val label: String, val selected: ImageVector, val unselected: ImageVector)

private val topLevels = listOf(
    TopLevel(Routes.HOME, "ホーム", Icons.Rounded.Home, Icons.Outlined.Home),
    TopLevel(Routes.TIMER, "タイマー", Icons.Rounded.Timer, Icons.Outlined.Timer),
    TopLevel(Routes.CALENDAR, "カレンダー", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    TopLevel(Routes.ANALYTICS, "分析", Icons.Rounded.BarChart, Icons.Outlined.BarChart),
    TopLevel(Routes.SETTINGS, "設定", Icons.Rounded.Settings, Icons.Outlined.Settings),
)

@Composable
fun ManaLogRoot(container: AppContainer, routeRequest: StateFlow<String?>, onRouteConsumed: () -> Unit) {
    val vm: MainViewModel = viewModel(factory = viewModelFactory { initializer { MainViewModel(container) } })
    val completed by vm.onboardingCompleted.collectAsStateWithLifecycle()

    // 画面復帰時に権限状態を再確認し、即時取得する
    LifecycleResumeEffect(Unit) {
        vm.sync()
        onPauseOrDispose { }
    }

    when (completed) {
        null -> Box(Modifier.fillMaxSize())
        false -> FingerArea { OnboardingScreen(container = container, onFinished = { vm.sync(evaluateNotifications = false) }) }
        // どの画面のともしびも、指のほうを見る
        true -> FingerArea { SameTomoshibi(vm) { MainScaffold(vm, container, routeRequest, onRouteConsumed) } }
    }
}

/** ともしびは一匹なので、この中のどの画面でも同じ様子（過ごし方）で過ごす */
@Composable
private fun SameTomoshibi(vm: MainViewModel, content: @Composable () -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val cheer by vm.cheer.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()
    val s = stats
    val mood = cheer?.mood
    val day = remember(s, mood, timer) { if (s != null && mood != null) TomoshibiDay.of(s, mood, timer) else null }
    CompositionLocalProvider(LocalTomoshibiDay provides day, content = content)
}

@Composable
private fun MainScaffold(
    vm: MainViewModel,
    container: AppContainer,
    routeRequest: StateFlow<String?>,
    onRouteConsumed: () -> Unit,
) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val message by vm.messages.collectAsStateWithLifecycle()
    val requested by routeRequest.collectAsStateWithLifecycle()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }
    val context = LocalContext.current
    LaunchedEffect(requested) {
        val r = requested ?: return@LaunchedEffect
        when (r) {
            Routes.APPS -> nav.navigate(Routes.APPS) { launchSingleTop = true }
            Routes.TIMER -> nav.navigateTopLevel(Routes.TIMER)
            Routes.FOREST -> nav.navigate(Routes.FOREST) { launchSingleTop = true }
            MainActivity.ROUTE_STUDY -> {
                // ウィジェットの「学習する」：学習セッションを開始して対象アプリを開く
                val intent = vm.startStudy()
                if (intent == null || !context.tryStart(intent)) nav.navigate(Routes.APPS) { launchSingleTop = true }
            }
        }
        onRouteConsumed()
    }

    // 画面幅に応じてナビゲーションを切り替える（大画面対応）。
    // Material 3 Expressive の種類（スマホ：背の低い ShortNavigationBar、タブレット：WideNavigationRail）を使う
    val showNav = topLevels.any { it.route == currentRoute }
    val navType = if (showNav) {
        NavigationSuiteScaffoldDefaults.navigationSuiteType(currentWindowAdaptiveInfo())
    } else {
        NavigationSuiteType.None
    }
    NavigationSuiteScaffold(
        navigationItems = {
            topLevels.forEach { item ->
                val selected = currentRoute == item.route
                NavigationSuiteItem(
                    selected = selected,
                    onClick = { nav.navigateTopLevel(item.route) },
                    icon = { Icon(if (selected) item.selected else item.unselected, contentDescription = null) },
                    label = { Text(item.label) },
                    navigationSuiteType = navType,
                )
            }
        },
        navigationSuiteType = navType,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        // タブを切り替えると、ともしびも次の画面の居場所へ跳んでいく
        TravelLayer(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            // タブレット・折りたたみ端末では読みやすい幅に収める
            // （「できた！」画面は背景を端まで描くので、中身だけを画面側で収める）
            val width = if (currentRoute == Routes.TIMER_DONE) Modifier else Modifier.widthIn(max = 840.dp)
            NavHost(nav, startDestination = Routes.HOME, modifier = width.fillMaxSize()) {
                composable(Routes.HOME) {
                    HomeScreen(
                        vm,
                        onOpenApps = { nav.navigate(Routes.APPS) },
                        onOpenDay = { nav.navigate(Routes.day(it)) },
                        onOpenGroups = { nav.navigate(Routes.GROUPS) },
                        onOpenTimer = { nav.navigateTopLevel(Routes.TIMER) },
                        onOpenForest = { nav.navigate(Routes.FOREST) { launchSingleTop = true } },
                        onOpenAnalytics = { nav.navigateTopLevel(Routes.ANALYTICS) },
                    )
                }
                composable(Routes.FOREST) {
                    ForestScreen(vm, onBack = { nav.popBackStack() }, onOpenCollection = { nav.navigate(Routes.COLLECTION) }, onOpenDay = { nav.navigate(Routes.day(it)) })
                }
                composable(Routes.COLLECTION) { CollectionScreen(vm, onBack = { nav.popBackStack() }) }
                composable(Routes.TIMER) { TimerScreen(vm, onAddSubject = { nav.navigate(Routes.groupEdit(null)) }) }
                composable(Routes.TIMER_DONE, enterTransition = { fadeIn(tween(220)) }, popExitTransition = { fadeOut(tween(220)) }) {
                    RecordDoneScreen(vm, onClose = { nav.popBackStack(Routes.TIMER_DONE, inclusive = true) })
                }
                composable(Routes.CALENDAR) { CalendarScreen(vm, onOpenDay = { nav.navigate(Routes.day(it)) }) }
                composable(Routes.ANALYTICS) { AnalyticsScreen(vm, onOpenDay = { nav.navigate(Routes.day(it)) }) }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        vm,
                        onOpenApps = { nav.navigate(Routes.APPS) },
                        onOpenNotifications = { nav.navigate(Routes.NOTIFICATIONS) },
                        onOpenGroups = { nav.navigate(Routes.GROUPS) },
                    )
                }
                composable(Routes.GROUPS) {
                    GroupsScreen(vm, onBack = { nav.popBackStack() }, onEdit = { nav.navigate(Routes.groupEdit(it)) })
                }
                composable(Routes.GROUP_EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    val id = entry.arguments?.getLong("id")?.takeIf { it > 0 }
                    GroupEditScreen(vm, id, onBack = { nav.popBackStack() })
                }
                composable(Routes.APPS) { AppSelectScreen(container, vm, onBack = { nav.popBackStack() }) }
                composable(Routes.NOTIFICATIONS) { NotificationSettingsScreen(vm, onBack = { nav.popBackStack() }) }
                composable(Routes.DAY, arguments = listOf(navArgument("date") { type = NavType.StringType })) { entry ->
                    val date = entry.arguments?.getString("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    if (date != null) DayDetailScreen(vm, date, onBack = { nav.popBackStack() })
                }
            }
            // タイマーで記録できたら「できた！」画面を出す（行き先が決まったあとに動くよう、NavHost の後に置く）
            val recap by vm.recap.collectAsStateWithLifecycle()
            LaunchedEffect(recap != null) {
                if (recap != null) nav.navigate(Routes.TIMER_DONE) { launchSingleTop = true }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
        }
    }
}

private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
