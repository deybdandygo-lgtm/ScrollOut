package com.personal.LessScreen.ui.apps

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.LessScreen.core.blocker.BeastModeUiState
import com.personal.LessScreen.ui.components.ScrollOutCard
import com.personal.LessScreen.ui.components.ScrollOutStatusPill
import com.personal.LessScreen.ui.theme.tabular
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(
    viewModel: AppsViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colorScheme = MaterialTheme.colorScheme
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    var editingApp by remember { mutableStateOf<AppListItemUi?>(null) }
    var showBeastModeDialog by remember { mutableStateOf(false) }
    var showCancelBeastModeDialog by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshUsage()
    }

    LaunchedEffect(uiState.lockedMessage) {
        val message = uiState.lockedMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearLockedMessage()
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colorScheme.background,
                    scrolledContainerColor = colorScheme.surfaceContainerLowest,
                    titleContentColor = colorScheme.onSurface,
                ),
                title = {
                    Text(
                        text = "Apps & Limits",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    FilledTonalButton(
                        onClick = { showBeastModeDialog = true },
                        modifier = Modifier.padding(end = 12.dp),
                        colors = if (uiState.beastModeState.isActive) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.errorContainer,
                                contentColor = colorScheme.onErrorContainer,
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer,
                            )
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (uiState.beastModeState.isActive) "Extend" else "Beast Mode")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            AnimatedVisibility(
                visible = uiState.beastModeState.isActive,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                BeastModeLockBanner(
                    state = uiState.beastModeState,
                    onCancelClick = { showCancelBeastModeDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                placeholder = { Text("Search installed apps...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = colorScheme.surfaceContainerLowest,
                    focusedBorderColor = colorScheme.primary,
                    unfocusedBorderColor = colorScheme.outlineVariant,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = uiState.filter == AppFilter.ALL,
                        onClick = { viewModel.onFilterChange(AppFilter.ALL) },
                        label = { Text("All") },
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.filter == AppFilter.RESTRICTED,
                        onClick = { viewModel.onFilterChange(AppFilter.RESTRICTED) },
                        label = {
                            Text(
                                text = "Restricted (${uiState.restrictedCount})",
                                style = MaterialTheme.typography.labelLarge.tabular(),
                            )
                        },
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.filter == AppFilter.BEAST_MODE,
                        onClick = { viewModel.onFilterChange(AppFilter.BEAST_MODE) },
                        label = {
                            Text(
                                text = "Beast Mode (${uiState.beastModeAppCount})",
                                style = MaterialTheme.typography.labelLarge.tabular(),
                            )
                        },
                    )
                }
            }

            if (uiState.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = colorScheme.primary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(uiState.items, key = { it.packageName }) { item ->
                        AppLimitRow(
                            item = item,
                            isLocked = uiState.beastModeState.isActive,
                            onRowClick = { editingApp = item },
                            onToggle = { enabled -> viewModel.toggleQuickRestrict(item, enabled) },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = colorScheme.outlineVariant.copy(alpha = 0.65f),
                        )
                    }
                }
            }
        }
    }

    editingApp?.let { target ->
        AppLimitBottomSheet(
            item = target,
            isLocked = uiState.beastModeState.isActive,
            onDismiss = { editingApp = null },
            onSave = { enabled, dailyMins, perOpenMins, maxOpens, blockInBeast ->
                viewModel.saveAppLimit(target, enabled, dailyMins, perOpenMins, maxOpens, blockInBeast)
            },
            onRemove = { viewModel.removeAppLimit(target.packageName) },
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
private fun BeastModeLockBanner(
    state: BeastModeUiState,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val countdown = formatCountdown(state.remainingMs)
    val unlockClock = remember(state.endEpochMs) {
        Instant.ofEpochMilli(state.endEpochMs)
            .atZone(ZoneId.systemDefault())
            .toLocalTime()
            .format(DateTimeFormatter.ofPattern("HH:mm"))
    }
    ScrollOutCard(
        modifier = modifier,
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
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = colorScheme.onErrorContainer,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Beast Mode Active • $countdown left",
                    style = MaterialTheme.typography.titleSmall.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onErrorContainer,
                )
                Text(
                    text = "Settings & limit editing are locked until $unlockClock.",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = colorScheme.onErrorContainer,
                )
            }
            TextButton(onClick = onCancelClick) {
                Text(
                    text = "Cancel",
                    color = colorScheme.onErrorContainer,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppLimitRow(
    item: AppListItemUi,
    isLocked: Boolean,
    onRowClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val iconBitmap = remember(item.packageName, item.icon) {
        runCatching { item.icon?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onRowClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = item.appLabel,
                modifier = Modifier.size(42.dp),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = item.appLabel,
                modifier = Modifier.size(42.dp),
                tint = colorScheme.onSurfaceVariant,
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = item.appLabel,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${item.usedMinutesToday}m • ${item.opensToday} opens today",
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = colorScheme.onSurfaceVariant,
            )
            if (item.isRestricted) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    item.dailyLimitMinutes?.let { mins ->
                        ScrollOutStatusPill(
                            text = "${item.usedMinutesToday} / ${mins}m",
                            containerColor = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer,
                            tabularNumerals = true,
                        )
                    }
                    item.perOpenLimitMinutes?.let { perOpen ->
                        ScrollOutStatusPill(
                            text = "${perOpen}m / open",
                            containerColor = colorScheme.surfaceVariant,
                            contentColor = colorScheme.onSurfaceVariant,
                            tabularNumerals = true,
                        )
                    }
                    item.maxDailyOpens?.let { opens ->
                        ScrollOutStatusPill(
                            text = "${item.opensToday} / $opens opens",
                            containerColor = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer,
                            tabularNumerals = true,
                        )
                    }
                    if (item.blockInBeastMode) {
                        ScrollOutStatusPill(
                            text = "Beast",
                            containerColor = colorScheme.errorContainer,
                            contentColor = colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        }

        Switch(
            checked = item.isRestricted,
            onCheckedChange = onToggle,
            enabled = !isLocked,
        )
    }
}

private fun formatCountdown(remainingMs: Long): String {
    val totalSeconds = (remainingMs / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
