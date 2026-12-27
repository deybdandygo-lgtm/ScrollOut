package com.personal.LessScreen.ui.apps

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personal.LessScreen.ui.components.ScrollOutCard
import com.personal.LessScreen.ui.theme.tabular
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppLimitBottomSheet(
    item: AppListItemUi,
    isLocked: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        isEnabled: Boolean,
        dailyLimitMinutes: Int?,
        perOpenLimitMinutes: Int?,
        maxDailyOpens: Int?,
        blockInBeastMode: Boolean,
    ) -> Unit,
    onRemove: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colorScheme = MaterialTheme.colorScheme

    // Default to enabled when configuring a new app so time & open-count controls are immediately interactive.
    var isEnabled by remember(item.packageName) { mutableStateOf(true) }
    var hasTimeLimit by remember(item.packageName) {
        mutableStateOf(item.dailyLimitMinutes != null || (!item.isRestricted && item.perOpenLimitMinutes == null))
    }
    var limitMinutes by remember(item.packageName) {
        mutableIntStateOf(item.dailyLimitMinutes ?: 30)
    }
    var hasPerOpenLimit by remember(item.packageName) {
        mutableStateOf(item.perOpenLimitMinutes != null)
    }
    var perOpenMinutes by remember(item.packageName) {
        mutableIntStateOf(item.perOpenLimitMinutes ?: 5)
    }
    var hasOpenLimit by remember(item.packageName) {
        mutableStateOf(item.maxDailyOpens != null)
    }
    var maxOpens by remember(item.packageName) {
        mutableIntStateOf(item.maxDailyOpens ?: 10)
    }
    var blockInBeastMode by remember(item.packageName) {
        mutableStateOf(if (item.isRestricted) item.blockInBeastMode else true)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.appLabel,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${item.usedMinutesToday}m used • ${item.opensToday} opens today",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = colorScheme.onSurfaceVariant,
                )
            }

            if (isLocked) {
                ScrollOutCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = colorScheme.errorContainer,
                    borderColor = colorScheme.error.copy(alpha = 0.35f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = colorScheme.onErrorContainer,
                        )
                        Text(
                            text = "Beast Mode is active. Limits are read-only until the timer ends.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Enable Restriction",
                    style = MaterialTheme.typography.titleMedium,
                )
                Switch(
                    checked = isEnabled,
                    onCheckedChange = { isEnabled = it },
                    enabled = !isLocked,
                )
            }

            HorizontalDivider(color = colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Daily Time Limit", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = if (hasTimeLimit) formatMinutes(limitMinutes) else "No daily time cap",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = hasTimeLimit,
                    onCheckedChange = { hasTimeLimit = it },
                    enabled = !isLocked && isEnabled,
                )
            }

            AnimatedVisibility(
                visible = hasTimeLimit,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 45, 60).forEach { preset ->
                            FilterChip(
                                selected = limitMinutes == preset,
                                onClick = { limitMinutes = preset },
                                enabled = !isLocked && isEnabled,
                                label = {
                                    Text(
                                        text = "${preset}m",
                                        style = MaterialTheme.typography.labelMedium.tabular(),
                                    )
                                },
                            )
                        }
                    }

                    Slider(
                        value = limitMinutes.toFloat(),
                        onValueChange = { raw ->
                            limitMinutes = ((raw / 5f).roundToInt() * 5).coerceIn(5, 180)
                        },
                        valueRange = 5f..180f,
                        steps = 34,
                        enabled = !isLocked && isEnabled,
                    )
                }
            }

            HorizontalDivider(color = colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Time Limit Per Open", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = if (hasPerOpenLimit) "Max ${perOpenMinutes}m per open" else "No per-open limit",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = hasPerOpenLimit,
                    onCheckedChange = { hasPerOpenLimit = it },
                    enabled = !isLocked && isEnabled,
                )
            }

            AnimatedVisibility(
                visible = hasPerOpenLimit,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 3, 5, 10, 15, 30).forEach { preset ->
                            FilterChip(
                                selected = perOpenMinutes == preset,
                                onClick = { perOpenMinutes = preset },
                                enabled = !isLocked && isEnabled,
                                label = {
                                    Text(
                                        text = "${preset}m",
                                        style = MaterialTheme.typography.labelMedium.tabular(),
                                    )
                                },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Minutes per session", style = MaterialTheme.typography.bodyMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilledTonalIconButton(
                                onClick = { perOpenMinutes = (perOpenMinutes - 1).coerceAtLeast(1) },
                                enabled = !isLocked && isEnabled && perOpenMinutes > 1,
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease session minutes")
                            }
                            Text(
                                text = "${perOpenMinutes}m",
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                            FilledTonalIconButton(
                                onClick = { perOpenMinutes = (perOpenMinutes + 1).coerceAtMost(60) },
                                enabled = !isLocked && isEnabled && perOpenMinutes < 60,
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase session minutes")
                            }
                        }
                    }

                    Slider(
                        value = perOpenMinutes.toFloat(),
                        onValueChange = { raw ->
                            perOpenMinutes = raw.roundToInt().coerceIn(1, 60)
                        },
                        valueRange = 1f..60f,
                        steps = 58,
                        enabled = !isLocked && isEnabled,
                    )
                }
            }

            HorizontalDivider(color = colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Daily Open-Count Cap", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = if (hasOpenLimit) "Max $maxOpens opens/day" else "Unlimited opens",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = hasOpenLimit,
                    onCheckedChange = { hasOpenLimit = it },
                    enabled = !isLocked && isEnabled,
                )
            }

            AnimatedVisibility(
                visible = hasOpenLimit,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Maximum daily opens", style = MaterialTheme.typography.bodyMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(
                            onClick = { maxOpens = (maxOpens - 1).coerceAtLeast(1) },
                            enabled = !isLocked && isEnabled && maxOpens > 1,
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease opens")
                        }
                        Text(
                            text = maxOpens.toString(),
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        FilledTonalIconButton(
                            onClick = { maxOpens = (maxOpens + 1).coerceAtMost(50) },
                            enabled = !isLocked && isEnabled && maxOpens < 50,
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase opens")
                        }
                    }
                }
            }

            HorizontalDivider(color = colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Block during Beast Mode", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "Immediately blocked for the entire strict focus session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = blockInBeastMode,
                    onCheckedChange = { blockInBeastMode = it },
                    enabled = !isLocked && isEnabled,
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (item.isRestricted) {
                    OutlinedButton(
                        onClick = {
                            onRemove()
                            onDismiss()
                        },
                        enabled = !isLocked,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Remove")
                    }
                }
                Button(
                    onClick = {
                        onSave(
                            isEnabled,
                            if (hasTimeLimit) limitMinutes else null,
                            if (hasPerOpenLimit) perOpenMinutes else null,
                            if (hasOpenLimit) maxOpens else null,
                            blockInBeastMode,
                        )
                        onDismiss()
                    },
                    enabled = !isLocked,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save Limit")
                }
            }
        }
    }
}

private fun formatMinutes(minutes: Int): String {
    val hrs = minutes / 60
    val mins = minutes % 60
    return when {
        hrs == 0 -> "${mins}m"
        mins == 0 -> "${hrs}h"
        else -> "${hrs}h ${mins}m"
    }
}
