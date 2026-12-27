package com.personal.LessScreen.core.blocker

import com.personal.LessScreen.core.usage.AppUsageStats

/**
 * Pure Kotlin decision engine for evaluating whether a foreground package should be allowed,
 * allowed with a remaining time budget, or blocked immediately.
 */
object BlockDecisionEngine {

    private const val ONE_MINUTE_WARNING_MS = 15_000L
    private const val DEFAULT_WARNING_MS = 60_000L

    fun evaluate(
        packageName: String,
        rule: AppBlockRule?,
        todayUsage: AppUsageStats,
        beastModeEndEpochMs: Long,
        nowEpochMs: Long,
        isProtectedSystemPackage: Boolean,
        elapsedSessionMs: Long = 0L,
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

        val dailyLimitMinutes = rule.dailyLimitMinutes
        val dailyRemainingMs: Long? = if (dailyLimitMinutes != null) {
            val dailyLimitMs = dailyLimitMinutes.coerceAtLeast(0) * 60_000L
            if (todayUsage.foregroundTimeMs >= dailyLimitMs) {
                return BlockDecision.Block(
                    BlockReason.DailyTimeLimitReached(
                        usedMinutes = (todayUsage.foregroundTimeMs / 60_000L).toInt(),
                        limitMinutes = dailyLimitMinutes,
                    )
                )
            }
            dailyLimitMs - todayUsage.foregroundTimeMs
        } else {
            null
        }

        val perOpenLimitMinutes = rule.perOpenLimitMinutes
        val perOpenRemainingMs: Long? = if (perOpenLimitMinutes != null) {
            val perOpenLimitMs = perOpenLimitMinutes.coerceAtLeast(0) * 60_000L
            if (elapsedSessionMs >= perOpenLimitMs) {
                return BlockDecision.Block(
                    BlockReason.PerOpenTimeLimitReached(
                        sessionLimitMinutes = perOpenLimitMinutes,
                        opensUsedToday = todayUsage.openCount.coerceAtLeast(1),
                        maxDailyOpens = maxOpens,
                    )
                )
            }
            perOpenLimitMs - elapsedSessionMs
        } else {
            null
        }

        val bindingRemainingMs = listOfNotNull(dailyRemainingMs, perOpenRemainingMs).minOrNull()
        return if (bindingRemainingMs != null) {
            BlockDecision.AllowWithRemainingBudget(remainingMs = bindingRemainingMs)
        } else {
            BlockDecision.Allow
        }
    }

    /**
     * Returns the warning threshold (60s normally, 15s for 1-minute limits) for whichever time cap
     * expires first, or null if no time cap is active.
     */
    fun computeWarningThresholdMs(
        rule: AppBlockRule,
        perOpenRemainingMs: Long?,
        dailyRemainingMs: Long?,
    ): Long? {
        val bindingLimitMinutes: Int = when {
            perOpenRemainingMs != null && dailyRemainingMs != null -> {
                if (perOpenRemainingMs <= dailyRemainingMs) {
                    rule.perOpenLimitMinutes
                } else {
                    rule.dailyLimitMinutes
                }
            }
            perOpenRemainingMs != null -> rule.perOpenLimitMinutes
            dailyRemainingMs != null -> rule.dailyLimitMinutes
            else -> null
        } ?: return null

        return if (bindingLimitMinutes <= 1) ONE_MINUTE_WARNING_MS else DEFAULT_WARNING_MS
    }
}
