package com.personal.LessScreen.core.usage

import kotlin.math.max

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

/**
 * Pure Kotlin reducer that turns raw foreground/background/screen-off events into accurate
 * per-package foreground durations and distinct app-open counts.
 */
object UsageEventsAggregator {

    fun aggregate(
        events: List<NormalizedUsageEvent>,
        windowStartMs: Long,
        windowEndMs: Long,
    ): Map<String, AppUsageStats> {
        if (windowEndMs <= windowStartMs) return emptyMap()

        val sorted = events.sortedBy { it.timestampMs }
        val totals = LinkedHashMap<String, MutableUsage>()

        var activePackage: String? = null
        var activeStartMs: Long? = null
        var lastForegroundPackage: String? = null

        fun ensureEntry(pkg: String): MutableUsage =
            totals.getOrPut(pkg) { MutableUsage() }

        fun closeActiveSession(atMs: Long) {
            val pkg = activePackage ?: return
            val start = activeStartMs ?: return
            val clampedEnd = atMs.coerceIn(windowStartMs, windowEndMs)
            val delta = (clampedEnd - start).coerceAtLeast(0L)
            val entry = ensureEntry(pkg)
            entry.foregroundTimeMs += delta
            entry.lastUsedEpochMs = max(entry.lastUsedEpochMs, clampedEnd)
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

        return totals.mapValues { (pkg, mutable) ->
            AppUsageStats(
                packageName = pkg,
                foregroundTimeMs = mutable.foregroundTimeMs,
                openCount = mutable.openCount,
                lastUsedEpochMs = mutable.lastUsedEpochMs,
            )
        }
    }

    private class MutableUsage(
        var foregroundTimeMs: Long = 0L,
        var openCount: Int = 0,
        var lastUsedEpochMs: Long = 0L,
    )
}
