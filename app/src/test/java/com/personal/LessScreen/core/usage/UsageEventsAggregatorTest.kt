package com.personal.LessScreen.core.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageEventsAggregatorTest {

    @Test
    fun `aggregates multiple app switches and durations accurately`() {
        val events = listOf(
            NormalizedUsageEvent("com.app.a", 1_000L, NormalizedEventType.FOREGROUND),
            NormalizedUsageEvent("com.app.a", 61_000L, NormalizedEventType.BACKGROUND),
            NormalizedUsageEvent("com.app.b", 70_000L, NormalizedEventType.FOREGROUND),
            NormalizedUsageEvent("com.app.b", 100_000L, NormalizedEventType.BACKGROUND),
            NormalizedUsageEvent("com.app.a", 110_000L, NormalizedEventType.FOREGROUND),
            NormalizedUsageEvent("com.app.a", 140_000L, NormalizedEventType.BACKGROUND),
        )

        val result = UsageEventsAggregator.aggregate(
            events = events,
            windowStartMs = 0L,
            windowEndMs = 200_000L,
        )

        assertEquals(90_000L, result["com.app.a"]?.foregroundTimeMs)
        assertEquals(2, result["com.app.a"]?.openCount)
        assertEquals(30_000L, result["com.app.b"]?.foregroundTimeMs)
        assertEquals(1, result["com.app.b"]?.openCount)
    }

    @Test
    fun `intra-app activity transitions do not inflate open count`() {
        val events = listOf(
            NormalizedUsageEvent("com.app.a", 1_000L, NormalizedEventType.FOREGROUND),
            NormalizedUsageEvent("com.app.a", 10_000L, NormalizedEventType.BACKGROUND),
            NormalizedUsageEvent("com.app.a", 10_050L, NormalizedEventType.FOREGROUND),
            NormalizedUsageEvent("com.app.a", 20_000L, NormalizedEventType.BACKGROUND),
        )

        val result = UsageEventsAggregator.aggregate(
            events = events,
            windowStartMs = 0L,
            windowEndMs = 30_000L,
        )

        assertEquals(1, result["com.app.a"]?.openCount)
        assertEquals(18_950L, result["com.app.a"]?.foregroundTimeMs)
    }

    @Test
    fun `screen off closes active session and resets last foreground package`() {
        val events = listOf(
            NormalizedUsageEvent("com.app.a", 1_000L, NormalizedEventType.FOREGROUND),
            NormalizedUsageEvent(null, 31_000L, NormalizedEventType.SCREEN_OFF),
            NormalizedUsageEvent("com.app.a", 50_000L, NormalizedEventType.FOREGROUND),
            NormalizedUsageEvent("com.app.a", 60_000L, NormalizedEventType.BACKGROUND),
        )

        val result = UsageEventsAggregator.aggregate(
            events = events,
            windowStartMs = 0L,
            windowEndMs = 100_000L,
        )

        assertEquals(40_000L, result["com.app.a"]?.foregroundTimeMs)
        assertEquals(2, result["com.app.a"]?.openCount)
    }

    @Test
    fun `clamps session crossing midnight and session still open at windowEnd`() {
        val events = listOf(
            // Started before windowStartMs=10_000 and backgrounded at 25_000
            NormalizedUsageEvent("com.app.midnight", 25_000L, NormalizedEventType.BACKGROUND),
            // Still in foreground at windowEndMs=100_000
            NormalizedUsageEvent("com.app.active", 40_000L, NormalizedEventType.FOREGROUND),
        )

        val result = UsageEventsAggregator.aggregate(
            events = events,
            windowStartMs = 10_000L,
            windowEndMs = 100_000L,
        )

        assertEquals(15_000L, result["com.app.midnight"]?.foregroundTimeMs)
        assertEquals(1, result["com.app.midnight"]?.openCount)
        assertEquals(60_000L, result["com.app.active"]?.foregroundTimeMs)
        assertEquals(1, result["com.app.active"]?.openCount)
    }

    @Test
    fun `unsorted events are sorted and invalid window returns empty`() {
        val empty = UsageEventsAggregator.aggregate(
            events = emptyList(),
            windowStartMs = 100L,
            windowEndMs = 100L,
        )
        assertTrue(empty.isEmpty())

        val unsorted = listOf(
            NormalizedUsageEvent("com.app.a", 20_000L, NormalizedEventType.BACKGROUND),
            NormalizedUsageEvent("com.app.a", 5_000L, NormalizedEventType.FOREGROUND),
        )
        val result = UsageEventsAggregator.aggregate(unsorted, 0L, 30_000L)
        assertEquals(15_000L, result["com.app.a"]?.foregroundTimeMs)
    }
}
