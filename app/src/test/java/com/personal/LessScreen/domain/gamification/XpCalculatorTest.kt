package com.personal.LessScreen.domain.gamification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XpCalculatorTest {

    @Test
    fun `goal met awards base 100 XP and increments streak`() {
        val result = XpCalculator.evaluateDay(
            DailyEvaluationInput(
                dateIso = "2026-12-27",
                totalScreenTimeMs = 90 * 60_000L,
                dailyGoalMinutes = 120,
                restrictedAppResults = emptyList(),
                beastModeSessionsCompleted = 0,
                previousStreak = 4,
            )
        )

        assertTrue(result.metScreenTimeGoal)
        assertEquals(100, result.baseXp)
        assertEquals(5, result.newStreak)
        assertEquals(1.0, result.streakMultiplier, 0.001)
        assertEquals(100, result.totalXpEarned)
    }

    @Test
    fun `goal missed resets streak and gives 20 XP only if at least one app met limit`() {
        val withAppMet = XpCalculator.evaluateDay(
            DailyEvaluationInput(
                dateIso = "2026-12-27",
                totalScreenTimeMs = 150 * 60_000L,
                dailyGoalMinutes = 120,
                restrictedAppResults = listOf(
                    AppLimitOutcome("com.a", metLimit = true),
                    AppLimitOutcome("com.b", metLimit = false),
                ),
                beastModeSessionsCompleted = 0,
                previousStreak = 12,
            )
        )
        assertFalse(withAppMet.metScreenTimeGoal)
        assertEquals(0, withAppMet.newStreak)
        assertEquals(20, withAppMet.baseXp)
        assertEquals(25, withAppMet.appBonusXp)
        assertEquals(45, withAppMet.totalXpEarned)

        val noneMet = XpCalculator.evaluateDay(
            DailyEvaluationInput(
                dateIso = "2026-12-27",
                totalScreenTimeMs = 150 * 60_000L,
                dailyGoalMinutes = 120,
                restrictedAppResults = listOf(AppLimitOutcome("com.b", metLimit = false)),
                beastModeSessionsCompleted = 0,
                previousStreak = 12,
            )
        )
        assertEquals(0, noneMet.newStreak)
        assertEquals(0, noneMet.baseXp)
        assertEquals(0, noneMet.totalXpEarned)
    }

    @Test
    fun `per-app bonus caps at 150 XP and beast mode bonus caps at 120 XP`() {
        val tenApps = (1..10).map { AppLimitOutcome("com.app.$it", metLimit = true) }
        val result = XpCalculator.evaluateDay(
            DailyEvaluationInput(
                dateIso = "2026-12-27",
                totalScreenTimeMs = 60 * 60_000L,
                dailyGoalMinutes = 120,
                restrictedAppResults = tenApps,
                beastModeSessionsCompleted = 5,
                previousStreak = 0,
            )
        )

        assertEquals(150, result.appBonusXp)
        assertEquals(120, result.beastModeBonusXp)
        assertEquals(370, result.totalXpEarned)
    }

    @Test
    fun `streak tier multiplier scales by 10 percent per 7 days up to 1_5x`() {
        val at7Days = XpCalculator.evaluateDay(
            DailyEvaluationInput(
                dateIso = "2026-12-27",
                totalScreenTimeMs = 60 * 60_000L,
                dailyGoalMinutes = 120,
                restrictedAppResults = emptyList(),
                beastModeSessionsCompleted = 0,
                previousStreak = 6, // newStreak = 7
            )
        )
        assertEquals(1.1, at7Days.streakMultiplier, 0.001)
        assertEquals(110, at7Days.totalXpEarned)

        val at70Days = XpCalculator.evaluateDay(
            DailyEvaluationInput(
                dateIso = "2026-12-27",
                totalScreenTimeMs = 60 * 60_000L,
                dailyGoalMinutes = 120,
                restrictedAppResults = emptyList(),
                beastModeSessionsCompleted = 0,
                previousStreak = 69, // newStreak = 70 -> capped at tier 5 (1.5x)
            )
        )
        assertEquals(1.5, at70Days.streakMultiplier, 0.001)
        assertEquals(150, at70Days.totalXpEarned)
    }

    @Test
    fun `level curve and rank titles match specification`() {
        assertEquals(0, XpCalculator.xpThresholdForLevel(1))
        assertEquals(250, XpCalculator.xpThresholdForLevel(2))
        assertEquals(750, XpCalculator.xpThresholdForLevel(3))
        assertEquals(1500, XpCalculator.xpThresholdForLevel(4))

        val lv1 = XpCalculator.calculateLevelProgress(249)
        assertEquals(1, lv1.level)
        assertEquals("Mindful Beginner", lv1.title)
        assertEquals(249, lv1.xpIntoCurrentLevel)
        assertEquals(250, lv1.xpNeededForNextLevel)

        val lv2 = XpCalculator.calculateLevelProgress(250)
        assertEquals(2, lv2.level)
        assertEquals(0, lv2.xpIntoCurrentLevel)

        val lv3 = XpCalculator.calculateLevelProgress(750)
        assertEquals(3, lv3.level)
        assertEquals("Focus Builder", lv3.title)

        val lv4 = XpCalculator.calculateLevelProgress(1500)
        assertEquals(4, lv4.level)
    }
}
