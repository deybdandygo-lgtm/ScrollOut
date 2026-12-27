package com.personal.LessScreen.core.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import com.personal.LessScreen.core.blocker.SystemPackageFilter
import com.personal.LessScreen.core.permissions.PermissionHelper
import java.time.Instant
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
    suspend fun getTodayUsageSnapshot(): TodayUsageSnapshot =
        TodayUsageSnapshot(perAppUsage = getTodayUsage())

    suspend fun getHistoricalDailyUsage(
        startDate: LocalDate,
        endDateInclusive: LocalDate,
        excludedDates: Set<LocalDate> = emptySet(),
    ): Map<LocalDate, Map<String, Long>> = emptyMap()

    fun getExcludedPackagesSnapshot(): Set<String> = emptySet()
}

/**
 * Android [UsageStatsManager] wrapper using [UsageEvents] for local-midnight accurate tracking
 * and safe historical daily backfill. Zero Compose or Gamification dependencies.
 */
class UsageTracker(
    context: Context,
    private val permissionHelper: PermissionHelper,
    private val systemPackageFilter: SystemPackageFilter,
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

            val normalizedEvents = queryNormalizedEvents(manager, windowStartMs, windowEndMs)
            val excluded = systemPackageFilter.snapshotExcludedUsagePackages()
            UsageEventsAggregator.aggregate(
                events = normalizedEvents,
                windowStartMs = windowStartMs,
                windowEndMs = windowEndMs,
            ).filterKeys { pkg -> pkg !in excluded }
        }

    override suspend fun getTodayUsage(): Map<String, AppUsageStats> =
        getUsageForDate(LocalDate.now(zoneId))

    override suspend fun getTodayUsageForPackage(packageName: String): AppUsageStats {
        val today = getTodayUsage()
        return today[packageName] ?: AppUsageStats(packageName = packageName)
    }

    override suspend fun getTodayUsageSnapshot(): TodayUsageSnapshot =
        withContext(Dispatchers.IO) {
            if (!permissionHelper.hasUsageStatsPermission()) {
                return@withContext TodayUsageSnapshot()
            }
            val manager = usageStatsManager ?: return@withContext TodayUsageSnapshot()

            val today = LocalDate.now(zoneId)
            val dayStart = today.atStartOfDay(zoneId)
            val hourBoundariesMs = LongArray(25) { h ->
                dayStart.plusHours(h.toLong()).toInstant().toEpochMilli()
            }
            val windowStartMs = hourBoundariesMs[0]
            val windowEndMs = min(hourBoundariesMs[24], clock())
            if (windowEndMs <= windowStartMs) {
                return@withContext TodayUsageSnapshot()
            }

            val normalizedEvents = queryNormalizedEvents(manager, windowStartMs, windowEndMs)
            val excluded = systemPackageFilter.snapshotExcludedUsagePackages()
            UsageEventsAggregator.aggregateSnapshot(
                events = normalizedEvents,
                hourBoundariesMs = hourBoundariesMs,
                windowEndMs = windowEndMs,
                excludedPackages = excluded,
            )
        }

    override suspend fun getHistoricalDailyUsage(
        startDate: LocalDate,
        endDateInclusive: LocalDate,
        excludedDates: Set<LocalDate>,
    ): Map<LocalDate, Map<String, Long>> = withContext(Dispatchers.IO) {
        if (!permissionHelper.hasUsageStatsPermission()) {
            return@withContext emptyMap()
        }
        val manager = usageStatsManager ?: return@withContext emptyMap()
        if (endDateInclusive.isBefore(startDate)) {
            return@withContext emptyMap()
        }

        val today = LocalDate.now(zoneId)
        val effectiveEnd = minOf(endDateInclusive, today.minusDays(1))
        if (effectiveEnd.isBefore(startDate)) {
            return@withContext emptyMap()
        }

        val excluded = systemPackageFilter.snapshotExcludedUsagePackages()
        val result = LinkedHashMap<LocalDate, Map<String, Long>>()

        // Step A: Use precise local-midnight UsageEvents for recent days within Android's event retention window.
        val recentStart = maxOf(startDate, today.minusDays(RECENT_EVENTS_LOOKBACK_DAYS))
        var cursor = recentStart
        while (!cursor.isAfter(effectiveEnd)) {
            if (cursor !in excludedDates) {
                val dayUsage = getUsageForDateInternal(manager, cursor, excluded)
                if (dayUsage.isNotEmpty()) {
                    val durations = dayUsage.mapValues { it.value.foregroundTimeMs }
                        .filterValues { it > 0L }
                    if (durations.isNotEmpty()) {
                        result[cursor] = durations
                    }
                }
            }
            cursor = cursor.plusDays(1)
        }

        // Step B: Fall back to INTERVAL_DAILY buckets for older pre-install days or any missing dates.
        val needsFallback = generateSequence(startDate) { d ->
            val next = d.plusDays(1)
            if (next.isAfter(effectiveEnd)) null else next
        }.any { d -> d !in excludedDates && d !in result }

        if (!needsFallback) {
            return@withContext result
        }

        val queryStartMs = startDate.minusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val queryEndMs = effectiveEnd.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val statsList = runCatching {
            manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, queryStartMs, queryEndMs)
                ?: emptyList()
        }.getOrDefault(emptyList())

        val bucketsByDate = LinkedHashMap<LocalDate, LinkedHashMap<String, Long>>()
        for (stat in statsList) {
            val pkg = stat.packageName?.takeIf { it.isNotBlank() } ?: continue
            if (pkg in excluded) continue
            val fgMs = stat.totalTimeInForeground
            if (fgMs <= 0L) continue
            val spanMs = stat.lastTimeStamp - stat.firstTimeStamp
            if (spanMs < 0L || spanMs > MAX_DAILY_BUCKET_SPAN_MS) continue

            val midpointMs = stat.firstTimeStamp + (spanMs / 2L)
            val bucketDate = Instant.ofEpochMilli(midpointMs).atZone(zoneId).toLocalDate()
            if (bucketDate.isBefore(startDate) || bucketDate.isAfter(effectiveEnd)) continue
            if (bucketDate in excludedDates || bucketDate in result) continue

            val perPkg = bucketsByDate.getOrPut(bucketDate) { LinkedHashMap() }
            perPkg[pkg] = ((perPkg[pkg] ?: 0L) + fgMs).coerceAtMost(MAX_DAY_MS)
        }

        for ((date, perPkg) in bucketsByDate) {
            if (perPkg.isNotEmpty()) {
                result[date] = perPkg
            }
        }

        result
    }

    override fun getExcludedPackagesSnapshot(): Set<String> =
        systemPackageFilter.snapshotExcludedUsagePackages()

    private fun getUsageForDateInternal(
        manager: UsageStatsManager,
        date: LocalDate,
        excluded: Set<String>,
    ): Map<String, AppUsageStats> {
        val windowStartMs = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dayEndMs = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val windowEndMs = min(dayEndMs, clock())
        if (windowEndMs <= windowStartMs) {
            return emptyMap()
        }
        val normalizedEvents = queryNormalizedEvents(manager, windowStartMs, windowEndMs)
        return UsageEventsAggregator.aggregate(
            events = normalizedEvents,
            windowStartMs = windowStartMs,
            windowEndMs = windowEndMs,
        ).filterKeys { pkg -> pkg !in excluded }
    }

    private fun queryNormalizedEvents(
        manager: UsageStatsManager,
        windowStartMs: Long,
        windowEndMs: Long,
    ): List<NormalizedUsageEvent> {
        // Look back slightly before windowStartMs so sessions crossing midnight are captured.
        val queryStartMs = (windowStartMs - MIDNIGHT_LOOKBACK_MS).coerceAtLeast(0L)
        return runCatching {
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
        const val RECENT_EVENTS_LOOKBACK_DAYS = 6L
        const val MAX_DAILY_BUCKET_SPAN_MS = 3L * 86_400_000L
        const val MAX_DAY_MS = 86_400_000L
    }
}
