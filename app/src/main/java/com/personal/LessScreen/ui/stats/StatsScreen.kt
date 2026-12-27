package com.personal.LessScreen.ui.stats

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.LessScreen.domain.stats.DailyStatsReport
import com.personal.LessScreen.domain.stats.PeriodStatsReport
import com.personal.LessScreen.domain.stats.RankedAppUsage
import com.personal.LessScreen.domain.stats.StatsChartScale
import com.personal.LessScreen.domain.stats.StatsTimeframe
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private const val DEFAULT_TOP_APPS_LIMIT = 8
private val SHORT_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    onFixPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val timeframe = uiState.selectedTimeframe
    var selectedBarIndex by remember(timeframe) { mutableStateOf<Int?>(null) }
    var showAllApps by remember(timeframe) { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Statistics") },
            )
        },
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { viewModel.refresh(forceHistoricalReload = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (!uiState.permissionState.hasUsageStats) {
                    item(key = "usage_permission_warning") {
                        UsagePermissionWarningBanner(onFixPermissions = onFixPermissions)
                    }
                }

                item(key = "timeframe_selector") {
                    TimeframeSelector(
                        selected = timeframe,
                        onSelect = { chosen ->
                            selectedBarIndex = null
                            viewModel.onSelectTimeframe(chosen)
                        },
                    )
                }

                when (timeframe) {
                    StatsTimeframe.DAILY -> {
                        val report = uiState.statsBundle.daily
                        item(key = "daily_hero") {
                            DailyHeroSummaryCard(report = report)
                        }
                        item(key = "daily_chart") {
                            ChartCard(
                                title = "Hourly Screen Time",
                                subtitle = "Today • ${report.date.format(SHORT_DATE_FMT)}",
                                caption = if (!report.hasAnyUsage) {
                                    "No screen time recorded yet today."
                                } else {
                                    null
                                },
                            ) {
                                StatsBarChart(
                                    timeframe = StatsTimeframe.DAILY,
                                    bars = report.hourlyBars,
                                    referenceLineMs = report.hourlyReferenceLine.valueMs,
                                    referenceLineLabel = report.hourlyReferenceLine.label,
                                    selectedBarIndex = selectedBarIndex,
                                    onSelectBar = { selectedBarIndex = it },
                                )
                            }
                        }
                        item(key = "daily_highlights") {
                            DailyHighlightsGrid(report = report)
                        }
                        item(key = "daily_apps") {
                            TopAppsCard(
                                title = "Today's App Breakdown",
                                apps = report.appBreakdown,
                                appIcons = uiState.appIconsByPackage,
                                showAll = showAllApps,
                                onToggleShowAll = { showAllApps = !showAllApps },
                                emptyMessage = "No app usage recorded yet today.",
                            )
                        }
                    }

                    StatsTimeframe.WEEKLY,
                    StatsTimeframe.MONTHLY -> {
                        val report = if (timeframe == StatsTimeframe.WEEKLY) {
                            uiState.statsBundle.weekly
                        } else {
                            uiState.statsBundle.monthly
                        }
                        val chartTitle = if (timeframe == StatsTimeframe.WEEKLY) {
                            "7-Day Screen Time"
                        } else {
                            "30-Day Screen Time"
                        }
                        val dateRangeLabel = "${report.startDate.format(SHORT_DATE_FMT)} – ${report.endDate.format(SHORT_DATE_FMT)}"
                        val chartCaption = buildPeriodHistoryCaption(report)

                        item(key = "period_hero_${timeframe.name}") {
                            PeriodHeroSummaryCard(report = report)
                        }
                        item(key = "period_chart_${timeframe.name}") {
                            ChartCard(
                                title = chartTitle,
                                subtitle = dateRangeLabel,
                                caption = chartCaption,
                            ) {
                                StatsBarChart(
                                    timeframe = timeframe,
                                    bars = report.dailyBars,
                                    referenceLineMs = report.currentDailyGoalMs,
                                    referenceLineLabel = "Goal: ${StatsChartScale.formatDurationMinutes(report.currentDailyGoalMinutes)}",
                                    selectedBarIndex = selectedBarIndex,
                                    onSelectBar = { selectedBarIndex = it },
                                )
                            }
                        }
                        item(key = "period_highlights_${timeframe.name}") {
                            PeriodHighlightsGrid(report = report)
                        }
                        item(key = "period_apps_${timeframe.name}") {
                            TopAppsCard(
                                title = "Top Distracting Apps",
                                apps = report.topApps,
                                appIcons = uiState.appIconsByPackage,
                                showAll = showAllApps,
                                onToggleShowAll = { showAllApps = !showAllApps },
                                emptyMessage = "No usage recorded in this ${timeframe.label.lowercase(Locale.US)} window yet.",
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(12.dp)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeframeSelector(
    selected: StatsTimeframe,
    onSelect: (StatsTimeframe) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        StatsTimeframe.entries.forEachIndexed { index, timeframe ->
            SegmentedButton(
                selected = selected == timeframe,
                onClick = { onSelect(timeframe) },
                shape = SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = StatsTimeframe.entries.size,
                ),
                label = { Text(timeframe.label) },
            )
        }
    }
}

@Composable
private fun UsagePermissionWarningBanner(onFixPermissions: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    ElevatedCard(
        colors = CardDefaults.elevatedCardColors(
            containerColor = colorScheme.errorContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = colorScheme.onErrorContainer,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Usage Access Disabled",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onErrorContainer,
                )
                Text(
                    text = "Grant Usage Access to view live today and historical screen time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onErrorContainer,
                )
            }
            TextButton(onClick = onFixPermissions) {
                Text(
                    text = "Fix",
                    color = colorScheme.onErrorContainer,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun DailyHeroSummaryCard(report: DailyStatsReport) {
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Today's Screen Time",
                        style = typography.labelLarge,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = StatsChartScale.formatDurationMs(report.totalScreenTimeMs),
                        style = typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                    )
                }

                GoalDeltaPill(
                    isUnderGoal = report.metGoal,
                    deltaMs = if (report.metGoal) report.timeSavedMs else report.overageMs,
                    underSuffix = "saved",
                    overSuffix = "over goal",
                )
            }

            val barColor = if (report.metGoal) colorScheme.primary else colorScheme.error
            LinearProgressIndicator(
                progress = { report.goalProgressFraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = barColor,
                trackColor = colorScheme.surfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Daily Goal: ${StatsChartScale.formatDurationMinutes(report.dailyGoalMinutes)}",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${(report.goalProgressFraction * 100f).roundToInt()}% of goal",
                    style = typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = if (report.metGoal) colorScheme.primary else colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun PeriodHeroSummaryCard(report: PeriodStatsReport) {
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val isUnderCumulativeGoal = report.netTimeSavedMs >= 0L
    val deltaMs = if (isUnderCumulativeGoal) report.netTimeSavedMs else report.totalOverageMs

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Daily Average (${report.timeframe.label})",
                        style = typography.labelLarge,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (report.trackedDaysCount > 0) {
                            StatsChartScale.formatDurationMs(report.averageDailyScreenTimeMs)
                        } else {
                            "—"
                        },
                        style = typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                    )
                    Text(
                        text = "Total: ${StatsChartScale.formatDurationMs(report.totalScreenTimeMs)}",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }

                if (report.trackedDaysCount > 0) {
                    GoalDeltaPill(
                        isUnderGoal = isUnderCumulativeGoal,
                        deltaMs = deltaMs,
                        underSuffix = "saved",
                        overSuffix = "over goal",
                    )
                }
            }

            LinearProgressIndicator(
                progress = { report.goalConsistencyFraction },
                modifier = Modifier.fillMaxWidth(),
                color = colorScheme.primary,
                trackColor = colorScheme.surfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val denominatorLabel = if (report.trackedDaysCount == report.windowDays) {
                    "${report.goalHitDays} / ${report.windowDays} days under goal"
                } else {
                    "${report.goalHitDays} / ${report.trackedDaysCount} tracked days under goal"
                }
                Text(
                    text = denominatorLabel,
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${(report.goalConsistencyFraction * 100f).roundToInt()}%",
                    style = typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun GoalDeltaPill(
    isUnderGoal: Boolean,
    deltaMs: Long,
    underSuffix: String,
    overSuffix: String,
) {
    val colorScheme = MaterialTheme.colorScheme
    val container = if (isUnderGoal) colorScheme.primaryContainer else colorScheme.errorContainer
    val content = if (isUnderGoal) colorScheme.onPrimaryContainer else colorScheme.onErrorContainer
    val text = "${StatsChartScale.formatDurationMs(deltaMs)} ${if (isUnderGoal) underSuffix else overSuffix}"

    Surface(
        color = container,
        shape = RoundedCornerShape(999.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = content,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun ChartCard(
    title: String,
    subtitle: String,
    caption: String?,
    content: @Composable () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = typography.labelMedium,
                    color = colorScheme.onSurfaceVariant,
                )
            }

            content()

            if (caption != null) {
                Text(
                    text = caption,
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DailyHighlightsGrid(report: DailyStatsReport) {
    val peakHourTitle = report.peakHourIndex?.let { formatHourShort(it) } ?: "—"
    val peakHourSubtitle = if (report.peakHourIndex != null) {
        "${StatsChartScale.formatDurationMs(report.peakHourUsageMs)} in peak hour"
    } else {
        "No peak hour yet"
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HighlightMetricCard(
                icon = Icons.Rounded.TouchApp,
                label = "Restricted Opens",
                value = "${report.restrictedAppOpens}",
                subtitle = "${report.totalAppOpens} total opens today",
                modifier = Modifier.weight(1f),
            )
            HighlightMetricCard(
                icon = Icons.Rounded.Schedule,
                label = "Peak Hour",
                value = peakHourTitle,
                subtitle = peakHourSubtitle,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HighlightMetricCard(
                icon = Icons.Rounded.Shield,
                label = "Beast Mode Today",
                value = "${report.beastModeSessionsCompleted}",
                subtitle = if (report.beastModeSessionsCompleted == 1) "session completed" else "sessions completed",
                modifier = Modifier.weight(1f),
            )
            HighlightMetricCard(
                icon = Icons.Rounded.LocalFireDepartment,
                label = "Current Streak",
                value = "${report.currentStreak}d",
                subtitle = if (report.todaySettledXp > 0) "+${report.todaySettledXp} XP settled" else "Settled nightly at 23:55",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PeriodHighlightsGrid(report: PeriodStatsReport) {
    val bestValue = report.bestDay?.let { StatsChartScale.formatDurationMs(it.screenTimeMs) } ?: "—"
    val bestSubtitle = report.bestDay?.date?.format(SHORT_DATE_FMT) ?: "No tracked days yet"

    val heaviestValue = report.heaviestDay?.let { StatsChartScale.formatDurationMs(it.screenTimeMs) } ?: "—"
    val heaviestSubtitle = report.heaviestDay?.date?.format(SHORT_DATE_FMT) ?: "No tracked days yet"

    val opensSubtitle = when {
        report.trackedOpenDaysCount > 0 -> "${report.totalOpens} opens tracked"
        else -> "Focus sessions completed"
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HighlightMetricCard(
                icon = Icons.AutoMirrored.Rounded.TrendingDown,
                label = "Best Day",
                value = bestValue,
                subtitle = bestSubtitle,
                modifier = Modifier.weight(1f),
            )
            HighlightMetricCard(
                icon = Icons.AutoMirrored.Rounded.TrendingUp,
                label = "Heaviest Day",
                value = heaviestValue,
                subtitle = heaviestSubtitle,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HighlightMetricCard(
                icon = Icons.Rounded.Shield,
                label = "Beast Mode",
                value = "${report.beastModeSessionsInPeriod}",
                subtitle = opensSubtitle,
                modifier = Modifier.weight(1f),
            )
            HighlightMetricCard(
                icon = Icons.Rounded.Stars,
                label = "XP Earned",
                value = "+${report.xpEarnedInPeriod}",
                subtitle = "Streak: ${report.currentStreak}d • Best: ${report.bestStreakInPeriod}d",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun HighlightMetricCard(
    icon: ImageVector,
    label: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

    ElevatedCard(
        modifier = modifier,
        colors = CardDefaults.elevatedCardColors(
            containerColor = colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = label,
                    style = typography.labelLarge,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = value,
                style = typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TopAppsCard(
    title: String,
    apps: List<RankedAppUsage>,
    appIcons: Map<String, android.graphics.drawable.Drawable?>,
    showAll: Boolean,
    onToggleShowAll: () -> Unit,
    emptyMessage: String,
) {
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val visibleApps = if (showAll) apps else apps.take(DEFAULT_TOP_APPS_LIMIT)

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = title,
                        style = typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                    )
                }

                if (apps.size > DEFAULT_TOP_APPS_LIMIT) {
                    TextButton(onClick = onToggleShowAll) {
                        Text(if (showAll) "Show less" else "Show all (${apps.size})")
                    }
                }
            }

            if (visibleApps.isEmpty()) {
                Text(
                    text = emptyMessage,
                    style = typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                )
            } else {
                visibleApps.forEachIndexed { index, app ->
                    RankedAppRow(
                        rank = index + 1,
                        app = app,
                        icon = appIcons[app.packageName],
                    )
                    if (index < visibleApps.lastIndex) {
                        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}

@Composable
private fun RankedAppRow(
    rank: Int,
    app: RankedAppUsage,
    icon: android.graphics.drawable.Drawable?,
) {
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val iconBitmap = remember(app.packageName, icon) {
        runCatching { icon?.toBitmap(84, 84)?.asImageBitmap() }.getOrNull()
    }
    val barColor = if (app.isOverLimitToday) colorScheme.error else colorScheme.primary

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "$rank.",
                style = typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurfaceVariant,
            )
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = app.appLabel,
                    modifier = Modifier.size(34.dp),
                )
            } else {
                Box(
                    modifier = Modifier.size(34.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = app.appLabel,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = app.appLabel,
                        style = typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (app.isRestricted) {
                        Surface(
                            color = if (app.isOverLimitToday) {
                                colorScheme.errorContainer
                            } else {
                                colorScheme.secondaryContainer
                            },
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = if (app.isOverLimitToday) "Over limit" else "Restricted",
                                style = typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = if (app.isOverLimitToday) {
                                    colorScheme.onErrorContainer
                                } else {
                                    colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                val secondaryParts = buildList {
                    if (app.hasTrackedOpens) {
                        add("${app.openCount} opens")
                    }
                    add("${(app.shareOfPeriodFraction * 100f).roundToInt()}% of total")
                }
                Text(
                    text = secondaryParts.joinToString(" • "),
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = StatsChartScale.formatDurationMs(app.foregroundTimeMs),
                style = typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (app.isOverLimitToday) colorScheme.error else colorScheme.onSurface,
            )
        }

        LinearProgressIndicator(
            progress = { app.relativeToTopAppFraction.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            color = barColor,
            trackColor = colorScheme.surfaceVariant,
        )
    }
}

private fun buildPeriodHistoryCaption(report: PeriodStatsReport): String? {
    if (!report.hasAnyUsage) {
        return "No recorded usage in this ${report.timeframe.label.lowercase(Locale.US)} window yet."
    }
    return when {
        report.osBackfillDaysCount > 0 && report.trackedDaysCount < report.windowDays ->
            "Showing ${report.trackedDaysCount} of ${report.windowDays} days • Includes Android usage history (XP & opens tracked from install)."
        report.osBackfillDaysCount > 0 ->
            "Includes Android usage history prior to install • Open counts & XP tracked from install."
        report.trackedDaysCount < report.windowDays ->
            "Showing ${report.trackedDaysCount} tracked day${if (report.trackedDaysCount == 1) "" else "s"} so far."
        else -> null
    }
}

private fun formatHourShort(hour: Int): String = when (hour) {
    0 -> "12 AM"
    12 -> "12 PM"
    in 1..11 -> "$hour AM"
    else -> "${hour - 12} PM"
}
