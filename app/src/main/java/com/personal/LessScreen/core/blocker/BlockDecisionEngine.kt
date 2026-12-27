package com.personal.LessScreen.core.blocker

import com.personal.LessScreen.core.usage.AppUsageStats

/**
 * Pure Kotlin decision engine for evaluating whether a foreground package should be allowed,
 * allowed with a remaining time budget, or blocked immediately.
 */
object BlockDecisionEngine {

    fun evaluate(
        packageName: String,
        rule: AppBlockRule?,
        todayUsage: AppUsageStats,
        beastModeEndEpochMs: Long,
        nowEpochMs: Long,
        isProtectedSystemPackage: Boolean,
    ): BlockDecision {
        if (isProtectedSystemPackage) {
            return BlockDecision.Allow
        }

        val isBeastModeActive = beastModeEndEpochMs > nowEpochMs
        if (isBeastModeActive && packageName == ProtectedPackages.ANDROID_SETTINGS) {
            return BlockDecision.Block(BlockReason.BeastModeSettingsLocked(beastModeEndEpochMs))
        }

        if (rule == null || !rule.isEnabled) {
            return BlockDecision.Allow
        }

        if (isBeastModeActive && rule.blockInBeastMode) {
            return BlockDecision.Block(BlockReason.BeastModeActive(beastModeEndEpochMs))
        }

        val maxOpens = rule.maxDailyOpens
        if (maxOpens != null && todayUsage.openCount > maxOpens) {
            return BlockDecision.Block(
                BlockReason.OpenCountLimitReached(
                    opensUsed = todayUsage.openCount,
                    maxOpens = maxOpens,
                )
            )
        }

        val limitMinutes = rule.dailyLimitMinutes
        if (limitMinutes != null) {
            val limitMs = limitMinutes.coerceAtLeast(0) * 60_000L
            if (todayUsage.foregroundTimeMs >= limitMs) {
                return BlockDecision.Block(
                    BlockReason.DailyTimeLimitReached(
                        usedMinutes = (todayUsage.foregroundTimeMs / 60_000L).toInt(),
                        limitMinutes = limitMinutes,
                    )
                )
            }
            return BlockDecision.AllowWithRemainingBudget(
                remainingMs = limitMs - todayUsage.foregroundTimeMs,
            )
        }

        return BlockDecision.Allow
    }
}
