package com.personal.LessScreen.core.blocker

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.personal.LessScreen.LessScreenApp
import com.personal.LessScreen.core.permissions.PermissionHelper
import com.personal.LessScreen.core.usage.UsageQueryProvider
import com.personal.LessScreen.domain.extensions.BlockerEventHook
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
    private lateinit var permissionHelper: PermissionHelper
    private lateinit var sessionNotificationManager: SessionNotificationManager
    private lateinit var activeSessionMonitor: ActiveSessionMonitor
    private var hooks: List<BlockerEventHook> = emptyList()

    private val appLabelCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var cachedRules: Map<String, AppBlockRule> = emptyMap()

    @Volatile
    private var cachedBeastModeEndMs: Long = 0L

    @Volatile
    private var currentForegroundPackage: String? = null

    private var lastEventPackage: String? = null
    private var lastEventTimestampMs: Long = 0L
    private var evaluationJob: Job? = null
    private var screenStateReceiverRegistered = false

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> handleScreenOff()
                Intent.ACTION_USER_PRESENT -> handleUserPresent()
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
        permissionHelper = container.permissionHelper
        hooks = container.blockerHooks

        sessionNotificationManager = SessionNotificationManager(
            context = this,
            permissionHelper = permissionHelper,
        )
        activeSessionMonitor = ActiveSessionMonitor(
            scope = serviceScope,
            monotonicClockMs = SystemClock::elapsedRealtime,
            epochClockMs = System::currentTimeMillis,
            onTick = { snapshot -> sessionNotificationManager.update(snapshot) },
            onWarningTriggered = { snapshot -> sessionNotificationManager.notifyWarning(snapshot) },
            onLimitReached = { pkg, reason -> triggerShield(pkg, reason) },
            onSessionEnded = { sessionNotificationManager.dismiss() },
        )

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

        if (!screenStateReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            ContextCompat.registerReceiver(
                this,
                screenStateReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            screenStateReceiverRegistered = true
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

        if (!::systemPackageFilter.isInitialized || !::activeSessionMonitor.isInitialized) return

        // Do not cancel an active session for transient overlays like soft keyboards or volume HUDs.
        if (
            activeSessionMonitor.activePackageName != null &&
            systemPackageFilter.isTransientSystemOverlay(packageName, event.className?.toString())
        ) {
            return
        }

        if (currentForegroundPackage != packageName) {
            currentForegroundPackage = packageName
            if (activeSessionMonitor.activePackageName != packageName) {
                activeSessionMonitor.stopSession()
            }
            if (activeSessionMonitor.pausedSessionBeforeScreenOff?.packageName != packageName) {
                activeSessionMonitor.clearPausedSession()
            }
        }

        if (systemPackageFilter.isProtected(packageName)) {
            evaluationJob?.cancel()
            return
        }

        val rule = cachedRules[packageName]
        val isBeastModeSettingsTarget =
            cachedBeastModeEndMs > now && systemPackageFilter.isSettingsPackage(packageName)

        if ((rule == null || !rule.isEnabled) && !isBeastModeSettingsTarget) {
            evaluationJob?.cancel()
            return
        }

        // Ignore redundant in-app window transitions so per-open session timers are never reset.
        if (activeSessionMonitor.activePackageName == packageName) {
            return
        }

        evaluationJob?.cancel()
        evaluationJob = serviceScope.launch {
            evaluateAndEnforce(packageName)
        }
    }

    private suspend fun evaluateAndEnforce(packageName: String) {
        if (activeSessionMonitor.pausedSessionBeforeScreenOff?.packageName == packageName) {
            val freshUsage = usageTracker.getTodayUsageForPackage(packageName)
            if (currentForegroundPackage != packageName) return
            val resumed = activeSessionMonitor.resumeAfterUnlock(
                freshTodayUsage = freshUsage,
                ruleProvider = { cachedRules[packageName] },
                beastModeEndProvider = { cachedBeastModeEndMs },
            )
            if (resumed) return
        }

        val usage = usageTracker.getTodayUsageForPackage(packageName)
        if (currentForegroundPackage != packageName) return

        val now = System.currentTimeMillis()
        val rule = cachedRules[packageName]
        val decision = BlockDecisionEngine.evaluate(
            packageName = packageName,
            rule = rule,
            todayUsage = usage,
            beastModeEndEpochMs = cachedBeastModeEndMs,
            nowEpochMs = now,
            isProtectedSystemPackage = systemPackageFilter.isProtected(packageName),
            elapsedSessionMs = 0L,
        )

        when (decision) {
            is BlockDecision.Block -> {
                activeSessionMonitor.stopSession()
                triggerShield(packageName, decision.reason)
            }

            BlockDecision.Allow,
            is BlockDecision.AllowWithRemainingBudget -> {
                if (rule != null && rule.isEnabled && currentForegroundPackage == packageName) {
                    activeSessionMonitor.startSession(
                        packageName = packageName,
                        appLabel = resolveAppLabel(packageName),
                        baselineUsage = usage,
                        ruleProvider = { cachedRules[packageName] },
                        beastModeEndProvider = { cachedBeastModeEndMs },
                    )
                }
            }
        }
    }

    private fun handleScreenOff() {
        evaluationJob?.cancel()
        if (::activeSessionMonitor.isInitialized) {
            activeSessionMonitor.pauseForScreenOff()
        }
        if (::sessionNotificationManager.isInitialized) {
            sessionNotificationManager.dismiss()
        }
        currentForegroundPackage = null
        lastEventPackage = null
    }

    private fun handleUserPresent() {
        if (!::activeSessionMonitor.isInitialized) return
        if (currentForegroundPackage != null) return
        val paused = activeSessionMonitor.pausedSessionBeforeScreenOff ?: return

        evaluationJob?.cancel()
        evaluationJob = serviceScope.launch {
            val freshUsage = usageTracker.getTodayUsageForPackage(paused.packageName)
            if (currentForegroundPackage != null) return@launch

            currentForegroundPackage = paused.packageName
            val resumed = activeSessionMonitor.resumeAfterUnlock(
                freshTodayUsage = freshUsage,
                ruleProvider = { cachedRules[paused.packageName] },
                beastModeEndProvider = { cachedBeastModeEndMs },
            )
            if (!resumed && currentForegroundPackage == paused.packageName) {
                currentForegroundPackage = null
            }
        }
    }

    private suspend fun triggerShield(packageName: String, reason: BlockReason) {
        if (::activeSessionMonitor.isInitialized) {
            activeSessionMonitor.clearPausedSession()
            activeSessionMonitor.stopSession()
        }
        if (::sessionNotificationManager.isInitialized) {
            sessionNotificationManager.dismiss()
        }
        currentForegroundPackage = null
        lastEventPackage = null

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

    private fun resolveAppLabel(packageName: String): String {
        appLabelCache[packageName]?.let { return it }
        val resolved = runCatching {
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        }.getOrDefault(packageName)
        appLabelCache[packageName] = resolved
        return resolved
    }

    override fun onInterrupt() {
        evaluationJob?.cancel()
        if (::activeSessionMonitor.isInitialized) {
            activeSessionMonitor.clearPausedSession()
            activeSessionMonitor.stopSession()
        }
        if (::sessionNotificationManager.isInitialized) {
            sessionNotificationManager.dismiss()
        }
    }

    override fun onDestroy() {
        evaluationJob?.cancel()
        if (::activeSessionMonitor.isInitialized) {
            activeSessionMonitor.clearPausedSession()
            activeSessionMonitor.stopSession()
        }
        if (::sessionNotificationManager.isInitialized) {
            sessionNotificationManager.dismiss()
        }
        if (screenStateReceiverRegistered) {
            runCatching { unregisterReceiver(screenStateReceiver) }
            screenStateReceiverRegistered = false
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val EVENT_DEBOUNCE_MS = 300L
    }
}
