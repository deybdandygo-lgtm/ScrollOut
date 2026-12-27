package com.personal.LessScreen.core.blocker

data class SessionNotificationText(
    val title: String,
    val body: String,
)

/**
 * Pure Kotlin formatter for the live ongoing session notification.
 */
object SessionNotificationFormatter {

    fun format(snapshot: ActiveSessionSnapshot): SessionNotificationText {
        val parts = mutableListOf<String>()

        snapshot.maxDailyOpens?.let { maxOpens ->
            parts.add("Open ${snapshot.opensUsedToday}/$maxOpens")
        }

        if (snapshot.perOpenLimitMinutes != null) {
            val perOpenCapMs = snapshot.perOpenLimitMinutes.coerceAtLeast(0) * 60_000L
            parts.add("Session ${formatMmSs(snapshot.elapsedSessionMs)} / ${formatMmSs(perOpenCapMs)}")
        } else if (snapshot.dailyLimitMinutes != null) {
            parts.add("Session ${formatMmSs(snapshot.elapsedSessionMs)}")
        }

        snapshot.dailyLimitMinutes?.let { dailyLimit ->
            val usedMinutes = (snapshot.liveTodayUsageMs / 60_000L).toInt()
            parts.add("Today $usedMinutes/$dailyLimit min")
        }

        val body = if (parts.isEmpty()) {
            snapshot.appLabel
        } else {
            "${snapshot.appLabel} • ${parts.joinToString(" • ")}"
        }

        val title = when {
            snapshot.isWarningActive && snapshot.remainingBudgetMs != null ->
                "${snapshot.appLabel} • ${formatMmSs(snapshot.remainingBudgetMs)} left — Wrapping up"
            snapshot.remainingBudgetMs != null ->
                "${snapshot.appLabel} • ${formatMmSs(snapshot.remainingBudgetMs)} left"
            snapshot.maxDailyOpens != null ->
                "${snapshot.appLabel} • Open ${snapshot.opensUsedToday}/${snapshot.maxDailyOpens}"
            else ->
                "${snapshot.appLabel} • Active"
        }

        return SessionNotificationText(title = title, body = body)
    }

    fun formatMmSs(durationMs: Long): String {
        val totalSeconds = (durationMs / 1_000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "$minutes:%02d".format(seconds)
    }
}
