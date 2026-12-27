package com.personal.LessScreen.core.usage

import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin representation of a usage event within a time window.
 */
enum class NormalizedEventType {
    FOREGROUND,
    BACKGROUND,
    SCREEN_OFF,
}

data class NormalizedUsageEvent(
    val packageName: String?,
    val timestampMs: Long,
    val type: NormalizedEventType,
)

data class AppUsageStats(
    val packageName: String,
    val foregroundTimeMs: Long = 0L,
    val openCount: Int = 0,
    val lastUsedEpochMs: Long = 0L,
)

data class TodayUsageSnapshot(
    val perAppUsage: Map<String, AppUsageStats> = emptyMap(),
    val hourlyUsageMs: List<Long> = List(24) { 0L },
)

/**
 * Pure Kotlin reducer that turns raw foreground/background/screen-off events into accurate
 * per-package foreground durations, distinct app-open counts, and 24-hour distribution buckets.
 */
object UsageEventsAggregator {

    fun aggregate(
        events: List<NormalizedUsageEvent>,
        windowStartMs: Long,
        windowEndMs: Long,
    ): Map<String, AppUsageStats> = aggregateInternal(
        events = events,
        windowStartMs = windowStartMs,
        windowEndMs = windowEndMs,
        hourBoundariesMs = null,
        excludedPackages = emptySet(),
    ).perAppUsage

    /**
     * Aggregates per-app usage and 24 local hourly buckets in a single pass.
     *
     * Excluded packages (launcher, IME, SystemUI, etc.) remain in the raw event stream during
     * session boundary detection so returning to Home still closes active sessions and increments
     * open counts, and are filtered only from the final per-app and hourly totals.
     */
    fun aggregateSnapshot(
        events: List<NormalizedUsageEvent>,
        hourBoundariesMs: LongArray,
        windowEndMs: Long,
        excludedPackages: Set<String> = emptySet(),
    ): TodayUsageSnapshot {
        if (hourBoundariesMs.size < 25) return TodayUsageSnapshot()
        return aggregateInternal(
            events = events,
            windowStartMs = hourBoundariesMs[0],
            windowEndMs = windowEndMs,
            hourBoundariesMs = hourBoundariesMs,
            excludedPackages = excludedPackages,
        )
    }

    private fun aggregateInternal(
        events: List<NormalizedUsageEvent>,
        windowStartMs: Long,
        windowEndMs: Long,
        hourBoundariesMs: LongArray?,
        excludedPackages: Set<String>,
    ): TodayUsageSnapshot {
        if (windowEndMs <= windowStartMs) return TodayUsageSnapshot()

        val sorted = events.sortedBy { it.timestampMs }
        val totals = LinkedHashMap<String, MutableUsage>()
        val hourlyMs = LongArray(24)

        var activePackage: String? = null
        var activeStartMs: Long? = null
        var lastForegroundPackage: String? = null

        fun ensureEntry(pkg: String): MutableUsage =
            totals.getOrPut(pkg) { MutableUsage() }

        fun addHourlyOverlap(pkg: String, segStartMs: Long, segEndMs: Long) {
            if (hourBoundariesMs == null || pkg in excludedPackages) return
            if (segEndMs <= segStartMs) return
            for (h in 0 until 24) {
                val bStart = hourBoundariesMs[h]
                val bEnd = hourBoundariesMs[h + 1]
                val overlap = (min(segEndMs, bEnd) - max(segStartMs, bStart)).coerceAtLeast(0L)
                if (overlap > 0L) {
                    hourlyMs[h] += overlap
                }
            }
        }

        fun closeActiveSession(atMs: Long) {
            val pkg = activePackage ?: return
            val start = activeStartMs ?: return
            val clampedEnd = atMs.coerceIn(windowStartMs, windowEndMs)
            val delta = (clampedEnd - start).coerceAtLeast(0L)
            val entry = ensureEntry(pkg)
            entry.foregroundTimeMs += delta
            entry.lastUsedEpochMs = max(entry.lastUsedEpochMs, clampedEnd)
            addHourlyOverlap(pkg, start, clampedEnd)
            activePackage = null
            activeStartMs = null
        }

        for (event in sorted) {
            val ts = event.timestampMs.coerceIn(windowStartMs, windowEndMs)
            when (event.type) {
                NormalizedEventType.FOREGROUND -> {
                    val pkg = event.packageName?.takeIf { it.isNotBlank() } ?: continue
                    if (activePackage != null && activePackage != pkg) {
                        closeActiveSession(ts)
                    }
                    if (activePackage != pkg) {
                        val entry = ensureEntry(pkg)
                        // Count an app open only when entering from a different app or after screen-off.
                        if (lastForegroundPackage != pkg) {
                            entry.openCount += 1
                        }
                        entry.lastUsedEpochMs = max(entry.lastUsedEpochMs, ts)
                        activePackage = pkg
                        activeStartMs = ts
                        lastForegroundPackage = pkg
                    }
                }

                NormalizedEventType.BACKGROUND -> {
                    val pkg = event.packageName?.takeIf { it.isNotBlank() } ?: continue
                    if (activePackage == pkg && activeStartMs != null) {
                        closeActiveSession(ts)
                    } else if (activePackage == null && pkg !in totals) {
                        // Session began before windowStartMs (e.g., midnight rollover) and closed inside window.
                        val delta = (ts - windowStartMs).coerceAtLeast(0L)
                        if (delta > 0L) {
                            val entry = ensureEntry(pkg)
                            entry.foregroundTimeMs += delta
                            entry.openCount = max(1, entry.openCount)
                            entry.lastUsedEpochMs = max(entry.lastUsedEpochMs, ts)
                            addHourlyOverlap(pkg, windowStartMs, ts)
                        }
                    }
                }

                NormalizedEventType.SCREEN_OFF -> {
                    closeActiveSession(ts)
                    lastForegroundPackage = null
                }
            }
        }

        if (activePackage != null && activeStartMs != null && windowEndMs > activeStartMs!!) {
            closeActiveSession(windowEndMs)
        }

        val perApp = LinkedHashMap<String, AppUsageStats>(totals.size)
        for ((pkg, mutable) in totals) {
            if (pkg in excludedPackages) continue
            perApp[pkg] = AppUsageStats(
                packageName = pkg,
                foregroundTimeMs = mutable.foregroundTimeMs,
                openCount = mutable.openCount,
                lastUsedEpochMs = mutable.lastUsedEpochMs,
            )
        }

        return TodayUsageSnapshot(
            perAppUsage = perApp,
            hourlyUsageMs = hourlyMs.toList(),
        )
    }

    private class MutableUsage(
        var foregroundTimeMs: Long = 0L,
        var openCount: Int = 0,
        var lastUsedEpochMs: Long = 0L,
    )
}
