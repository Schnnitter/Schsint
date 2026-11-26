package com.example.ui.navigation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.SchsintApplication
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ReportDetailScreen
import com.example.ui.screens.ScanHubScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.GraphiteBg
import com.example.ui.theme.GraphiteOutline
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.viewmodel.HistoryViewModel
import com.example.ui.viewmodel.ReportViewModel
import com.example.ui.viewmodel.ScanViewModel
import com.example.ui.viewmodel.SchsintViewModelFactory
import com.example.ui.viewmodel.SettingsViewModel
import com.example.ui.viewmodel.ToolSection
import com.example.ui.viewmodel.ToolsViewModel

sealed class TopTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Scan : TopTab("scan", R.string.nav_scan, Icons.Filled.Radar, Icons.Outlined.Radar)
    data object Tools : TopTab("tools", R.string.nav_tools, Icons.Filled.Build, Icons.Outlined.Build)
    data object History : TopTab("history", R.string.nav_history, Icons.Filled.History, Icons.Outlined.History)
    data object Settings : TopTab("settings", R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings)
}

private val topTabs = listOf(TopTab.Scan, TopTab.Tools, TopTab.History, TopTab.Settings)
private const val ROUTE_REPORT = "report/{scanId}"

@Composable
fun SchsintApp() {
    val app = LocalContext.current.applicationContext as SchsintApplication
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showTopLevelNav = currentRoute in topTabs.map { it.route }

    val scanViewModel: ScanViewModel = viewModel(factory = SchsintViewModelFactory(app))
    val toolsViewModel: ToolsViewModel = viewModel(factory = SchsintViewModelFactory(app))
    val historyViewModel: HistoryViewModel = viewModel(factory = SchsintViewModelFactory(app))
    val settingsViewModel: SettingsViewModel = viewModel(factory = SchsintViewModelFactory(app))

    val navigateToTab: (TopTab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val openReport: (String) -> Unit = { scanId ->
        navController.navigate("report/$scanId")
    }

    val openToolsWithTarget: (String, ToolSection) -> Unit = { target, section ->
        toolsViewModel.prefillTarget(target, section)
        navigateToTab(TopTab.Tools)
    }

    val safeCutoutAndSystem = WindowInsets.systemBars.union(WindowInsets.displayCutout)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(GraphiteBg)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = GraphiteBg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    Column {
                        HorizontalDivider(thickness = 1.dp, color = GraphiteOutline)
                        NavigationBar(
                            containerColor = GraphiteSurface,
                            windowInsets = WindowInsets.navigationBars.union(
                                WindowInsets.displayCutout.only(
                                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                                )
                            )
                        ) {
                            topTabs.forEach { tab ->
                                val selected = backStackEntry?.destination?.hierarchy?.any {
                                    it.route == tab.route
                                } == true
                                val label = stringResource(tab.labelRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("nav_tab_${tab.route}"),
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = TextPrimary,
                                        selectedTextColor = TextPrimary,
                                        indicatorColor = CobaltContainer,
                                        unselectedIconColor = TextMuted,
                                        unselectedTextColor = TextMuted
                                    )
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding())
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(
                        containerColor = GraphiteSurface,
                        windowInsets = safeCutoutAndSystem.only(
                            WindowInsetsSides.Start + WindowInsetsSides.Vertical
                        ),
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        topTabs.forEach { tab ->
                            val selected = backStackEntry?.destination?.hierarchy?.any {
                                it.route == tab.route
                            } == true
                            val label = stringResource(tab.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = {
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("rail_tab_${tab.route}"),
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = TextPrimary,
                                    selectedTextColor = TextPrimary,
                                    indicatorColor = CobaltContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                    VerticalDivider(thickness = 1.dp, color = GraphiteOutline)
                }

                val contentInsetsModifier = when {
                    !showTopLevelNav -> Modifier
                    useRail -> Modifier.windowInsetsPadding(
                        safeCutoutAndSystem.only(
                            WindowInsetsSides.Top + WindowInsetsSides.End + WindowInsetsSides.Bottom
                        )
                    )
                    else -> Modifier.windowInsetsPadding(
                        safeCutoutAndSystem.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                        )
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(contentInsetsModifier)
                        .imePadding(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = TopTab.Scan.route,
                        enterTransition = {
                            fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(
                                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                                    initialOffsetX = { it / 16 }
                                )
                        },
                        exitTransition = {
                            fadeOut(animationSpec = tween(150))
                        },
                        popEnterTransition = {
                            fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(
                                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                                    initialOffsetX = { -it / 16 }
                                )
                        },
                        popExitTransition = {
                            fadeOut(animationSpec = tween(150)) +
                                slideOutHorizontally(
                                    animationSpec = tween(170),
                                    targetOffsetX = { it / 14 }
                                )
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 920.dp)
                    ) {
                        composable(TopTab.Scan.route) {
                            ScanHubScreen(
                                viewModel = scanViewModel,
                                onOpenReport = openReport,
                                onOpenToolsForTarget = openToolsWithTarget
                            )
                        }
                        composable(TopTab.Tools.route) {
                            ToolsScreen(viewModel = toolsViewModel)
                        }
                        composable(TopTab.History.route) {
                            HistoryScreen(
                                viewModel = historyViewModel,
                                onOpenReport = openReport
                            )
                        }
                        composable(TopTab.Settings.route) {
                            SettingsScreen(viewModel = settingsViewModel)
                        }
                        composable(
                            route = ROUTE_REPORT,
                            arguments = listOf(navArgument("scanId") { type = NavType.StringType })
                        ) { entry ->
                            val scanId = entry.arguments?.getString("scanId").orEmpty()
                            val reportViewModel: ReportViewModel = viewModel(
                                key = "report_$scanId",
                                factory = SchsintViewModelFactory(app, scanId)
                            )
                            ReportDetailScreen(
                                viewModel = reportViewModel,
                                onBack = { navController.popBackStack() },
                                onOpenDorks = { target ->
                                    openToolsWithTarget(target, ToolSection.DORKS)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
