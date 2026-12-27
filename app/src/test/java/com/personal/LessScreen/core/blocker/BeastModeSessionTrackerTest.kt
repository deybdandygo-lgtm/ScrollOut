package com.personal.LessScreen.core.blocker

import org.junit.Assert.assertEquals
import org.junit.Test

class BeastModeSessionTrackerTest {

    @Test
    fun `starting beast mode does not credit completed session until timer expires`() {
        val started = BeastModeSessionTracker.onStart(
            snapshot = BeastModeSessionSnapshot(),
            durationMinutes = 30,
            nowEpochMs = 1_000L,
            todayIso = "2026-12-27",
        )

        assertEquals(1_000L + 30 * 60_000L, started.activeEndEpochMs)
        assertEquals("2026-12-27", started.pendingSessionDateIso)
        assertEquals(0, started.completedSessionsCount)
        assertEquals(
            0,
            BeastModeSessionTracker.completedCountForDate(
                snapshot = started,
                dateIso = "2026-12-27",
                nowEpochMs = 2_000L,
            ),
        )
    }

    @Test
    fun `canceling beast mode early unlocks immediately without awarding completion count`() {
        val started = BeastModeSessionTracker.onStart(
            snapshot = BeastModeSessionSnapshot(),
            durationMinutes = 30,
            nowEpochMs = 1_000L,
            todayIso = "2026-12-27",
        )

        val cancelled = BeastModeSessionTracker.onCancel(started)

        assertEquals(0L, cancelled.activeEndEpochMs)
        assertEquals("", cancelled.pendingSessionDateIso)
        assertEquals(0, cancelled.completedSessionsCount)
        assertEquals(
            0,
            BeastModeSessionTracker.completedCountForDate(
                snapshot = cancelled,
                dateIso = "2026-12-27",
                nowEpochMs = 1_000L + 60 * 60_000L,
            ),
        )
    }

    @Test
    fun `natural expiry credits session once and is idempotent`() {
        val started = BeastModeSessionTracker.onStart(
            snapshot = BeastModeSessionSnapshot(),
            durationMinutes = 15,
            nowEpochMs = 1_000L,
            todayIso = "2026-12-27",
        )
        val afterExpiryMs = started.activeEndEpochMs + 100L

        val finalizedOnce = BeastModeSessionTracker.finalizeIfExpired(started, afterExpiryMs)
        assertEquals(0L, finalizedOnce.activeEndEpochMs)
        assertEquals(1, finalizedOnce.completedSessionsCount)
        assertEquals("2026-12-27", finalizedOnce.completedSessionsDateIso)

        // Calling again must NOT double-credit.
        val finalizedTwice = BeastModeSessionTracker.finalizeIfExpired(finalizedOnce, afterExpiryMs + 1_000L)
        assertEquals(1, finalizedTwice.completedSessionsCount)
    }

    @Test
    fun `new day resets completed count cleanly`() {
        val previousDayCompleted = BeastModeSessionSnapshot(
            activeEndEpochMs = 0L,
            pendingSessionDateIso = "",
            completedSessionsDateIso = "2026-12-26",
            completedSessionsCount = 2,
        )

        val startedNextDay = BeastModeSessionTracker.onStart(
            snapshot = previousDayCompleted,
            durationMinutes = 20,
            nowEpochMs = 10_000L,
            todayIso = "2026-12-27",
        )
        val expiredNextDay = BeastModeSessionTracker.finalizeIfExpired(
            startedNextDay,
            startedNextDay.activeEndEpochMs,
        )

        assertEquals("2026-12-27", expiredNextDay.completedSessionsDateIso)
        assertEquals(1, expiredNextDay.completedSessionsCount)
    }
}
