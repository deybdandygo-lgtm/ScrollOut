package com.personal.LessScreen.core.blocker

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.personal.LessScreen.LessScreenApp
import com.personal.LessScreen.MainActivity
import com.personal.LessScreen.ui.theme.LessScreenTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class ShieldDisplayState(
    val blockedPackageName: String = "",
    val appLabel: String = "",
    val title: String = "Stay Present",
    val reasonText: String = "This app is currently paused to protect your focus.",
    val streakDays: Int = -1,
    val level: Int = 0,
    val levelTitle: String = "",
)

class ShieldActivity : ComponentActivity() {

    private var displayState by mutableStateOf(ShieldDisplayState())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        displayState = parseIntent(intent)

        setContent {
            LessScreenTheme {
                LaunchedEffect(Unit) {
                    val summary = runCatching {
                        (applicationContext as LessScreenApp).container.statsRepository.getCurrentStreakAndLevel()
                    }.getOrNull()
                    if (summary != null) {
                        displayState = displayState.copy(
                            streakDays = if (displayState.streakDays >= 0) {
                                displayState.streakDays
                            } else {
                                summary.currentStreak
                            },
                            level = summary.levelProgress.level,
                            levelTitle = summary.levelProgress.title,
                        )
                    }
                }
                BackHandler(enabled = true) {
                    navigateHome()
                }
                ShieldScreen(
                    state = displayState,
                    onReturnHome = ::navigateHome,
                    onOpenLessScreen = ::openMainApp,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        displayState = parseIntent(intent)
    }

    private fun navigateHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    private fun openMainApp() {
        val mainIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        startActivity(mainIntent)
        finish()
    }

    private fun parseIntent(intent: Intent?): ShieldDisplayState {
        val pkg = intent?.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        val label = resolveAppLabel(pkg)
        val reasonType = intent?.getStringExtra(EXTRA_REASON_TYPE).orEmpty()
        val used = intent?.getIntExtra(EXTRA_USED_VALUE, 0) ?: 0
        val limit = intent?.getIntExtra(EXTRA_LIMIT_VALUE, 0) ?: 0
        val remainingOpens = intent?.getIntExtra(EXTRA_REMAINING_OPENS, -1) ?: -1
        val endMs = intent?.getLongExtra(EXTRA_BEAST_MODE_END_MS, 0L) ?: 0L
        val streak = intent?.getIntExtra(EXTRA_STREAK_DAYS, -1) ?: -1

        val (title, reason) = when (reasonType) {
            REASON_DAILY_TIME -> "Time's Up for $label" to
                "You've used ${used}m of your ${limit}m daily limit."
            REASON_PER_OPEN_TIME -> "Session Limit Reached" to when {
                remainingOpens > 0 ->
                    "Your ${limit}m session for $label has ended. You have $remainingOpens open${if (remainingOpens == 1) "" else "s"} left today."
                remainingOpens == 0 ->
                    "Your ${limit}m session for $label has ended. You have no opens left today."
                else ->
                    "Your ${limit}m per-open session for $label has ended. Close the app and stay present."
            }
            REASON_OPEN_COUNT -> "Open Limit Reached" to
                "$label was opened $used times today (limit: $limit)."
            REASON_BEAST_MODE -> "Beast Mode Active" to
                "$label is locked until ${formatTime(endMs)}."
            REASON_BEAST_SETTINGS -> "Settings Locked" to
                "Beast Mode is protecting your limits until ${formatTime(endMs)}."
            else -> "Stay Present" to
                "$label is paused by LessScreen."
        }

        return ShieldDisplayState(
            blockedPackageName = pkg,
            appLabel = label,
            title = title,
            reasonText = reason,
            streakDays = streak,
        )
    }

    private fun resolveAppLabel(packageName: String): String {
        if (packageName.isBlank()) return "This app"
        return runCatching {
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        }.getOrDefault(packageName)
    }

    private fun formatTime(epochMs: Long): String {
        if (epochMs <= 0L) return "session end"
        return runCatching {
            val time = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalTime()
            time.format(DateTimeFormatter.ofPattern("HH:mm"))
        }.getOrDefault("session end")
    }

    companion object {
        private const val EXTRA_PACKAGE_NAME = "extra_package_name"
        private const val EXTRA_REASON_TYPE = "extra_reason_type"
        private const val EXTRA_USED_VALUE = "extra_used_value"
        private const val EXTRA_LIMIT_VALUE = "extra_limit_value"
        private const val EXTRA_REMAINING_OPENS = "extra_remaining_opens"
        private const val EXTRA_BEAST_MODE_END_MS = "extra_beast_mode_end_ms"
        private const val EXTRA_STREAK_DAYS = "extra_streak_days"

        private const val REASON_DAILY_TIME = "daily_time"
        private const val REASON_PER_OPEN_TIME = "per_open_time"
        private const val REASON_OPEN_COUNT = "open_count"
        private const val REASON_BEAST_MODE = "beast_mode"
        private const val REASON_BEAST_SETTINGS = "beast_settings"

        fun createIntent(
            context: Context,
            packageName: String,
            reason: BlockReason,
            streakDays: Int = -1,
        ): Intent = Intent(context, ShieldActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            putExtra(EXTRA_PACKAGE_NAME, packageName)
            putExtra(EXTRA_STREAK_DAYS, streakDays)
            when (reason) {
                is BlockReason.DailyTimeLimitReached -> {
                    putExtra(EXTRA_REASON_TYPE, REASON_DAILY_TIME)
                    putExtra(EXTRA_USED_VALUE, reason.usedMinutes)
                    putExtra(EXTRA_LIMIT_VALUE, reason.limitMinutes)
                }
                is BlockReason.PerOpenTimeLimitReached -> {
                    putExtra(EXTRA_REASON_TYPE, REASON_PER_OPEN_TIME)
                    putExtra(EXTRA_LIMIT_VALUE, reason.sessionLimitMinutes)
                    putExtra(EXTRA_USED_VALUE, reason.opensUsedToday)
                    val remainingOpens = reason.maxDailyOpens?.let {
                        (it - reason.opensUsedToday).coerceAtLeast(0)
                    } ?: -1
                    putExtra(EXTRA_REMAINING_OPENS, remainingOpens)
                }
                is BlockReason.OpenCountLimitReached -> {
                    putExtra(EXTRA_REASON_TYPE, REASON_OPEN_COUNT)
                    putExtra(EXTRA_USED_VALUE, reason.opensUsed)
                    putExtra(EXTRA_LIMIT_VALUE, reason.maxOpens)
                }
                is BlockReason.BeastModeActive -> {
                    putExtra(EXTRA_REASON_TYPE, REASON_BEAST_MODE)
                    putExtra(EXTRA_BEAST_MODE_END_MS, reason.endEpochMs)
                }
                is BlockReason.BeastModeSettingsLocked -> {
                    putExtra(EXTRA_REASON_TYPE, REASON_BEAST_SETTINGS)
                    putExtra(EXTRA_BEAST_MODE_END_MS, reason.endEpochMs)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShieldScreen(
    state: ShieldDisplayState,
    onReturnHome: () -> Unit,
    onOpenLessScreen: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 48.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(72.dp),
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = state.title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = state.reasonText,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (state.streakDays >= 0 || state.level > 0) {
                Spacer(modifier = Modifier.height(20.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    if (state.streakDays >= 0) {
                        AssistChip(
                            onClick = {},
                            label = { Text("${state.streakDays}-day streak") },
                        )
                    }
                    if (state.level > 0) {
                        AssistChip(
                            onClick = {},
                            label = {
                                val suffix = if (state.levelTitle.isNotBlank()) " • ${state.levelTitle}" else ""
                                Text("Lv. ${state.level}$suffix")
                            },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(36.dp))
            Button(
                onClick = onReturnHome,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Return Home")
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onOpenLessScreen,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Open LessScreen")
            }
        }
    }
}
