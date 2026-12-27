package com.personal.LessScreen.core.blocker

/**
 * Pure Kotlin state-transition tracker for Beast Mode sessions.
 * Ensures early cancellation unlocks immediately without awarding a completed session bonus,
 * while natural timer expiration credits the session idempotently.
 */
data class BeastModeSessionSnapshot(
    val activeEndEpochMs: Long = 0L,
    val pendingSessionDateIso: String = "",
    val completedSessionsDateIso: String = "",
    val completedSessionsCount: Int = 0,
)

object BeastModeSessionTracker {

    fun finalizeIfExpired(
        snapshot: BeastModeSessionSnapshot,
        nowEpochMs: Long,
    ): BeastModeSessionSnapshot {
        if (snapshot.activeEndEpochMs <= 0L || nowEpochMs < snapshot.activeEndEpochMs) {
            return snapshot
        }
        val sessionDate = snapshot.pendingSessionDateIso
        val updatedCount = if (sessionDate.isBlank()) {
            snapshot.completedSessionsCount
        } else if (snapshot.completedSessionsDateIso == sessionDate) {
            snapshot.completedSessionsCount + 1
        } else {
            1
        }
        val updatedDate = sessionDate.ifBlank { snapshot.completedSessionsDateIso }
        return snapshot.copy(
            activeEndEpochMs = 0L,
            pendingSessionDateIso = "",
            completedSessionsDateIso = updatedDate,
            completedSessionsCount = updatedCount,
        )
    }

    fun onStart(
        snapshot: BeastModeSessionSnapshot,
        durationMinutes: Int,
        nowEpochMs: Long,
        todayIso: String,
        maxMinutes: Int = 720,
    ): BeastModeSessionSnapshot {
        val finalized = finalizeIfExpired(snapshot, nowEpochMs)
        val clampedMinutes = durationMinutes.coerceIn(1, maxMinutes)
        val candidateEnd = nowEpochMs + clampedMinutes * 60_000L
        return finalized.copy(
            activeEndEpochMs = maxOf(finalized.activeEndEpochMs, candidateEnd),
            pendingSessionDateIso = todayIso,
        )
    }

    fun onCancel(snapshot: BeastModeSessionSnapshot): BeastModeSessionSnapshot =
        snapshot.copy(
            activeEndEpochMs = 0L,
            pendingSessionDateIso = "",
        )

    fun completedCountForDate(
        snapshot: BeastModeSessionSnapshot,
        dateIso: String,
        nowEpochMs: Long,
    ): Int {
        val finalized = finalizeIfExpired(snapshot, nowEpochMs)
        return if (finalized.completedSessionsDateIso == dateIso) {
            finalized.completedSessionsCount
        } else {
            0
        }
    }
}
