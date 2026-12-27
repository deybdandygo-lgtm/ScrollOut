package com.personal.LessScreen.core.blocker

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionNotificationFormatterTest {

    @Test
    fun `formats all configured limits concisely`() {
        val snapshot = ActiveSessionSnapshot(
            packageName = "com.google.android.youtube",
            appLabel = "YouTube",
            elapsedSessionMs = 105_000L, // 1:45
            perOpenLimitMinutes = 5,
            liveTodayUsageMs = 8 * 60_000L,
            dailyLimitMinutes = 10,
            opensUsedToday = 2,
            maxDailyOpens = 3,
            remainingBudgetMs = 120_000L,
            isWarningActive = false,
        )

        val formatted = SessionNotificationFormatter.format(snapshot)
        assertEquals("YouTube • 2:00 left", formatted.title)
        assertEquals("YouTube • Open 2/3 • Session 1:45 / 5:00 • Today 8/10 min", formatted.body)
    }

    @Test
    fun `formats open-count-only session cleanly`() {
        val snapshot = ActiveSessionSnapshot(
            packageName = "com.reddit.frontpage",
            appLabel = "Reddit",
            elapsedSessionMs = 0L,
            perOpenLimitMinutes = null,
            liveTodayUsageMs = 0L,
            dailyLimitMinutes = null,
            opensUsedToday = 2,
            maxDailyOpens = 3,
            remainingBudgetMs = null,
            isWarningActive = false,
        )

        val formatted = SessionNotificationFormatter.format(snapshot)
        assertEquals("Reddit • Open 2/3", formatted.title)
        assertEquals("Reddit • Open 2/3", formatted.body)
    }

    @Test
    fun `formats daily-only and warning-active state`() {
        val snapshot = ActiveSessionSnapshot(
            packageName = "com.instagram.android",
            appLabel = "Instagram",
            elapsedSessionMs = 75_000L,
            perOpenLimitMinutes = null,
            liveTodayUsageMs = 9 * 60_000L + 1_000L,
            dailyLimitMinutes = 10,
            opensUsedToday = 1,
            maxDailyOpens = null,
            remainingBudgetMs = 59_000L,
            isWarningActive = true,
        )

        val formatted = SessionNotificationFormatter.format(snapshot)
        assertEquals("Instagram • 0:59 left — Wrapping up", formatted.title)
        assertEquals("Instagram • Session 1:15 • Today 9/10 min", formatted.body)
    }
}
