package com.personal.LessScreen.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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

    Scaffold(
        bottomBar = {
            NavigationBar {
                AppDestination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = currentRoute == destination.route,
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
                        label = { Text(destination.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppDestination.DASHBOARD.route,
            modifier = Modifier.padding(innerPadding),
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
