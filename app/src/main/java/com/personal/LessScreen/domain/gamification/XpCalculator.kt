package com.personal.LessScreen.domain.gamification

import kotlin.math.roundToInt

/**
 * Pure Kotlin XP, streak, and level progression calculator.
 */
object XpCalculator {

    private const val BASE_XP_GOAL_MET = 100
    private const val BASE_XP_PARTICIPATION = 20
    private const val PER_APP_BONUS_XP = 25
    private const val MAX_APP_BONUS_XP = 150
    private const val PER_BEAST_SESSION_XP = 40
    private const val MAX_BEAST_SESSION_XP = 120
    private const val MAX_STREAK_TIERS = 5

    fun evaluateDay(input: DailyEvaluationInput): DailyEvaluationResult {
        val goalMs = input.dailyGoalMinutes.coerceAtLeast(1) * 60_000L
        val metGoal = input.totalScreenTimeMs <= goalMs

        val keptUnder = input.restrictedAppResults.count { it.metLimit }
        val totalRestricted = input.restrictedAppResults.size

        val baseXp = when {
            metGoal -> BASE_XP_GOAL_MET
            keptUnder > 0 -> BASE_XP_PARTICIPATION
            else -> 0
        }

        val newStreak = if (metGoal) input.previousStreak.coerceAtLeast(0) + 1 else 0
        val appBonusXp = (keptUnder * PER_APP_BONUS_XP).coerceAtMost(MAX_APP_BONUS_XP)
        val beastModeBonusXp =
            (input.beastModeSessionsCompleted.coerceAtLeast(0) * PER_BEAST_SESSION_XP)
                .coerceAtMost(MAX_BEAST_SESSION_XP)

        val streakTier = (newStreak / 7).coerceAtMost(MAX_STREAK_TIERS)
        val streakMultiplier = 1.0 + streakTier * 0.10
        val rawXp = baseXp + appBonusXp + beastModeBonusXp
        val totalXpEarned = (rawXp * streakMultiplier).roundToInt()

        return DailyEvaluationResult(
            metScreenTimeGoal = metGoal,
            restrictedAppsKeptUnderLimit = keptUnder,
            restrictedAppsTotal = totalRestricted,
            baseXp = baseXp,
            appBonusXp = appBonusXp,
            beastModeBonusXp = beastModeBonusXp,
            streakMultiplier = streakMultiplier,
            totalXpEarned = totalXpEarned,
            newStreak = newStreak,
        )
    }

    /**
     * Quadratic-gentle level curve:
     * L1 = 0, L2 = 250, L3 = 750, L4 = 1500, L5 = 2500...
     */
    fun xpThresholdForLevel(level: Int): Int {
        if (level <= 1) return 0
        return 250 * level * (level - 1) / 2
    }

    fun calculateLevelProgress(totalXp: Int): LevelProgress {
        val safeXp = totalXp.coerceAtLeast(0)
        var level = 1
        while (safeXp >= xpThresholdForLevel(level + 1)) {
            level++
        }
        val currentFloor = xpThresholdForLevel(level)
        val nextThreshold = xpThresholdForLevel(level + 1)
        val span = (nextThreshold - currentFloor).coerceAtLeast(1)
        val intoLevel = safeXp - currentFloor
        val fraction = (intoLevel.toFloat() / span.toFloat()).coerceIn(0f, 1f)

        return LevelProgress(
            level = level,
            title = rankTitleForLevel(level),
            totalXp = safeXp,
            xpIntoCurrentLevel = intoLevel,
            xpNeededForNextLevel = span,
            progressFraction = fraction,
        )
    }

    fun rankTitleForLevel(level: Int): String = when {
        level <= 2 -> "Mindful Beginner"
        level <= 4 -> "Focus Builder"
        level <= 7 -> "Digital Minimalist"
        level <= 10 -> "Deep Work Adept"
        else -> "Present Master"
    }
}
