package com.personal.LessScreen.domain.extensions

import com.personal.LessScreen.core.blocker.BlockReason

/**
 * Extension point for future custom features (e.g., local webhooks, snooze timers, schedules)
 * without coupling core system services or modifying AndroidManifest.xml.
 */
interface BlockerEventHook {
    fun onAppBlocked(packageName: String, reason: BlockReason)
    fun onFocusSessionStarted(endEpochMs: Long) {}
}
