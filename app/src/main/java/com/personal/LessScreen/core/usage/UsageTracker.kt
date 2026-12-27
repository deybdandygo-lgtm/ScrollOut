package com.personal.LessScreen.core.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import com.personal.LessScreen.core.permissions.PermissionHelper
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Clean abstraction for querying per-app usage so services and repositories stay decoupled.
 */
interface UsageQueryProvider {
    suspend fun getUsageForDate(date: LocalDate): Map<String, AppUsageStats>
    suspend fun getTodayUsage(): Map<String, AppUsageStats>
    suspend fun getTodayUsageForPackage(packageName: String): AppUsageStats
}

/**
 * Android [UsageStatsManager] wrapper using [UsageEvents] for local-midnight accurate tracking.
 * Zero Compose or Gamification dependencies.
 */
class UsageTracker(
    context: Context,
    private val permissionHelper: PermissionHelper,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val clock: () -> Long = System::currentTimeMillis,
) : UsageQueryProvider {

    private val appContext = context.applicationContext
    private val usageStatsManager: UsageStatsManager? =
        appContext.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

    override suspend fun getUsageForDate(date: LocalDate): Map<String, AppUsageStats> =
        withContext(Dispatchers.IO) {
            if (!permissionHelper.hasUsageStatsPermission()) {
                return@withContext emptyMap()
            }
            val manager = usageStatsManager ?: return@withContext emptyMap()

            val windowStartMs = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val dayEndMs = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            val windowEndMs = min(dayEndMs, clock())
            if (windowEndMs <= windowStartMs) {
                return@withContext emptyMap()
            }

            // Look back slightly before windowStartMs so sessions crossing midnight are captured.
            val queryStartMs = (windowStartMs - MIDNIGHT_LOOKBACK_MS).coerceAtLeast(0L)
            val normalizedEvents = runCatching {
                val usageEvents = manager.queryEvents(queryStartMs, windowEndMs)
                    ?: return@runCatching emptyList()
                val event = UsageEvents.Event()
                val list = ArrayList<NormalizedUsageEvent>(128)
                while (usageEvents.hasNextEvent()) {
                    usageEvents.getNextEvent(event)
                    mapEventType(event.eventType)?.let { mappedType ->
                        list.add(
                            NormalizedUsageEvent(
                                packageName = event.packageName,
                                timestampMs = event.timeStamp,
                                type = mappedType,
                            )
                        )
                    }
                }
                list
            }.getOrDefault(emptyList())

            UsageEventsAggregator.aggregate(
                events = normalizedEvents,
                windowStartMs = windowStartMs,
                windowEndMs = windowEndMs,
            )
        }

    override suspend fun getTodayUsage(): Map<String, AppUsageStats> =
        getUsageForDate(LocalDate.now(zoneId))

    override suspend fun getTodayUsageForPackage(packageName: String): AppUsageStats {
        val today = getTodayUsage()
        return today[packageName] ?: AppUsageStats(packageName = packageName)
    }

    private fun mapEventType(eventType: Int): NormalizedEventType? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            when (eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> return NormalizedEventType.FOREGROUND
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> return NormalizedEventType.BACKGROUND
            }
        }
        @Suppress("DEPRECATION")
        return when (eventType) {
            UsageEvents.Event.MOVE_TO_FOREGROUND -> NormalizedEventType.FOREGROUND
            UsageEvents.Event.MOVE_TO_BACKGROUND -> NormalizedEventType.BACKGROUND
            UsageEvents.Event.SCREEN_NON_INTERACTIVE,
            UsageEvents.Event.KEYGUARD_SHOWN,
            UsageEvents.Event.DEVICE_SHUTDOWN -> NormalizedEventType.SCREEN_OFF
            else -> null
        }
    }

    private companion object {
        const val MIDNIGHT_LOOKBACK_MS = 60_000L * 60L // 1 hour lookback
    }
}
