package com.personal.LessScreen.core.blocker

import com.personal.LessScreen.core.usage.AppUsageStats
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ActiveSessionSnapshot(
    val packageName: String,
    val appLabel: String,
    val elapsedSessionMs: Long,
    val perOpenLimitMinutes: Int?,
    val liveTodayUsageMs: Long,
    val dailyLimitMinutes: Int?,
    val opensUsedToday: Int,
    val maxDailyOpens: Int?,
    val remainingBudgetMs: Long?,
    val isWarningActive: Boolean,
)

data class PausedSession(
    val packageName: String,
    val appLabel: String,
    val elapsedSessionMs: Long,
    val liveTodayUsageMs: Long,
    val opensUsedToday: Int,
    val warningAlreadyFired: Boolean,
    val localDayEpochDay: Long,
)

/**
 * Pure Kotlin, Compose-free active session engine.
 *
 * Runs a lightweight 1-second ticker ONLY while a restricted app with a time limit is in the
 * foreground, calculating live usage as `baselineTodayUsageMs + elapsedSessionMs` so mid-session
 * limits enforce down to the exact second even when UsageStatsManager lags.
 */
class ActiveSessionMonitor(
    private val scope: CoroutineScope,
    private val monotonicClockMs: () -> Long,
    private val epochClockMs: () -> Long,
    private val dayEpochDayProvider: () -> Long = {
        Instant.ofEpochMilli(epochClockMs()).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
    },
    private val tickIntervalMs: Long = 1_000L,
    private val onTick: (ActiveSessionSnapshot) -> Unit,
    private val onWarningTriggered: (ActiveSessionSnapshot) -> Unit,
    private val onLimitReached: suspend (packageName: String, reason: BlockReason) -> Unit,
    private val onSessionEnded: () -> Unit,
) {

    @Volatile
    var activePackageName: String? = null
        private set

    @Volatile
    var pausedSessionBeforeScreenOff: PausedSession? = null
        private set

    private val lock = Any()
    private var tickerJob: Job? = null
    private var activeAppLabel: String = ""
    private var segmentStartMonotonicMs: Long = 0L
    private var priorElapsedSessionMs: Long = 0L
    private var baselineForegroundMs: Long = 0L
    private var opensUsedToday: Int = 1
    private var warningFired: Boolean = false

    fun startSession(
        packageName: String,
        appLabel: String,
        baselineUsage: AppUsageStats,
        ruleProvider: () -> AppBlockRule?,
        beastModeEndProvider: () -> Long,
    ) {
        synchronized(lock) {
            if (activePackageName == packageName) {
                return
            }
            pausedSessionBeforeScreenOff = null
        }

        stopSession()

        val initialRule = ruleProvider()
        if (initialRule == null || !initialRule.isEnabled) return
        if (
            initialRule.dailyLimitMinutes == null &&
            initialRule.perOpenLimitMinutes == null &&
            initialRule.maxDailyOpens == null
        ) {
            return
        }

        beginTracking(
            packageName = packageName,
            appLabel = appLabel,
            priorElapsedMs = 0L,
            baselineMs = baselineUsage.foregroundTimeMs,
            opensToday = baselineUsage.openCount.coerceAtLeast(1),
            initialWarningFired = false,
            ruleProvider = ruleProvider,
            beastModeEndProvider = beastModeEndProvider,
        )
    }

    fun stopSession() {
        val hadSession: Boolean
        val jobToCancel: Job?
        synchronized(lock) {
            hadSession = activePackageName != null || tickerJob != null
            jobToCancel = tickerJob
            tickerJob = null
            activePackageName = null
            activeAppLabel = ""
            segmentStartMonotonicMs = 0L
            priorElapsedSessionMs = 0L
            baselineForegroundMs = 0L
            opensUsedToday = 1
            warningFired = false
        }
        jobToCancel?.cancel()
        if (hadSession) {
            onSessionEnded()
        }
    }

    fun pauseForScreenOff(): PausedSession? {
        val paused: PausedSession?
        val hadSession: Boolean
        val jobToCancel: Job?
        synchronized(lock) {
            val pkg = activePackageName
            hadSession = pkg != null || tickerJob != null
            jobToCancel = tickerJob
            tickerJob = null
            if (pkg != null) {
                val segmentElapsed = (monotonicClockMs() - segmentStartMonotonicMs).coerceAtLeast(0L)
                paused = PausedSession(
                    packageName = pkg,
                    appLabel = activeAppLabel,
                    elapsedSessionMs = priorElapsedSessionMs + segmentElapsed,
                    liveTodayUsageMs = baselineForegroundMs + segmentElapsed,
                    opensUsedToday = opensUsedToday,
                    warningAlreadyFired = warningFired,
                    localDayEpochDay = dayEpochDayProvider(),
                )
                pausedSessionBeforeScreenOff = paused
            } else {
                paused = null
                pausedSessionBeforeScreenOff = null
            }
            activePackageName = null
            activeAppLabel = ""
            segmentStartMonotonicMs = 0L
            priorElapsedSessionMs = 0L
            baselineForegroundMs = 0L
            opensUsedToday = 1
            warningFired = false
        }
        jobToCancel?.cancel()
        if (hadSession) {
            onSessionEnded()
        }
        return paused
    }

    fun clearPausedSession() {
        synchronized(lock) {
            pausedSessionBeforeScreenOff = null
        }
    }

    suspend fun resumeAfterUnlock(
        freshTodayUsage: AppUsageStats,
        ruleProvider: () -> AppBlockRule?,
        beastModeEndProvider: () -> Long,
    ): Boolean {
        val paused = synchronized(lock) {
            val p = pausedSessionBeforeScreenOff
            pausedSessionBeforeScreenOff = null
            p
        } ?: return false

        if (paused.localDayEpochDay != dayEpochDayProvider()) {
            return false
        }

        val rule = ruleProvider()
        val resumedBaselineMs = maxOf(freshTodayUsage.foregroundTimeMs, paused.liveTodayUsageMs)
        val resumedOpens = paused.opensUsedToday
        val liveUsage = AppUsageStats(
            packageName = paused.packageName,
            foregroundTimeMs = resumedBaselineMs,
            openCount = resumedOpens,
        )

        val decision = BlockDecisionEngine.evaluate(
            packageName = paused.packageName,
            rule = rule,
            todayUsage = liveUsage,
            beastModeEndEpochMs = beastModeEndProvider(),
            nowEpochMs = epochClockMs(),
            isProtectedSystemPackage = false,
            elapsedSessionMs = paused.elapsedSessionMs,
        )

        if (decision is BlockDecision.Block) {
            onLimitReached(paused.packageName, decision.reason)
            return true
        }

        if (rule == null || !rule.isEnabled) return false
        if (
            rule.dailyLimitMinutes == null &&
            rule.perOpenLimitMinutes == null &&
            rule.maxDailyOpens == null
        ) {
            return false
        }

        beginTracking(
            packageName = paused.packageName,
            appLabel = paused.appLabel,
            priorElapsedMs = paused.elapsedSessionMs,
            baselineMs = resumedBaselineMs,
            opensToday = resumedOpens,
            initialWarningFired = paused.warningAlreadyFired,
            ruleProvider = ruleProvider,
            beastModeEndProvider = beastModeEndProvider,
        )
        return true
    }

    private fun beginTracking(
        packageName: String,
        appLabel: String,
        priorElapsedMs: Long,
        baselineMs: Long,
        opensToday: Int,
        initialWarningFired: Boolean,
        ruleProvider: () -> AppBlockRule?,
        beastModeEndProvider: () -> Long,
    ) {
        val startMonotonic = monotonicClockMs()
        synchronized(lock) {
            activePackageName = packageName
            activeAppLabel = appLabel
            segmentStartMonotonicMs = startMonotonic
            priorElapsedSessionMs = priorElapsedMs
            baselineForegroundMs = baselineMs
            opensUsedToday = opensToday
            warningFired = initialWarningFired
        }

        val initialRule = ruleProvider() ?: run {
            stopSession()
            return
        }
        val initialSnapshot = buildSnapshot(
            packageName = packageName,
            appLabel = appLabel,
            rule = initialRule,
            elapsedSessionMs = priorElapsedMs,
            liveTodayUsageMs = baselineMs,
            opensToday = opensToday,
            warningActive = initialWarningFired,
        )

        val initialWarningThreshold = computeWarningThreshold(initialRule, priorElapsedMs, baselineMs)
        val shouldWarnImmediately = synchronized(lock) {
            if (
                !warningFired &&
                initialSnapshot.remainingBudgetMs != null &&
                initialWarningThreshold != null &&
                initialSnapshot.remainingBudgetMs <= initialWarningThreshold
            ) {
                warningFired = true
                true
            } else {
                false
            }
        }

        if (shouldWarnImmediately) {
            onWarningTriggered(initialSnapshot.copy(isWarningActive = true))
        } else {
            onTick(initialSnapshot)
        }

        // Open-count-only rules show a static ongoing notification with no 1-second ticker.
        if (initialRule.dailyLimitMinutes == null && initialRule.perOpenLimitMinutes == null) {
            return
        }

        val job = scope.launch {
            while (isActive) {
                delay(tickIntervalMs)
                if (activePackageName != packageName) break

                val segmentElapsed = (monotonicClockMs() - startMonotonic).coerceAtLeast(0L)
                val totalElapsed = priorElapsedMs + segmentElapsed
                val liveTodayMs = baselineMs + segmentElapsed
                val currentRule = ruleProvider()

                if (currentRule == null || !currentRule.isEnabled) {
                    stopSession()
                    break
                }

                val liveUsage = AppUsageStats(
                    packageName = packageName,
                    foregroundTimeMs = liveTodayMs,
                    openCount = opensToday,
                )
                val decision = BlockDecisionEngine.evaluate(
                    packageName = packageName,
                    rule = currentRule,
                    todayUsage = liveUsage,
                    beastModeEndEpochMs = beastModeEndProvider(),
                    nowEpochMs = epochClockMs(),
                    isProtectedSystemPackage = false,
                    elapsedSessionMs = totalElapsed,
                )

                if (decision is BlockDecision.Block) {
                    stopSession()
                    onLimitReached(packageName, decision.reason)
                    break
                }

                val threshold = computeWarningThreshold(currentRule, totalElapsed, liveTodayMs)
                val snapshot = buildSnapshot(
                    packageName = packageName,
                    appLabel = appLabel,
                    rule = currentRule,
                    elapsedSessionMs = totalElapsed,
                    liveTodayUsageMs = liveTodayMs,
                    opensToday = opensToday,
                    warningActive = warningFired,
                )

                val triggerWarningNow = synchronized(lock) {
                    if (
                        !warningFired &&
                        snapshot.remainingBudgetMs != null &&
                        threshold != null &&
                        snapshot.remainingBudgetMs <= threshold
                    ) {
                        warningFired = true
                        true
                    } else {
                        false
                    }
                }

                if (triggerWarningNow) {
                    onWarningTriggered(snapshot.copy(isWarningActive = true))
                } else {
                    onTick(snapshot)
                }

                if (currentRule.dailyLimitMinutes == null && currentRule.perOpenLimitMinutes == null) {
                    break
                }
            }
        }

        synchronized(lock) {
            if (activePackageName == packageName) {
                tickerJob = job
            } else {
                job.cancel()
            }
        }
    }

    private fun buildSnapshot(
        packageName: String,
        appLabel: String,
        rule: AppBlockRule,
        elapsedSessionMs: Long,
        liveTodayUsageMs: Long,
        opensToday: Int,
        warningActive: Boolean,
    ): ActiveSessionSnapshot {
        val dailyRemainingMs = rule.dailyLimitMinutes?.let {
            (it.coerceAtLeast(0) * 60_000L - liveTodayUsageMs).coerceAtLeast(0L)
        }
        val perOpenRemainingMs = rule.perOpenLimitMinutes?.let {
            (it.coerceAtLeast(0) * 60_000L - elapsedSessionMs).coerceAtLeast(0L)
        }
        val remainingBudgetMs = listOfNotNull(dailyRemainingMs, perOpenRemainingMs).minOrNull()

        return ActiveSessionSnapshot(
            packageName = packageName,
            appLabel = appLabel,
            elapsedSessionMs = elapsedSessionMs,
            perOpenLimitMinutes = rule.perOpenLimitMinutes,
            liveTodayUsageMs = liveTodayUsageMs,
            dailyLimitMinutes = rule.dailyLimitMinutes,
            opensUsedToday = opensToday,
            maxDailyOpens = rule.maxDailyOpens,
            remainingBudgetMs = remainingBudgetMs,
            isWarningActive = warningActive,
        )
    }

    private fun computeWarningThreshold(
        rule: AppBlockRule,
        elapsedSessionMs: Long,
        liveTodayUsageMs: Long,
    ): Long? {
        val dailyRemainingMs = rule.dailyLimitMinutes?.let {
            (it.coerceAtLeast(0) * 60_000L - liveTodayUsageMs).coerceAtLeast(0L)
        }
        val perOpenRemainingMs = rule.perOpenLimitMinutes?.let {
            (it.coerceAtLeast(0) * 60_000L - elapsedSessionMs).coerceAtLeast(0L)
        }
        return BlockDecisionEngine.computeWarningThresholdMs(
            rule = rule,
            perOpenRemainingMs = perOpenRemainingMs,
            dailyRemainingMs = dailyRemainingMs,
        )
    }
}
