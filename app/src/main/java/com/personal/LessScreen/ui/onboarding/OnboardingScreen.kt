package com.personal.LessScreen.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.LessScreen.ui.components.ScrollOutCard
import com.personal.LessScreen.ui.components.ScrollOutLogoBadge
import com.personal.LessScreen.ui.components.ScrollOutStatusPill

@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val permissionState by viewModel.permissionState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var askedNotificationPermission by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshPermissions()
        if (!granted && askedNotificationPermission) {
            // If denied permanently on subsequent taps, let user open notification settings directly.
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ScrollOutLogoBadge(size = 52.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Welcome to ScrollOut",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Calm, offline focus protection",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Text(
            text = "100% offline, no accounts, no tracking. Grant the permissions below so ScrollOut can measure screen time and pause distracting apps.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        PermissionStepCard(
            stepNumber = 1,
            title = "Usage Access",
            isRequired = true,
            badgeText = "Required",
            description = "Reads daily foreground time and app open counts locally using Android UsageStatsManager.",
            icon = Icons.Rounded.QueryStats,
            isGranted = permissionState.hasUsageStats,
            buttonText = "Grant Usage Access",
            onClick = {
                launchSettingsSafe(
                    context = context,
                    primary = viewModel.createUsageAccessIntent(),
                    fallback = viewModel.createUsageAccessFallbackIntent(),
                )
            },
        )

        PermissionStepCard(
            stepNumber = 2,
            title = "App Blocker Service",
            isRequired = true,
            badgeText = "Required",
            description = "Detects only when an app window changes (canRetrieveWindowContent is disabled; screen text is never read). If sideloaded on Android 13+, tap 'Allow restricted settings' in App Info first.",
            icon = Icons.Rounded.AccessibilityNew,
            isGranted = permissionState.hasAccessibilityService,
            buttonText = "Enable Accessibility Service",
            onClick = {
                launchSettingsSafe(context, viewModel.createAccessibilityIntent())
            },
        )

        PermissionStepCard(
            stepNumber = 3,
            title = "Display Over Other Apps",
            isRequired = false,
            badgeText = "Recommended",
            description = "Helps the full-screen Shield launch reliably on Android 14+. If skipped, ScrollOut still dismisses blocked apps to your Home screen.",
            icon = Icons.Rounded.Layers,
            isGranted = permissionState.hasOverlayPermission,
            buttonText = "Allow Display Over Apps",
            onClick = {
                launchSettingsSafe(context, viewModel.createOverlayIntent())
            },
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            PermissionStepCard(
                stepNumber = 4,
                title = "Live Session Notifications",
                isRequired = false,
                badgeText = "Recommended",
                description = "Shows a quiet status-bar timer while a restricted app is open so you can see remaining session time and opens at a glance. Blocking still works if skipped.",
                icon = Icons.Rounded.NotificationsActive,
                isGranted = permissionState.hasNotificationPermission,
                buttonText = if (askedNotificationPermission) "Open Notification Settings" else "Allow Notifications",
                onClick = {
                    if (!askedNotificationPermission) {
                        askedNotificationPermission = true
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        launchSettingsSafe(
                            context = context,
                            primary = viewModel.createNotificationSettingsIntent(),
                            fallback = viewModel.createAppDetailsSettingsIntent(),
                        )
                    }
                },
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = onContinue,
            enabled = permissionState.corePermissionsGranted,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            Text(
                if (permissionState.corePermissionsGranted) {
                    "Continue"
                } else {
                    "Grant Required Permissions to Continue"
                }
            )
        }
    }
}

@Composable
private fun PermissionStepCard(
    stepNumber: Int,
    title: String,
    isRequired: Boolean,
    badgeText: String,
    description: String,
    icon: ImageVector,
    isGranted: Boolean,
    buttonText: String,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme

    ScrollOutCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (isGranted) {
            colorScheme.secondaryContainer.copy(alpha = 0.55f)
        } else {
            colorScheme.surfaceContainerLow
        },
        borderColor = if (isGranted) {
            colorScheme.primary.copy(alpha = 0.28f)
        } else {
            colorScheme.outlineVariant
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = "$stepNumber. $title",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                if (isGranted) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Granted",
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Active",
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                } else {
                    ScrollOutStatusPill(
                        text = badgeText,
                        containerColor = if (isRequired) {
                            colorScheme.primaryContainer
                        } else {
                            colorScheme.surfaceVariant
                        },
                        contentColor = if (isRequired) {
                            colorScheme.onPrimaryContainer
                        } else {
                            colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
            )

            if (!isGranted) {
                OutlinedButton(
                    onClick = onClick,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(buttonText)
                }
            }
        }
    }
}

private fun launchSettingsSafe(
    context: Context,
    primary: Intent,
    fallback: Intent? = null,
) {
    val launched = runCatching { context.startActivity(primary) }.isSuccess
    if (!launched && fallback != null) {
        runCatching { context.startActivity(fallback) }
    }
}
