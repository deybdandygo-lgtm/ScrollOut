package com.personal.LessScreen.core.blocker

import com.personal.LessScreen.core.usage.AppUsageStats
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveSessionMonitorTest {

    @Test
    fun `1-second ticker enforces perOpenLimitMinutes at exact second mid-session`() = runTest {
        val ticks = mutableListOf<ActiveSessionSnapshot>()
        val warnings = mutableListOf<ActiveSessionSnapshot>()
        val blocks = mutableListOf<Pair<String, BlockReason>>()
        var endedCount = 0

        val monitor = ActiveSessionMonitor(
            scope = backgroundScope,
            monotonicClockMs = { testScheduler.currentTime },
            epochClockMs = { 1_000_000L + testScheduler.currentTime },
            dayEpochDayProvider = { 20_000L },
            onTick = { ticks.add(it) },
            onWarningTriggered = { warnings.add(it) },
            onLimitReached = { pkg, reason -> blocks.add(pkg to reason) },
            onSessionEnded = { endedCount += 1 },
        )

        val rule = AppBlockRule(
            packageName = "com.video.app",
            isEnabled = true,
            perOpenLimitMinutes = 2,
            maxDailyOpens = 3,
        )

        monitor.startSession(
            packageName = "com.video.app",
            appLabel = "YouTube",
            baselineUsage = AppUsageStats("com.video.app", foregroundTimeMs = 60_000L, openCount = 2),
            ruleProvider = { rule },
            beastModeEndProvider = { 0L },
        )
        runCurrent()

        assertEquals(1, ticks.size)
        assertEquals(0L, ticks.first().elapsedSessionMs)

        // Advance to 59s -> no warning yet (threshold is 60s remaining).
        advanceTimeBy(59_000L)
        runCurrent()
        assertEquals(0, warnings.size)
        assertTrue(blocks.isEmpty())

        // Advance 1s to 60s elapsed (60s remaining) -> warning fires once.
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(1, warnings.size)
        assertEquals(60_000L, warnings.single().remainingBudgetMs)

        // Advance to 119s -> warning must NOT re-fire, still not blocked.
        advanceTimeBy(59_000L)
        runCurrent()
        assertEquals(1, warnings.size)
        assertTrue(blocks.isEmpty())

        // Advance 1s to 120s -> blocked at exact second with PerOpenTimeLimitReached.
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(1, blocks.size)
        assertEquals(
            BlockReason.PerOpenTimeLimitReached(
                sessionLimitMinutes = 2,
                opensUsedToday = 2,
                maxDailyOpens = 3,
            ),
            blocks.single().second,
        )
        assertEquals(1, endedCount)
        assertEquals(null, monitor.activePackageName)
    }

    @Test
    fun `dailyLimitMinutes enforces mid-session using baseline plus elapsed time`() = runTest {
        val blocks = mutableListOf<BlockReason>()
        val monitor = ActiveSessionMonitor(
            scope = backgroundScope,
            monotonicClockMs = { testScheduler.currentTime },
            epochClockMs = { 1_000_000L + testScheduler.currentTime },
            dayEpochDayProvider = { 20_000L },
            onTick = {},
            onWarningTriggered = {},
            onLimitReached = { _, reason -> blocks.add(reason) },
            onSessionEnded = {},
        )

        val rule = AppBlockRule(
            packageName = "com.social.app",
            isEnabled = true,
            dailyLimitMinutes = 10,
        )

        // Baseline is 9m40s -> 20s remaining.
        monitor.startSession(
            packageName = "com.social.app",
            appLabel = "Instagram",
            baselineUsage = AppUsageStats("com.social.app", foregroundTimeMs = 580_000L, openCount = 4),
            ruleProvider = { rule },
            beastModeEndProvider = { 0L },
        )
        runCurrent()

        advanceTimeBy(19_000L)
        runCurrent()
        assertTrue(blocks.isEmpty())

        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(
            listOf(BlockReason.DailyTimeLimitReached(usedMinutes = 10, limitMinutes = 10)),
            blocks,
        )
    }

    @Test
    fun `one minute limit triggers warning at 15 seconds remaining`() = runTest {
        val warnings = mutableListOf<ActiveSessionSnapshot>()
        val monitor = ActiveSessionMonitor(
            scope = backgroundScope,
            monotonicClockMs = { testScheduler.currentTime },
            epochClockMs = { 1_000_000L + testScheduler.currentTime },
            dayEpochDayProvider = { 20_000L },
            onTick = {},
            onWarningTriggered = { warnings.add(it) },
            onLimitReached = { _, _ -> },
            onSessionEnded = {},
        )

        val rule = AppBlockRule(
            packageName = "com.video.app",
            isEnabled = true,
            perOpenLimitMinutes = 1,
        )

        monitor.startSession(
            packageName = "com.video.app",
            appLabel = "TikTok",
            baselineUsage = AppUsageStats("com.video.app", foregroundTimeMs = 0L, openCount = 1),
            ruleProvider = { rule },
            beastModeEndProvider = { 0L },
        )
        runCurrent()

        advanceTimeBy(44_000L)
        runCurrent()
        assertEquals(0, warnings.size)

        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(1, warnings.size)
        assertEquals(15_000L, warnings.single().remainingBudgetMs)
    }

    @Test
    fun `stopSession cancels ticker immediately and duplicate startSession preserves elapsed time`() = runTest {
        val ticks = mutableListOf<ActiveSessionSnapshot>()
        val blocks = mutableListOf<BlockReason>()
        var endedCount = 0

        val monitor = ActiveSessionMonitor(
            scope = backgroundScope,
            monotonicClockMs = { testScheduler.currentTime },
            epochClockMs = { 1_000_000L + testScheduler.currentTime },
            dayEpochDayProvider = { 20_000L },
            onTick = { ticks.add(it) },
            onWarningTriggered = {},
            onLimitReached = { _, reason -> blocks.add(reason) },
            onSessionEnded = { endedCount += 1 },
        )

        val rule = AppBlockRule("com.video.app", isEnabled = true, perOpenLimitMinutes = 2)
        monitor.startSession(
            packageName = "com.video.app",
            appLabel = "YouTube",
            baselineUsage = AppUsageStats("com.video.app", foregroundTimeMs = 0L, openCount = 1),
            ruleProvider = { rule },
            beastModeEndProvider = { 0L },
        )
        advanceTimeBy(10_000L)
        runCurrent()

        // Duplicate startSession for the same package must be a no-op.
        val ticksBeforeDuplicate = ticks.size
        monitor.startSession(
            packageName = "com.video.app",
            appLabel = "YouTube",
            baselineUsage = AppUsageStats("com.video.app", foregroundTimeMs = 0L, openCount = 1),
            ruleProvider = { rule },
            beastModeEndProvider = { 0L },
        )
        assertEquals(ticksBeforeDuplicate, ticks.size)
        assertEquals(10_000L, ticks.last().elapsedSessionMs)

        // Switching away stops ticker and prevents any block.
        monitor.stopSession()
        assertEquals(1, endedCount)
        val ticksAfterStop = ticks.size
        advanceTimeBy(120_000L)
        runCurrent()
        assertEquals(ticksAfterStop, ticks.size)
        assertTrue(blocks.isEmpty())
    }

    @Test
    fun `open-count-only rule displays static notification without starting 1-second ticker`() = runTest {
        val ticks = mutableListOf<ActiveSessionSnapshot>()
        val warnings = mutableListOf<ActiveSessionSnapshot>()
        var endedCount = 0

        val monitor = ActiveSessionMonitor(
            scope = backgroundScope,
            monotonicClockMs = { testScheduler.currentTime },
            epochClockMs = { 1_000_000L + testScheduler.currentTime },
            dayEpochDayProvider = { 20_000L },
            onTick = { ticks.add(it) },
            onWarningTriggered = { warnings.add(it) },
            onLimitReached = { _, _ -> },
            onSessionEnded = { endedCount += 1 },
        )

        val rule = AppBlockRule("com.social.app", isEnabled = true, maxDailyOpens = 3)
        monitor.startSession(
            packageName = "com.social.app",
            appLabel = "Reddit",
            baselineUsage = AppUsageStats("com.social.app", foregroundTimeMs = 0L, openCount = 2),
            ruleProvider = { rule },
            beastModeEndProvider = { 0L },
        )
        runCurrent()

        assertEquals(1, ticks.size)
        assertEquals("com.social.app", monitor.activePackageName)

        advanceTimeBy(30_000L)
        runCurrent()
        assertEquals(1, ticks.size)
        assertTrue(warnings.isEmpty())

        monitor.stopSession()
        assertEquals(1, endedCount)
        assertEquals(null, monitor.activePackageName)
    }

    @Test
    fun `pauseForScreenOff stops phantom time drain and resumeAfterUnlock preserves opensToday`() = runTest {
        val ticks = mutableListOf<ActiveSessionSnapshot>()
        val blocks = mutableListOf<BlockReason>()
        var endedCount = 0

        val monitor = ActiveSessionMonitor(
            scope = backgroundScope,
            monotonicClockMs = { testScheduler.currentTime },
            epochClockMs = { 1_000_000L + testScheduler.currentTime },
            dayEpochDayProvider = { 20_000L },
            onTick = { ticks.add(it) },
            onWarningTriggered = {},
            onLimitReached = { _, reason -> blocks.add(reason) },
            onSessionEnded = { endedCount += 1 },
        )

        val rule = AppBlockRule(
            packageName = "com.video.app",
            isEnabled = true,
            perOpenLimitMinutes = 2,
            maxDailyOpens = 3,
        )

        // Open 2/3, run for 30s (90s left).
        monitor.startSession(
            packageName = "com.video.app",
            appLabel = "YouTube",
            baselineUsage = AppUsageStats("com.video.app", foregroundTimeMs = 60_000L, openCount = 2),
            ruleProvider = { rule },
            beastModeEndProvider = { 0L },
        )
        advanceTimeBy(30_000L)
        runCurrent()

        val paused = monitor.pauseForScreenOff()
        assertEquals(30_000L, paused?.elapsedSessionMs)
        assertEquals(1, endedCount)
        assertEquals(null, monitor.activePackageName)

        // Screen stays off for 5 minutes -> zero ticks, zero blocks.
        advanceTimeBy(300_000L)
        runCurrent()
        assertTrue(blocks.isEmpty())

        // User unlocks straight back into YouTube; UsageStats might report openCount = 3,
        // but resumeAfterUnlock must keep opensUsedToday = 2 so it does not double-count.
        val resumed = monitor.resumeAfterUnlock(
            freshTodayUsage = AppUsageStats("com.video.app", foregroundTimeMs = 90_000L, openCount = 3),
            ruleProvider = { rule },
            beastModeEndProvider = { 0L },
        )
        assertTrue(resumed)
        runCurrent()
        assertEquals(2, ticks.last().opensUsedToday)
        assertEquals(30_000L, ticks.last().elapsedSessionMs)

        // 89s later -> still allowed; 1s later (90s after unlock = 120s total) -> blocked!
        advanceTimeBy(89_000L)
        runCurrent()
        assertTrue(blocks.isEmpty())

        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(1, blocks.size)
        assertEquals(
            BlockReason.PerOpenTimeLimitReached(
                sessionLimitMinutes = 2,
                opensUsedToday = 2,
                maxDailyOpens = 3,
            ),
            blocks.single(),
        )

        // Consuming once means a second resume returns false.
        assertFalse(
            monitor.resumeAfterUnlock(
                freshTodayUsage = AppUsageStats("com.video.app", foregroundTimeMs = 180_000L, openCount = 3),
                ruleProvider = { rule },
                beastModeEndProvider = { 0L },
            )
        )
    }
}
