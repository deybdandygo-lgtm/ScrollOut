package com.personal.LessScreen.core.blocker

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transformLatest

data class BeastModeUiState(
    val isActive: Boolean = false,
    val endEpochMs: Long = 0L,
    val remainingMs: Long = 0L,
)

/**
 * Single source of truth for Beast Mode active/locked state across
 * [AppBlockerService], BlockerRepository, and Compose UI.
 *
 * Locks `com.android.settings` and in-app limit editing until `endEpochMs` expires
 * or the user explicitly confirms early cancellation via `PreferencesManager.cancelBeastMode()`.
 */
class StrictModeGuard(
    private val strictModeStateProvider: StrictModeStateProvider,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun isBeastModeActiveNow(nowEpochMs: Long = clock()): Boolean =
        strictModeStateProvider.beastModeEndEpochMs.value > nowEpochMs

    fun isLimitEditingLocked(nowEpochMs: Long = clock()): Boolean =
        isBeastModeActiveNow(nowEpochMs)

    fun remainingMillis(nowEpochMs: Long = clock()): Long =
        (strictModeStateProvider.beastModeEndEpochMs.value - nowEpochMs).coerceAtLeast(0L)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeUiState(tickIntervalMs: Long = 1_000L): Flow<BeastModeUiState> =
        strictModeStateProvider.beastModeEndEpochMs.transformLatest { endMs ->
            if (endMs <= clock()) {
                emit(BeastModeUiState(isActive = false, endEpochMs = 0L, remainingMs = 0L))
                return@transformLatest
            }
            while (true) {
                val now = clock()
                val remaining = (endMs - now).coerceAtLeast(0L)
                if (remaining <= 0L) break
                emit(
                    BeastModeUiState(
                        isActive = true,
                        endEpochMs = endMs,
                        remainingMs = remaining,
                    )
                )
                delay(minOf(tickIntervalMs, remaining.coerceAtLeast(50L)))
            }
            emit(BeastModeUiState(isActive = false, endEpochMs = 0L, remainingMs = 0L))
        }
}
