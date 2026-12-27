package com.personal.LessScreen.ui.apps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.personal.LessScreen.ui.theme.tabular
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BeastModeDialog(
    beastModeAppCount: Int,
    onDismiss: () -> Unit,
    onConfirmStart: (durationMinutes: Int) -> Unit,
) {
    var selectedMinutes by remember { mutableIntStateOf(30) }
    val unlockTimeFormatted = remember(selectedMinutes) {
        val unlockEpochMs = System.currentTimeMillis() + selectedMinutes * 60_000L
        Instant.ofEpochMilli(unlockEpochMs)
            .atZone(ZoneId.systemDefault())
            .toLocalTime()
            .format(DateTimeFormatter.ofPattern("HH:mm"))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.LocalFireDepartment,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = { Text("Start Beast Mode") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Choose how long to lock distractions. Until $unlockTimeFormatted, Android Settings and ScrollOut limit editing will be locked, and $beastModeAppCount Beast-Mode app(s) will be blocked.",
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        15 to "15m",
                        30 to "30m",
                        60 to "1h",
                        90 to "1.5h",
                        120 to "2h",
                    ).forEach { (mins, label) ->
                        FilterChip(
                            selected = selectedMinutes == mins,
                            onClick = { selectedMinutes = mins },
                            label = { Text(label) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmStart(selectedMinutes)
                    onDismiss()
                }
            ) {
                Text(
                    text = "Lock Until $unlockTimeFormatted",
                    style = MaterialTheme.typography.labelLarge.tabular(),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
