package com.personal.LessScreen.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personal.LessScreen.data.local.entity.DailyXpRecordEntity
import com.personal.LessScreen.ui.components.ScrollOutCard
import com.personal.LessScreen.ui.components.ScrollOutStatusPill
import com.personal.LessScreen.ui.theme.LessScreenThemeTokens
import com.personal.LessScreen.ui.theme.tabular

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YesterdayReviewCard(
    record: DailyXpRecordEntity,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accents = LessScreenThemeTokens.accents
    val colorScheme = MaterialTheme.colorScheme
    val totalMinutes = (record.totalScreenTimeMs / 60_000L).toInt()
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    val formattedTime = if (hours > 0) "${hours}h ${mins}m" else "${mins}m"

    val goalHours = record.dailyGoalMinutes / 60
    val goalMins = record.dailyGoalMinutes % 60
    val formattedGoal = if (goalHours > 0) "${goalHours}h ${goalMins}m" else "${goalMins}m"

    ScrollOutCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = colorScheme.secondaryContainer.copy(alpha = 0.55f),
        borderColor = colorScheme.primary.copy(alpha = 0.22f),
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(accents.xp.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = accents.xp,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = "Yesterday's Review",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Dismiss")
                }
            }

            Text(
                text = "Screen time: $formattedTime / $formattedGoal goal • ${if (record.metScreenTimeGoal) "Goal met" else "Over goal"}",
                style = MaterialTheme.typography.bodyMedium.tabular(),
                color = colorScheme.onSurface,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ScrollOutStatusPill(
                    text = "+${record.xpEarned} XP",
                    containerColor = colorScheme.primaryContainer,
                    contentColor = colorScheme.onPrimaryContainer,
                    tabularNumerals = true,
                )
                ScrollOutStatusPill(
                    text = "${record.restrictedAppsKeptUnderLimit}/${record.restrictedAppsTotal} limits met",
                    containerColor = colorScheme.surfaceContainerLowest,
                    contentColor = colorScheme.onSurface,
                    borderColor = colorScheme.outlineVariant,
                    tabularNumerals = true,
                )
                ScrollOutStatusPill(
                    text = "${record.streakAfterDay}d streak",
                    containerColor = colorScheme.surfaceContainerLowest,
                    contentColor = colorScheme.onSurface,
                    borderColor = colorScheme.outlineVariant,
                    tabularNumerals = true,
                )
            }
        }
    }
}
