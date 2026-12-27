package com.personal.LessScreen.core.worker

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.personal.LessScreen.di.AppContainer
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch

object DailySummaryScheduler {

    private const val PERIODIC_WORK_NAME = "less_screen_daily_summary_periodic"
    private const val CATCHUP_WORK_PREFIX = "less_screen_daily_summary_catchup_"
    private val TARGET_TIME = LocalTime.of(23, 55)

    fun computeDelayToNext2355Ms(now: ZonedDateTime = ZonedDateTime.now()): Long {
        var nextRun = now.withHour(TARGET_TIME.hour)
            .withMinute(TARGET_TIME.minute)
            .withSecond(0)
            .withNano(0)
        if (!now.isBefore(nextRun)) {
            nextRun = nextRun.plusDays(1)
        }
        return Duration.between(now, nextRun).toMillis().coerceAtLeast(1_000L)
    }

    fun scheduleNightlyRollover(context: Context) {
        val initialDelayMs = computeDelayToNext2355Ms()
        val request = PeriodicWorkRequestBuilder<DailySummaryWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    /**
     * Runs on app startup so if the device was powered off or in deep Doze at 23:55,
     * yesterday's summary & Yesterday's Review card are still computed automatically.
     */
    fun ensureMissedRolloverProcessed(
        context: Context,
        container: AppContainer,
    ) {
        val appContext = context.applicationContext
        container.appScope.launch {
            if (!container.permissionHelper.hasUsageStatsPermission()) return@launch
            val yesterday = LocalDate.now().minusDays(1)
            val yesterdayIso = yesterday.toString()

            val existing = container.database.dailyXpRecordDao().getByDate(yesterdayIso)
            if (existing != null) return@launch

            // Only process catch-up if yesterday actually had recorded usage on this device.
            val yesterdayUsage = container.usageTracker.getUsageForDate(yesterday)
            if (yesterdayUsage.isEmpty()) return@launch

            val catchupRequest = OneTimeWorkRequestBuilder<DailySummaryWorker>()
                .setInputData(workDataOf(DailySummaryWorker.KEY_TARGET_DATE_ISO to yesterdayIso))
                .build()

            WorkManager.getInstance(appContext).enqueueUniqueWork(
                "$CATCHUP_WORK_PREFIX$yesterdayIso",
                ExistingWorkPolicy.KEEP,
                catchupRequest,
            )
        }
    }
}
