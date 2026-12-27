package com.personal.LessScreen.core.blocker

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.inputmethod.InputMethodManager

object ProtectedPackages {
    const val ANDROID_SETTINGS = "com.android.settings"
}

/**
 * Identifies essential system/UI packages that must never be blocked so the user
 * can never lock themselves out of their home screen, keyboard, or emergency calls.
 */
class SystemPackageFilter(context: Context) {

    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager

    private val staticProtected = setOf(
        appContext.packageName,
        "com.android.systemui",
        "android",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.emergency",
    )

    fun isProtected(packageName: String): Boolean {
        if (packageName in staticProtected) return true
        if (packageName == resolveDefaultHomePackage()) return true
        if (packageName == resolveDefaultDialerPackage()) return true
        if (packageName in resolveEnabledImePackages()) return true
        return false
    }

    fun isSettingsPackage(packageName: String): Boolean =
        packageName == ProtectedPackages.ANDROID_SETTINGS

    fun isImePackage(packageName: String): Boolean =
        packageName in resolveEnabledImePackages()

    /**
     * Captures a single-query snapshot of system/launcher/IME/dialer/Settings packages
     * that should be excluded from aggregated screen-time and statistics totals.
     */
    fun snapshotExcludedUsagePackages(): Set<String> = buildSet {
        addAll(staticProtected)
        add(ProtectedPackages.ANDROID_SETTINGS)
        resolveDefaultHomePackage()?.let { add(it) }
        resolveDefaultDialerPackage()?.let { add(it) }
        addAll(resolveEnabledImePackages())
    }

    /**
     * Returns true for transient overlays (soft keyboards, volume HUDs, heads-up overlays)
     * that should not interrupt an active restricted-app session.
     * Home, LessScreen itself, Dialer, Keyguard, and Recents are NOT transient overlays.
     */
    fun isTransientSystemOverlay(packageName: String, className: String?): Boolean {
        if (isImePackage(packageName)) return true
        if (packageName == "android") return true
        if (packageName == "com.android.systemui") {
            val cls = className.orEmpty()
            return !cls.contains("Keyguard", ignoreCase = true) &&
                !cls.contains("Recents", ignoreCase = true)
        }
        return false
    }

    private fun resolveDefaultHomePackage(): String? = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo
            ?.packageName
    }.getOrNull()

    private fun resolveDefaultDialerPackage(): String? = runCatching {
        val intent = Intent(Intent.ACTION_DIAL)
        packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo
            ?.packageName
    }.getOrNull()

    private fun resolveEnabledImePackages(): Set<String> = runCatching {
        val imm = appContext.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            ?: return@runCatching emptySet()
        imm.enabledInputMethodList.mapTo(HashSet()) { it.packageName }
    }.getOrDefault(emptySet())
}
