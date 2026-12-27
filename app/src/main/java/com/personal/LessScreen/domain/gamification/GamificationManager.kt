package com.personal.LessScreen.domain.gamification

import com.personal.LessScreen.data.local.entity.DailyXpRecordEntity

/**
 * Isolated domain coordinator for XP, daily streaks, and level calculations.
 */
class GamificationManager {

    fun evaluateDay(input: DailyEvaluationInput): DailyEvaluationResult =
        XpCalculator.evaluateDay(input)

    fun buildDailyXpRecord(input: DailyEvaluationInput): DailyXpRecordEntity {
        val result = evaluateDay(input)
        return DailyXpRecordEntity(
            dateIso = input.dateIso,
            totalScreenTimeMs = input.totalScreenTimeMs,
            dailyGoalMinutes = input.dailyGoalMinutes,
            metScreenTimeGoal = result.metScreenTimeGoal,
            restrictedAppsKeptUnderLimit = result.restrictedAppsKeptUnderLimit,
            restrictedAppsTotal = result.restrictedAppsTotal,
            beastModeSessionsCompleted = input.beastModeSessionsCompleted,
            xpEarned = result.totalXpEarned,
            streakAfterDay = result.newStreak,
            reviewDismissed = false,
        )
    }

    fun computeLevelProgress(totalXp: Int): LevelProgress =
        XpCalculator.calculateLevelProgress(totalXp)
}
