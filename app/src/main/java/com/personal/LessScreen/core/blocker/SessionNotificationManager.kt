package com.personal.LessScreen.core.blocker

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.personal.LessScreen.MainActivity
import com.personal.LessScreen.R
import com.personal.LessScreen.core.permissions.PermissionHelper

/**
 * Manages the silent, ongoing status-bar notification while a restricted app is in the foreground.
 * Strictly decoupled from Jetpack Compose UI.
 */
class SessionNotificationManager(
    context: Context,
    private val permissionHelper: PermissionHelper,
) {

    private val appContext = context.applicationContext
    private val notificationManagerCompat = NotificationManagerCompat.from(appContext)
    private val contentPendingIntent: PendingIntent by lazy {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        PendingIntent.getActivity(
            appContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    init {
        ensureChannel()
    }

    @SuppressLint("MissingPermission")
    fun update(snapshot: ActiveSessionSnapshot) {
        if (!permissionHelper.hasNotificationPermission()) return
        ensureChannel()

        val text = SessionNotificationFormatter.format(snapshot)
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(text.title)
            .setContentText(text.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.body))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPendingIntent)
            .build()

        runCatching {
            notificationManagerCompat.notify(NOTIFICATION_ID, notification)
        }
    }

    fun notifyWarning(snapshot: ActiveSessionSnapshot) {
        update(snapshot.copy(isWarningActive = true))
        triggerSubtleHaptic()
    }

    fun dismiss() {
        runCatching {
            notificationManagerCompat.cancel(NOTIFICATION_ID)
        }
    }

    private fun ensureChannel() {
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "Active App Session",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Shows live session time and daily limits while using a restricted app."
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun triggerSubtleHaptic() {
        runCatching {
            val effect = VibrationEffect.createOneShot(
                WARNING_VIBRATION_MS,
                VibrationEffect.DEFAULT_AMPLITUDE,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager =
                    appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator?.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                val vibrator = appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator?.vibrate(effect)
            }
        }
    }

    private companion object {
        const val CHANNEL_ID = "less_screen_active_session"
        const val NOTIFICATION_ID = 3101
        const val WARNING_VIBRATION_MS = 180L
    }
}
