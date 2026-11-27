package com.harugon.manalog.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.harugon.manalog.ui.home.HomeScreen
import com.harugon.manalog.ui.onboarding.OnboardingScreen
import com.harugon.manalog.ui.settings.NotificationSettingsScreen
import com.harugon.manalog.ui.settings.SettingsScreen
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

object Routes {
    const val HOME = "home"
    const val CALENDAR = "calendar"
    const val ANALYTICS = "analytics"
    const val SETTINGS = "settings"
    const val APPS = MainActivity.ROUTE_APPS
    const val NOTIFICATIONS = "notifications"
    const val DAY = "day/{date}"
    fun day(date: LocalDate) = "day/$date"
}

private data class TopLevel(val route: String, val label: String, val selected: ImageVector, val unselected: ImageVector)

private val topLevels = listOf(
    TopLevel(Routes.HOME, "ホーム", Icons.Filled.Home, Icons.Outlined.Home),
    TopLevel(Routes.CALENDAR, "カレンダー", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    TopLevel(Routes.ANALYTICS, "分析", Icons.Filled.BarChart, Icons.Outlined.BarChart),
    TopLevel(Routes.SETTINGS, "設定", Icons.Filled.Settings, Icons.Outlined.Settings),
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
        false -> OnboardingScreen(container = container, onFinished = { vm.sync(evaluateNotifications = false) })
        true -> MainScaffold(vm, container, routeRequest, onRouteConsumed)
    }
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
    LaunchedEffect(requested) {
        val r = requested ?: return@LaunchedEffect
        if (r == Routes.APPS) nav.navigate(Routes.APPS) { launchSingleTop = true }
        onRouteConsumed()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (topLevels.any { it.route == currentRoute }) {
                NavigationBar {
                    topLevels.forEach { item ->
                        val selected = currentRoute == item.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { nav.navigateTopLevel(item.route) },
                            icon = { Icon(if (selected) item.selected else item.unselected, contentDescription = null) },
                            label = { Text(item.label) },
                        )
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        NavHost(nav, startDestination = Routes.HOME, modifier = Modifier.padding(bottom = padding.calculateBottomPadding()).consumeWindowInsets(padding)) {
            composable(Routes.HOME) {
                HomeScreen(vm, onOpenApps = { nav.navigate(Routes.APPS) }, onOpenDay = { nav.navigate(Routes.day(it)) })
            }
            composable(Routes.CALENDAR) { CalendarScreen(vm, onOpenDay = { nav.navigate(Routes.day(it)) }) }
            composable(Routes.ANALYTICS) { AnalyticsScreen(vm) }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    vm,
                    onOpenApps = { nav.navigate(Routes.APPS) },
                    onOpenNotifications = { nav.navigate(Routes.NOTIFICATIONS) },
                )
            }
            composable(Routes.APPS) { AppSelectScreen(container, vm, onBack = { nav.popBackStack() }) }
            composable(Routes.NOTIFICATIONS) { NotificationSettingsScreen(vm, onBack = { nav.popBackStack() }) }
            composable(Routes.DAY, arguments = listOf(navArgument("date") { type = NavType.StringType })) { entry ->
                val date = entry.arguments?.getString("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                if (date != null) DayDetailScreen(vm, date, onBack = { nav.popBackStack() })
            }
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
