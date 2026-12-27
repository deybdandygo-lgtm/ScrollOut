package com.personal.LessScreen.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.personal.LessScreen.di.AppContainer
import com.personal.LessScreen.ui.apps.AppsScreen
import com.personal.LessScreen.ui.apps.AppsViewModel
import com.personal.LessScreen.ui.dashboard.DashboardScreen
import com.personal.LessScreen.ui.dashboard.DashboardViewModel
import com.personal.LessScreen.ui.stats.StatsScreen
import com.personal.LessScreen.ui.stats.StatsViewModel

@Composable
fun LessScreenNavHost(
    container: AppContainer,
    onRequestOnboarding: () -> Unit,
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val colorScheme = MaterialTheme.colorScheme

    Scaffold(
        containerColor = colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            Column {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = colorScheme.outlineVariant,
                )
                NavigationBar(
                    containerColor = colorScheme.surfaceContainerLowest,
                    tonalElevation = 0.dp,
                ) {
                    AppDestination.entries.forEach { destination ->
                        val selected = currentRoute == destination.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = destination.icon,
                                    contentDescription = destination.label,
                                )
                            },
                            label = {
                                Text(
                                    text = destination.label,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colorScheme.primary,
                                selectedTextColor = colorScheme.primary,
                                indicatorColor = colorScheme.secondaryContainer,
                                unselectedIconColor = colorScheme.onSurfaceVariant,
                                unselectedTextColor = colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppDestination.DASHBOARD.route,
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding()),
            enterTransition = { fadeIn(animationSpec = tween(180)) },
            exitTransition = { fadeOut(animationSpec = tween(140)) },
            popEnterTransition = { fadeIn(animationSpec = tween(180)) },
            popExitTransition = { fadeOut(animationSpec = tween(140)) },
        ) {
            composable(AppDestination.DASHBOARD.route) {
                val dashboardVm: DashboardViewModel = viewModel(
                    factory = DashboardViewModel.factory(
                        statsRepository = container.statsRepository,
                        usageTracker = container.usageTracker,
                        installedAppsRepository = container.installedAppsRepository,
                        blockerRepository = container.blockerRepository,
                        preferencesManager = container.preferencesManager,
                        strictModeGuard = container.strictModeGuard,
                        permissionHelper = container.permissionHelper,
                        blockerHooks = container.blockerHooks,
                    )
                )
                DashboardScreen(
                    viewModel = dashboardVm,
                    onFixPermissions = onRequestOnboarding,
                )
            }

            composable(AppDestination.STATS.route) {
                val statsVm: StatsViewModel = viewModel(
                    factory = StatsViewModel.factory(
                        statsRepository = container.statsRepository,
                        usageTracker = container.usageTracker,
                        installedAppsRepository = container.installedAppsRepository,
                        preferencesManager = container.preferencesManager,
                        permissionHelper = container.permissionHelper,
                        database = container.database,
                    )
                )
                StatsScreen(
                    viewModel = statsVm,
                    onFixPermissions = onRequestOnboarding,
                )
            }

            composable(AppDestination.APPS.route) {
                val appsVm: AppsViewModel = viewModel(
                    factory = AppsViewModel.factory(
                        installedAppsRepository = container.installedAppsRepository,
                        blockerRepository = container.blockerRepository,
                        usageTracker = container.usageTracker,
                        preferencesManager = container.preferencesManager,
                        strictModeGuard = container.strictModeGuard,
                        blockerHooks = container.blockerHooks,
                    )
                )
                AppsScreen(viewModel = appsVm)
            }
        }
    }
}
