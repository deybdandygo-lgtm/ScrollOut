package com.personal.LessScreen.core.blocker

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class AppBlockRule(
    val packageName: String,
    val isEnabled: Boolean = true,
    val dailyLimitMinutes: Int? = null,
    val perOpenLimitMinutes: Int? = null,
    val maxDailyOpens: Int? = null,
    val blockInBeastMode: Boolean = false,
)

sealed interface BlockReason {
    data class DailyTimeLimitReached(val usedMinutes: Int, val limitMinutes: Int) : BlockReason
    data class PerOpenTimeLimitReached(
        val sessionLimitMinutes: Int,
        val opensUsedToday: Int,
        val maxDailyOpens: Int?,
    ) : BlockReason
    data class OpenCountLimitReached(val opensUsed: Int, val maxOpens: Int) : BlockReason
    data class BeastModeActive(val endEpochMs: Long) : BlockReason
    data class BeastModeSettingsLocked(val endEpochMs: Long) : BlockReason
}

sealed interface BlockDecision {
    data object Allow : BlockDecision
    data class AllowWithRemainingBudget(val remainingMs: Long) : BlockDecision
    data class Block(val reason: BlockReason) : BlockDecision
}

/**
 * Clean read-only interface consumed by [AppBlockerService].
 * Swapped from [InMemoryMvpRuleProvider] (Phase 1) to Room-backed BlockerRepository (Phase 2).
 */
interface BlockingRuleProvider {
    val rulesFlow: StateFlow<Map<String, AppBlockRule>>
}

/**
 * Clean read-only interface for Beast Mode strict focus state.
 */
interface StrictModeStateProvider {
    val beastModeEndEpochMs: StateFlow<Long>
}

/**
 * Lightweight Phase 1 rule provider for testing the blocker end-to-end before Phase 2 Room integration.
 */
class InMemoryMvpRuleProvider : BlockingRuleProvider {
    private val _rulesFlow = MutableStateFlow<Map<String, AppBlockRule>>(emptyMap())
    override val rulesFlow: StateFlow<Map<String, AppBlockRule>> = _rulesFlow.asStateFlow()

    fun upsertRule(rule: AppBlockRule) {
        _rulesFlow.update { current -> current + (rule.packageName to rule) }
    }

    fun removeRule(packageName: String) {
        _rulesFlow.update { current -> current - packageName }
    }

    fun clearAll() {
        _rulesFlow.value = emptyMap()
    }
}

class NoOpStrictModeStateProvider : StrictModeStateProvider {
    private val _beastModeEndEpochMs = MutableStateFlow(0L)
    override val beastModeEndEpochMs: StateFlow<Long> = _beastModeEndEpochMs.asStateFlow()
}
