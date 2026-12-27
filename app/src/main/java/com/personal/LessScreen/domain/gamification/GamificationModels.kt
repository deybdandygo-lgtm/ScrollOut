package com.personal.LessScreen.domain.gamification

data class AppLimitOutcome(
    val packageName: String,
    val metLimit: Boolean,
)

data class DailyEvaluationInput(
    val dateIso: String,
    val totalScreenTimeMs: Long,
    val dailyGoalMinutes: Int,
    val restrictedAppResults: List<AppLimitOutcome>,
    val beastModeSessionsCompleted: Int,
    val previousStreak: Int,
)

data class DailyEvaluationResult(
    val metScreenTimeGoal: Boolean,
    val restrictedAppsKeptUnderLimit: Int,
    val restrictedAppsTotal: Int,
    val baseXp: Int,
    val appBonusXp: Int,
    val beastModeBonusXp: Int,
    val streakMultiplier: Double,
    val totalXpEarned: Int,
    val newStreak: Int,
)

data class LevelProgress(
    val level: Int,
    val title: String,
    val totalXp: Int,
    val xpIntoCurrentLevel: Int,
    val xpNeededForNextLevel: Int,
    val progressFraction: Float,
)

data class StreakAndLevelSummary(
    val currentStreak: Int,
    val levelProgress: LevelProgress,
)
