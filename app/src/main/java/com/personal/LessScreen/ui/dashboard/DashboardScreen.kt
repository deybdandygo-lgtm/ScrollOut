package com.personal.LessScreen.ui.dashboard

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.LessScreen.data.preferences.ThemeMode
import com.personal.LessScreen.data.repository.AppUsageProgressUi
import com.personal.LessScreen.ui.apps.BeastModeDialog
import com.personal.LessScreen.ui.apps.CancelBeastModeDialog
import com.personal.LessScreen.ui.components.ScrollOutCard
import com.personal.LessScreen.ui.components.ScrollOutLogoBadge
import com.personal.LessScreen.ui.components.ScrollOutStatusPill
import com.personal.LessScreen.ui.theme.LessScreenThemeTokens
import com.personal.LessScreen.ui.theme.tabular
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onFixPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val data = uiState.dashboardData
    val accents = LessScreenThemeTokens.accents
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    var showGoalDialog by remember { mutableStateOf(false) }
    var showBeastModeDialog by remember { mutableStateOf(false) }
    var showCancelBeastModeDialog by remember { mutableStateOf(false) }
    var showThemeMenu by remember { mutableStateOf(false) }
    var notificationBannerDismissed by rememberSaveable { mutableStateOf(false) }
    var askedNotificationOnce by rememberSaveable { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissions()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colorScheme.background,
                    scrolledContainerColor = colorScheme.surfaceContainerLowest,
                    titleContentColor = colorScheme.onSurface,
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ScrollOutLogoBadge(size = 28.dp)
                        Text(
                            text = "ScrollOut",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
                actions = {
                    Box {
                        val modeIcon = when (themeMode) {
                            ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                            ThemeMode.LIGHT -> Icons.Rounded.LightMode
                            ThemeMode.DARK -> Icons.Rounded.DarkMode
                        }
                        IconButton(onClick = { showThemeMenu = true }) {
                            Icon(
                                imageVector = modeIcon,
                                contentDescription = "Theme: ${themeMode.label}",
                                tint = colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(
                            expanded = showThemeMenu,
                            onDismissRequest = { showThemeMenu = false },
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                val itemIcon = when (mode) {
                                    ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                                    ThemeMode.LIGHT -> Icons.Rounded.LightMode
                                    ThemeMode.DARK -> Icons.Rounded.DarkMode
                                }
                                DropdownMenuItem(
                                    text = { Text(mode.label) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = itemIcon,
                                            contentDescription = null,
                                        )
                                    },
                                    trailingIcon = if (themeMode == mode) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected",
                                                tint = colorScheme.primary,
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        viewModel.setThemeMode(mode)
                                        showThemeMenu = false
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (!uiState.permissionState.corePermissionsGranted) {
                    item(key = "permission_warning") {
                        PermissionWarningBanner(onFixPermissions = onFixPermissions)
                    }
                }

                if (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !uiState.permissionState.hasNotificationPermission &&
                    !notificationBannerDismissed
                ) {
                    item(key = "notification_permission_banner") {
                        NotificationPermissionBanner(
                            onEnable = {
                                if (!askedNotificationOnce) {
                                    askedNotificationOnce = true
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    val launched = runCatching {
                                        context.startActivity(viewModel.createNotificationSettingsIntent())
                                    }.isSuccess
                                    if (!launched) {
                                        runCatching {
                                            context.startActivity(viewModel.createAppDetailsSettingsIntent())
                                        }
                                    }
                                }
                            },
                            onDismiss = { notificationBannerDismissed = true },
                        )
                    }
                }

                data.yesterdayReview?.let { review ->
                    item(key = "yesterday_review") {
                        YesterdayReviewCard(
                            record = review,
                            onDismiss = { viewModel.dismissYesterdayReview(review.dateIso) },
                        )
                    }
                }

                item(key = "hero_screen_time") {
                    HeroScreenTimeCard(
                        totalScreenTimeMs = data.totalScreenTimeMs,
                        dailyGoalMinutes = data.dailyGoalMinutes,
                        progressFraction = data.goalProgressFraction,
                        onEditGoal = { showGoalDialog = true },
                    )
                }

                item(key = "gamification_strip") {
                    val animatedXpProgress by animateFloatAsState(
                        targetValue = data.levelProgress.progressFraction.coerceIn(0f, 1f),
                        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                        label = "xp_progress",
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ScrollOutCard(modifier = Modifier.weight(1f)) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(accents.streak.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = accents.streak,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Text(
                                        text = "Streak",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = "${data.currentStreak} day${if (data.currentStreak == 1) "" else "s"}",
                                    style = MaterialTheme.typography.headlineSmall.tabular(),
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (data.currentStreak > 0) "Stay under goal!" else "Meet today's goal",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        ScrollOutCard(modifier = Modifier.weight(1f)) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(accents.xp.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Stars,
                                            contentDescription = null,
                                            tint = accents.xp,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Text(
                                        text = "Level ${data.levelProgress.level}",
                                        style = MaterialTheme.typography.labelLarge.tabular(),
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = data.levelProgress.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                LinearProgressIndicator(
                                    progress = { animatedXpProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = accents.xp,
                                    trackColor = colorScheme.surfaceVariant,
                                    strokeCap = StrokeCap.Round,
                                )
                                Text(
                                    text = "${data.levelProgress.xpIntoCurrentLevel} / ${data.levelProgress.xpNeededForNextLevel} XP",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                item(key = "beast_mode_card") {
                    BeastModeCard(
                        beastModeState = uiState.beastModeState,
                        beastModeAppCount = uiState.beastModeAppCount,
                        onQuickStartMinutes = { mins -> viewModel.startBeastMode(mins) },
                        onOpenStartDialog = { showBeastModeDialog = true },
                        onRequestCancel = { showCancelBeastModeDialog = true },
                    )
                }

                item(key = "apps_header") {
                    Text(
                        text = "Today's App Limits & Usage",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                if (data.appProgressList.isEmpty()) {
                    item(key = "apps_empty") {
                        ScrollOutCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "No usage recorded yet today. Set app limits in the Apps tab to track progress here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    items(
                        items = data.appProgressList,
                        key = { it.packageName },
                    ) { app ->
                        AppUsageProgressRow(app = app)
                    }
                }

                item { Spacer(modifier = Modifier.height(12.dp)) }
            }
        }
    }

    if (showGoalDialog) {
        DailyGoalDialog(
            currentGoalMinutes = data.dailyGoalMinutes,
            onDismiss = { showGoalDialog = false },
            onSave = { mins -> viewModel.updateDailyGoal(mins) },
        )
    }

    if (showBeastModeDialog) {
        BeastModeDialog(
            beastModeAppCount = uiState.beastModeAppCount,
            onDismiss = { showBeastModeDialog = false },
            onConfirmStart = { mins -> viewModel.startBeastMode(mins) },
        )
    }

    if (showCancelBeastModeDialog) {
        CancelBeastModeDialog(
            onDismiss = { showCancelBeastModeDialog = false },
            onConfirmCancel = { viewModel.cancelBeastMode() },
        )
    }
}

@Composable
private fun NotificationPermissionBanner(
    onEnable: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    ScrollOutCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = colorScheme.secondaryContainer.copy(alpha = 0.7f),
        borderColor = colorScheme.primary.copy(alpha = 0.22f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = colorScheme.onSecondaryContainer,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Enable Live Session Timer",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSecondaryContainer,
                )
                Text(
                    text = "Allow notifications to see remaining session time in your status bar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSecondaryContainer,
                )
            }
            TextButton(onClick = onDismiss) {
                Text("Dismiss")
            }
            TextButton(onClick = onEnable) {
                Text("Enable", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PermissionWarningBanner(onFixPermissions: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    ScrollOutCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = colorScheme.errorContainer,
        borderColor = colorScheme.error.copy(alpha = 0.35f),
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
                    text = "Permissions Revoked",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onErrorContainer,
                )
                Text(
                    text = "Usage Access or Accessibility was disabled by Android.",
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
private fun HeroScreenTimeCard(
    totalScreenTimeMs: Long,
    dailyGoalMinutes: Int,
    progressFraction: Float,
    onEditGoal: () -> Unit,
) {
    val accents = LessScreenThemeTokens.accents
    val colorScheme = MaterialTheme.colorScheme
    val totalMinutes = (totalScreenTimeMs / 60_000L).toInt()
    val targetRingColor = when {
        progressFraction >= 1f -> colorScheme.error
        progressFraction >= 0.8f -> accents.warning
        else -> colorScheme.primary
    }
    val ringColor by animateColorAsState(
        targetValue = targetRingColor,
        animationSpec = tween(durationMillis = 320),
        label = "hero_ring_color",
    )
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "hero_ring_progress",
    )
    val trackColor = colorScheme.surfaceVariant

    ScrollOutCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(
                modifier = Modifier.size(106.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 10.dp.toPx()
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * animatedProgress,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                }
                Text(
                    text = "${(progressFraction * 100).roundToInt()}%",
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Today's Screen Time",
                        style = MaterialTheme.typography.labelLarge,
                        color = colorScheme.onSurfaceVariant,
                    )
                    IconButton(
                        onClick = onEditGoal,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit daily goal",
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Text(
                    text = formatDuration(totalMinutes),
                    style = MaterialTheme.typography.headlineMedium.tabular(),
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Goal: ${formatDuration(dailyGoalMinutes)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppUsageProgressRow(app: AppUsageProgressUi) {
    val accents = LessScreenThemeTokens.accents
    val colorScheme = MaterialTheme.colorScheme
    val iconBitmap = remember(app.packageName, app.icon) {
        runCatching { app.icon?.toBitmap(84, 84)?.asImageBitmap() }.getOrNull()
    }
    val barColor by animateColorAsState(
        targetValue = when {
            app.isOverLimit -> colorScheme.error
            app.maxProgressFraction >= 0.8f -> accents.warning
            else -> colorScheme.primary
        },
        animationSpec = tween(durationMillis = 280),
        label = "app_row_bar_color",
    )
    val animatedProgress by animateFloatAsState(
        targetValue = app.maxProgressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "app_row_progress",
    )

    ScrollOutCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = app.appLabel,
                        modifier = Modifier.size(38.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = app.appLabel,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(38.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.appLabel,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val timeText = if (app.dailyLimitMinutes != null) {
                        "${app.usedMinutes}m / ${app.dailyLimitMinutes}m"
                    } else {
                        "${app.usedMinutes}m today"
                    }
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = colorScheme.onSurfaceVariant,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    app.perOpenLimitMinutes?.let { perOpen ->
                        ScrollOutStatusPill(
                            text = "${perOpen}m / open",
                            containerColor = colorScheme.surfaceVariant,
                            contentColor = colorScheme.onSurfaceVariant,
                            tabularNumerals = true,
                        )
                    }
                    app.maxDailyOpens?.let { cap ->
                        ScrollOutStatusPill(
                            text = "${app.opensToday} / $cap opens",
                            containerColor = if (app.opensToday >= cap) {
                                colorScheme.errorContainer
                            } else {
                                colorScheme.secondaryContainer
                            },
                            contentColor = if (app.opensToday >= cap) {
                                colorScheme.onErrorContainer
                            } else {
                                colorScheme.onSecondaryContainer
                            },
                            tabularNumerals = true,
                        )
                    } ?: run {
                        Text(
                            text = "${app.opensToday} opens",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (app.dailyLimitMinutes != null || app.maxDailyOpens != null) {
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = barColor,
                    trackColor = colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailyGoalDialog(
    currentGoalMinutes: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit,
) {
    var goalMinutes by remember(currentGoalMinutes) { mutableIntStateOf(currentGoalMinutes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Daily Screen Time Goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Target: ${formatDuration(goalMinutes)}",
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(60, 90, 120, 180, 240).forEach { preset ->
                        FilterChip(
                            selected = goalMinutes == preset,
                            onClick = { goalMinutes = preset },
                            label = {
                                Text(
                                    text = formatDuration(preset),
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                )
                            },
                        )
                    }
                }
                Slider(
                    value = goalMinutes.toFloat(),
                    onValueChange = { raw ->
                        goalMinutes = ((raw / 15f).roundToInt() * 15).coerceIn(30, 480)
                    },
                    valueRange = 30f..480f,
                    steps = 29,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(goalMinutes)
                    onDismiss()
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

private fun formatDuration(totalMinutes: Int): String {
    val hrs = totalMinutes / 60
    val mins = totalMinutes % 60
    return when {
        hrs == 0 -> "${mins}m"
        mins == 0 -> "${hrs}h"
        else -> "${hrs}h ${mins}m"
    }
}
