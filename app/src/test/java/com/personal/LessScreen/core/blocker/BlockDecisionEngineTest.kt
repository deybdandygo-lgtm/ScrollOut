package com.personal.LessScreen.core.blocker

import com.personal.LessScreen.core.usage.AppUsageStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockDecisionEngineTest {

    @Test
    fun `protected system package is always allowed even with rule or active beast mode`() {
        val decision = BlockDecisionEngine.evaluate(
            packageName = "com.android.systemui",
            rule = AppBlockRule("com.android.systemui", isEnabled = true, dailyLimitMinutes = 0, blockInBeastMode = true),
            todayUsage = AppUsageStats("com.android.systemui", foregroundTimeMs = 999_999L, openCount = 50),
            beastModeEndEpochMs = 2_000L,
            nowEpochMs = 1_000L,
            isProtectedSystemPackage = true,
        )
        assertEquals(BlockDecision.Allow, decision)
    }

    @Test
    fun `missing or disabled rule allows app`() {
        val noRule = BlockDecisionEngine.evaluate(
            packageName = "com.example.app",
            rule = null,
            todayUsage = AppUsageStats("com.example.app", foregroundTimeMs = 120_000L, openCount = 3),
            beastModeEndEpochMs = 0L,
            nowEpochMs = 1_000L,
            isProtectedSystemPackage = false,
        )
        assertEquals(BlockDecision.Allow, noRule)

        val disabled = BlockDecisionEngine.evaluate(
            packageName = "com.example.app",
            rule = AppBlockRule("com.example.app", isEnabled = false, dailyLimitMinutes = 1),
            todayUsage = AppUsageStats("com.example.app", foregroundTimeMs = 120_000L, openCount = 3),
            beastModeEndEpochMs = 0L,
            nowEpochMs = 1_000L,
            isProtectedSystemPackage = false,
        )
        assertEquals(BlockDecision.Allow, disabled)
    }

    @Test
    fun `time limit returns remaining budget when under limit and blocks at or over limit`() {
        val rule = AppBlockRule("com.social.app", isEnabled = true, dailyLimitMinutes = 10)

        val under = BlockDecisionEngine.evaluate(
            packageName = "com.social.app",
            rule = rule,
            todayUsage = AppUsageStats("com.social.app", foregroundTimeMs = 4 * 60_000L, openCount = 1),
            beastModeEndEpochMs = 0L,
            nowEpochMs = 1_000L,
            isProtectedSystemPackage = false,
        )
        assertEquals(BlockDecision.AllowWithRemainingBudget(6 * 60_000L), under)

        val exact = BlockDecisionEngine.evaluate(
            packageName = "com.social.app",
            rule = rule,
            todayUsage = AppUsageStats("com.social.app", foregroundTimeMs = 10 * 60_000L, openCount = 1),
            beastModeEndEpochMs = 0L,
            nowEpochMs = 1_000L,
            isProtectedSystemPackage = false,
        )
        assertTrue(exact is BlockDecision.Block && exact.reason is BlockReason.DailyTimeLimitReached)
    }

    @Test
    fun `open count cap blocks when openCount exceeds maxDailyOpens`() {
        val rule = AppBlockRule("com.social.app", isEnabled = true, maxDailyOpens = 5)

        val atCap = BlockDecisionEngine.evaluate(
            packageName = "com.social.app",
            rule = rule,
            todayUsage = AppUsageStats("com.social.app", foregroundTimeMs = 60_000L, openCount = 5),
            beastModeEndEpochMs = 0L,
            nowEpochMs = 1_000L,
            isProtectedSystemPackage = false,
        )
        assertEquals(BlockDecision.Allow, atCap)

        val overCap = BlockDecisionEngine.evaluate(
            packageName = "com.social.app",
            rule = rule,
            todayUsage = AppUsageStats("com.social.app", foregroundTimeMs = 60_000L, openCount = 6),
            beastModeEndEpochMs = 0L,
            nowEpochMs = 1_000L,
            isProtectedSystemPackage = false,
        )
        assertTrue(overCap is BlockDecision.Block && overCap.reason is BlockReason.OpenCountLimitReached)
    }

    @Test
    fun `beast mode blocks settings and flagged apps until endEpochMs then unlocks immediately`() {
        val settingsBlocked = BlockDecisionEngine.evaluate(
            packageName = ProtectedPackages.ANDROID_SETTINGS,
            rule = null,
            todayUsage = AppUsageStats(ProtectedPackages.ANDROID_SETTINGS),
            beastModeEndEpochMs = 5_000L,
            nowEpochMs = 4_999L,
            isProtectedSystemPackage = false,
        )
        assertTrue(
            settingsBlocked is BlockDecision.Block &&
                settingsBlocked.reason is BlockReason.BeastModeSettingsLocked
        )

        val settingsUnlocked = BlockDecisionEngine.evaluate(
            packageName = ProtectedPackages.ANDROID_SETTINGS,
            rule = null,
            todayUsage = AppUsageStats(ProtectedPackages.ANDROID_SETTINGS),
            beastModeEndEpochMs = 5_000L,
            nowEpochMs = 5_000L,
            isProtectedSystemPackage = false,
        )
        assertEquals(BlockDecision.Allow, settingsUnlocked)

        val flaggedAppBlocked = BlockDecisionEngine.evaluate(
            packageName = "com.video.app",
            rule = AppBlockRule("com.video.app", isEnabled = true, dailyLimitMinutes = 60, blockInBeastMode = true),
            todayUsage = AppUsageStats("com.video.app", foregroundTimeMs = 0L, openCount = 1),
            beastModeEndEpochMs = 5_000L,
            nowEpochMs = 2_000L,
            isProtectedSystemPackage = false,
        )
        assertTrue(
            flaggedAppBlocked is BlockDecision.Block &&
                flaggedAppBlocked.reason is BlockReason.BeastModeActive
        )

        val unflaggedAppAllowed = BlockDecisionEngine.evaluate(
            packageName = "com.notes.app",
            rule = AppBlockRule("com.notes.app", isEnabled = true, dailyLimitMinutes = 60, blockInBeastMode = false),
            todayUsage = AppUsageStats("com.notes.app", foregroundTimeMs = 0L, openCount = 1),
            beastModeEndEpochMs = 5_000L,
            nowEpochMs = 2_000L,
            isProtectedSystemPackage = false,
        )
        assertEquals(BlockDecision.AllowWithRemainingBudget(60 * 60_000L), unflaggedAppAllowed)
    }

    @Test
    fun `precedence favors beast mode over open cap and open cap over remaining time budget`() {
        val beastAndOpenAndTime = BlockDecisionEngine.evaluate(
            packageName = "com.social.app",
            rule = AppBlockRule(
                packageName = "com.social.app",
                isEnabled = true,
                dailyLimitMinutes = 60,
                maxDailyOpens = 2,
                blockInBeastMode = true,
            ),
            todayUsage = AppUsageStats("com.social.app", foregroundTimeMs = 10_000L, openCount = 5),
            beastModeEndEpochMs = 10_000L,
            nowEpochMs = 1_000L,
            isProtectedSystemPackage = false,
        )
        assertEquals(
            BlockDecision.Block(BlockReason.BeastModeActive(10_000L)),
            beastAndOpenAndTime,
        )

        val openCapOverTimeBudget = BlockDecisionEngine.evaluate(
            packageName = "com.social.app",
            rule = AppBlockRule(
                packageName = "com.social.app",
                isEnabled = true,
                dailyLimitMinutes = 60,
                maxDailyOpens = 2,
                blockInBeastMode = false,
            ),
            todayUsage = AppUsageStats("com.social.app", foregroundTimeMs = 10_000L, openCount = 3),
            beastModeEndEpochMs = 0L,
            nowEpochMs = 1_000L,
            isProtectedSystemPackage = false,
        )
        assertEquals(
            BlockDecision.Block(BlockReason.OpenCountLimitReached(opensUsed = 3, maxOpens = 2)),
            openCapOverTimeBudget,
        )
    }

    @Test
    fun `zero minute limit blocks immediately with exact used and limit payload`() {
        val decision = BlockDecisionEngine.evaluate(
            packageName = "com.social.app",
            rule = AppBlockRule("com.social.app", isEnabled = true, dailyLimitMinutes = 0),
            todayUsage = AppUsageStats("com.social.app", foregroundTimeMs = 0L, openCount = 1),
            beastModeEndEpochMs = 0L,
            nowEpochMs = 1_000L,
            isProtectedSystemPackage = false,
        )
        assertEquals(
            BlockDecision.Block(BlockReason.DailyTimeLimitReached(usedMinutes = 0, limitMinutes = 0)),
            decision,
        )
    }

    @Test
    fun `open count cap boundary allows under or at cap and blocks above cap with time limit present`() {
        val rule = AppBlockRule(
            packageName = "com.social.app",
            isEnabled = true,
            dailyLimitMinutes = 30,
            maxDailyOpens = 3,
        )

        val underCap = BlockDecisionEngine.evaluate(
            packageName = "com.social.app",
            rule = rule,
            todayUsage = AppUsageStats("com.social.app", foregroundTimeMs = 5 * 60_000L, openCount = 2),
            beastModeEndEpochMs = 0L,
            nowEpochMs = 1_000L,
            isProtectedSystemPackage = false,
        )
        assertEquals(BlockDecision.AllowWithRemainingBudget(25 * 60_000L), underCap)

        val atCap = BlockDecisionEngine.evaluate(
            packageName = "com.social.app",
            rule = rule,
            todayUsage = AppUsageStats("com.social.app", foregroundTimeMs = 5 * 60_000L, openCount = 3),
            beastModeEndEpochMs = 0L,
            nowEpochMs = 1_000L,
            isProtectedSystemPackage = false,
        )
        assertEquals(BlockDecision.AllowWithRemainingBudget(25 * 60_000L), atCap)

        val overCap = BlockDecisionEngine.evaluate(
            packageName = "com.social.app",
            rule = rule,
            todayUsage = AppUsageStats("com.social.app", foregroundTimeMs = 5 * 60_000L, openCount = 4),
            beastModeEndEpochMs = 0L,
            nowEpochMs = 1_000L,
            isProtectedSystemPackage = false,
        )
        assertEquals(
            BlockDecision.Block(BlockReason.OpenCountLimitReached(opensUsed = 4, maxOpens = 3)),
            overCap,
        )
    }
}
