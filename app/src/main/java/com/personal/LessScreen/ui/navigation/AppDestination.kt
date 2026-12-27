package com.personal.LessScreen.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.ui.graphics.vector.ImageVector

enum class AppDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    DASHBOARD("dashboard", "Dashboard", Icons.Rounded.Home),
    STATS("stats", "Stats", Icons.Rounded.BarChart),
    APPS("apps", "Apps", Icons.Rounded.Apps),
}
