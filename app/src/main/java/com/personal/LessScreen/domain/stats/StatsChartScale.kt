package com.personal.LessScreen.domain.stats

import kotlin.math.ceil

/**
 * Pure Kotlin chart scaling and duration formatting helpers for statistics visualizations.
 */
object StatsChartScale {

    private const val MINUTE_MS = 60_000L
    private const val HOUR_MS = 3_600_000L
    private const val MIN_HOURLY_AXIS_MS = 15L * MINUTE_MS
    private const val MIN_DAILY_AXIS_MS = 30L * MINUTE_MS

    /**
     * Computes the horizontal reference line for the 24-hour Daily chart.
     * Uses the exact daily goal when <= 60m, and an hourly pace target when > 60m
     * so hourly bars remain readable and never vertically squished.
     */
    fun computeDailyHourlyReference(dailyGoalMinutes: Int): HourlyReferenceLine {
        val safeGoal = dailyGoalMinutes.coerceAtLeast(15)
        return if (safeGoal <= 60) {
            HourlyReferenceLine(
                valueMs = safeGoal * MINUTE_MS,
                label = "Goal: ${formatDurationMinutes(safeGoal)}",
                isExactDailyGoal = true,
            )
        } else {
            val paceMinutes = (safeGoal / 6).coerceIn(10, 45)
            HourlyReferenceLine(
                valueMs = paceMinutes * MINUTE_MS,
                label = "Pace: ${paceMinutes}m/hr",
                isExactDailyGoal = false,
            )
        }
    }

    fun computeMaxAxisMs(
        maxBarMs: Long,
        referenceLineMs: Long?,
        isHourly: Boolean,
    ): Long {
        val safeBar = maxBarMs.coerceAtLeast(0L)
        val safeRef = referenceLineMs?.coerceAtLeast(0L) ?: 0L
        val rawMax = maxOf(safeBar, safeRef)

        return if (isHourly) {
            val targetWithHeadroom = (rawMax * 1.15).toLong().coerceAtLeast(MIN_HOURLY_AXIS_MS)
            val steps = longArrayOf(15L * MINUTE_MS, 30L * MINUTE_MS, 45L * MINUTE_MS, HOUR_MS)
            steps.firstOrNull { it >= targetWithHeadroom } ?: HOUR_MS
        } else {
            val targetWithHeadroom = (rawMax * 1.15).toLong().coerceAtLeast(MIN_DAILY_AXIS_MS)
            val stepMs = when {
                targetWithHeadroom <= 2L * HOUR_MS -> 30L * MINUTE_MS
                targetWithHeadroom <= 12L * HOUR_MS -> HOUR_MS
                else -> 2L * HOUR_MS
            }
            val snapped = ceil(targetWithHeadroom.toDouble() / stepMs.toDouble()).toLong() * stepMs
            snapped.coerceAtLeast(MIN_DAILY_AXIS_MS)
        }
    }

    fun computeBarFraction(valueMs: Long, maxAxisMs: Long): Float {
        if (maxAxisMs <= 0L || valueMs <= 0L) return 0f
        return (valueMs.toFloat() / maxAxisMs.toFloat()).coerceIn(0f, 1f)
    }

    fun computeReferenceFraction(referenceMs: Long, maxAxisMs: Long): Float {
        if (maxAxisMs <= 0L || referenceMs <= 0L) return 0f
        return (referenceMs.toFloat() / maxAxisMs.toFloat()).coerceIn(0f, 1f)
    }

    fun formatDurationMs(durationMs: Long): String {
        val safeMs = durationMs.coerceAtLeast(0L)
        if (safeMs == 0L) return "0m"
        if (safeMs < MINUTE_MS) return "<1m"
        return formatDurationMinutes((safeMs / MINUTE_MS).toInt())
    }

    fun formatDurationMinutes(totalMinutes: Int): String {
        val safeMins = totalMinutes.coerceAtLeast(0)
        val hrs = safeMins / 60
        val mins = safeMins % 60
        return when {
            hrs == 0 -> "${mins}m"
            mins == 0 -> "${hrs}h"
            else -> "${hrs}h ${mins}m"
        }
    }
}
