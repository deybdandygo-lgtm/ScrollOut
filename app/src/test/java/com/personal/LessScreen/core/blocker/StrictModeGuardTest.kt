package com.personal.LessScreen.core.blocker

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StrictModeGuardTest {

    private class FakeStrictModeProvider(initialEndMs: Long = 0L) : StrictModeStateProvider {
        private val _flow = MutableStateFlow(initialEndMs)
        override val beastModeEndEpochMs: StateFlow<Long> = _flow
        fun setEndMs(value: Long) {
            _flow.value = value
        }
    }

    @Test
    fun `isBeastModeActiveNow and isLimitEditingLocked respect boundary at endEpochMs`() {
        var now = 1_000L
        val provider = FakeStrictModeProvider(initialEndMs = 0L)
        val guard = StrictModeGuard(provider) { now }

        assertFalse(guard.isBeastModeActiveNow())
        assertFalse(guard.isLimitEditingLocked())
        assertEquals(0L, guard.remainingMillis())

        provider.setEndMs(5_000L)
        assertTrue(guard.isBeastModeActiveNow())
        assertTrue(guard.isLimitEditingLocked())
        assertEquals(4_000L, guard.remainingMillis())

        now = 5_000L
        assertFalse(guard.isBeastModeActiveNow())
        assertFalse(guard.isLimitEditingLocked())
        assertEquals(0L, guard.remainingMillis())

        now = 6_000L
        assertFalse(guard.isBeastModeActiveNow())
        assertEquals(0L, guard.remainingMillis())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `observeUiState emits active countdown and transitions to inactive on expiry`() = runTest {
        var now = 1_000L
        val provider = FakeStrictModeProvider(initialEndMs = 2_500L)
        val guard = StrictModeGuard(provider) { now }

        val emissions = mutableListOf<BeastModeUiState>()
        val job = launch {
            guard.observeUiState(tickIntervalMs = 1_000L)
                .take(3)
                .toList(emissions)
        }

        advanceTimeBy(1L)
        assertEquals(1, emissions.size)
        assertTrue(emissions[0].isActive)
        assertEquals(1_500L, emissions[0].remainingMs)

        now = 2_000L
        advanceTimeBy(1_000L)
        assertEquals(2, emissions.size)
        assertTrue(emissions[1].isActive)
        assertEquals(500L, emissions[1].remainingMs)

        now = 2_500L
        advanceTimeBy(500L)
        assertEquals(3, emissions.size)
        assertFalse(emissions[2].isActive)
        assertEquals(0L, emissions[2].remainingMs)

        job.cancel()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `canceling active beast mode unlocks immediately and transitions ui state`() = runTest {
        val now = 1_000L
        val provider = FakeStrictModeProvider(initialEndMs = 60_000L)
        val guard = StrictModeGuard(provider) { now }

        assertTrue(guard.isLimitEditingLocked())

        val emissions = mutableListOf<BeastModeUiState>()
        val job = launch {
            guard.observeUiState(tickIntervalMs = 1_000L)
                .take(2)
                .toList(emissions)
        }

        advanceTimeBy(1L)
        assertTrue(emissions[0].isActive)

        // Simulate early cancellation resetting endEpochMs to 0L
        provider.setEndMs(0L)
        advanceTimeBy(1L)

        assertFalse(guard.isLimitEditingLocked())
        assertEquals(0L, guard.remainingMillis())
        assertEquals(2, emissions.size)
        assertFalse(emissions[1].isActive)

        job.cancel()
    }
}
