package com.personal.LessScreen.core.blocker

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.personal.LessScreen.LessScreenApp
import com.personal.LessScreen.core.usage.UsageQueryProvider
import com.personal.LessScreen.domain.extensions.BlockerEventHook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Battery-efficient AccessibilityService listening ONLY to TYPE_WINDOW_STATE_CHANGED
 * with canRetrieveWindowContent="false".
 *
 * Strictly decoupled from Jetpack Compose and Gamification logic.
 */
class AppBlockerService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var ruleProvider: BlockingRuleProvider
    private lateinit var strictModeProvider: StrictModeStateProvider
    private lateinit var usageTracker: UsageQueryProvider
    private lateinit var systemPackageFilter: SystemPackageFilter
    private var hooks: List<BlockerEventHook> = emptyList()

    @Volatile
    private var cachedRules: Map<String, AppBlockRule> = emptyMap()

    @Volatile
    private var cachedBeastModeEndMs: Long = 0L

    @Volatile
    private var currentForegroundPackage: String? = null

    private var lastEventPackage: String? = null
    private var lastEventTimestampMs: Long = 0L
    private var evaluationJob: Job? = null
    private var budgetTimerJob: Job? = null
    private var screenOffReceiverRegistered = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                budgetTimerJob?.cancel()
                budgetTimerJob = null
                currentForegroundPackage = null
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val container = (applicationContext as LessScreenApp).container
        ruleProvider = container.blockingRuleProvider
        strictModeProvider = container.strictModeStateProvider
        usageTracker = container.usageTracker
        systemPackageFilter = container.systemPackageFilter
        hooks = container.blockerHooks

        serviceScope.launch {
            ruleProvider.rulesFlow.collectLatest { rules ->
                cachedRules = rules
            }
        }
        serviceScope.launch {
            strictModeProvider.beastModeEndEpochMs.collectLatest { endMs ->
                cachedBeastModeEndMs = endMs
            }
        }

        if (!screenOffReceiverRegistered) {
            ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            screenOffReceiverRegistered = true
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return
        }
        val packageName = event.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return
        val now = System.currentTimeMillis()

        // Debounce rapid duplicate window events from the same package.
        if (packageName == lastEventPackage && (now - lastEventTimestampMs) < EVENT_DEBOUNCE_MS) {
            return
        }
        lastEventPackage = packageName
        lastEventTimestampMs = now

        if (currentForegroundPackage != packageName) {
            budgetTimerJob?.cancel()
            budgetTimerJob = null
            currentForegroundPackage = packageName
        }

        if (!::systemPackageFilter.isInitialized) return
        if (systemPackageFilter.isProtected(packageName)) {
            return
        }

        val rule = cachedRules[packageName]
        val beastModeEndMs = cachedBeastModeEndMs
        val isBeastModeSettingsTarget =
            beastModeEndMs > now && systemPackageFilter.isSettingsPackage(packageName)

        if ((rule == null || !rule.isEnabled) && !isBeastModeSettingsTarget) {
            return
        }

        evaluationJob?.cancel()
        evaluationJob = serviceScope.launch {
            evaluateAndEnforce(packageName)
        }
    }

    private suspend fun evaluateAndEnforce(packageName: String) {
        val usage = usageTracker.getTodayUsageForPackage(packageName)
        val now = System.currentTimeMillis()
        val decision = BlockDecisionEngine.evaluate(
            packageName = packageName,
            rule = cachedRules[packageName],
            todayUsage = usage,
            beastModeEndEpochMs = cachedBeastModeEndMs,
            nowEpochMs = now,
            isProtectedSystemPackage = systemPackageFilter.isProtected(packageName),
        )

        when (decision) {
            BlockDecision.Allow -> Unit

            is BlockDecision.Block -> {
                triggerShield(packageName, decision.reason)
            }

            is BlockDecision.AllowWithRemainingBudget -> {
                scheduleSingleBudgetTimer(
                    packageName = packageName,
                    remainingMs = decision.remainingMs,
                )
            }
        }
    }

    private fun scheduleSingleBudgetTimer(packageName: String, remainingMs: Long) {
        budgetTimerJob?.cancel()
        budgetTimerJob = serviceScope.launch {
            delay(remainingMs.coerceAtLeast(MIN_TIMER_DELAY_MS))
            if (currentForegroundPackage == packageName) {
                evaluateAndEnforce(packageName)
            }
        }
    }

    private suspend fun triggerShield(packageName: String, reason: BlockReason) {
        hooks.forEach { hook ->
            runCatching { hook.onAppBlocked(packageName, reason) }
        }
        withContext(Dispatchers.Main) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            val intent = ShieldActivity.createIntent(
                context = this@AppBlockerService,
                packageName = packageName,
                reason = reason,
            )
            runCatching { startActivity(intent) }
        }
    }

    override fun onInterrupt() {
        budgetTimerJob?.cancel()
        evaluationJob?.cancel()
    }

    override fun onDestroy() {
        if (screenOffReceiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            screenOffReceiverRegistered = false
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val EVENT_DEBOUNCE_MS = 300L
        const val MIN_TIMER_DELAY_MS = 1_000L
    }
}
