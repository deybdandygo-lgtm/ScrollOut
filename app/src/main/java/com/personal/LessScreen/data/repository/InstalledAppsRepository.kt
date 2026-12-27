package com.personal.LessScreen.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import com.personal.LessScreen.core.blocker.ProtectedPackages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class InstalledAppInfo(
    val packageName: String,
    val appLabel: String,
    val icon: Drawable?,
)

/**
 * Discovers launchable user apps via [PackageManager] without requiring QUERY_ALL_PACKAGES.
 * Caches labels and icons in memory for smooth LazyColumn scrolling.
 */
class InstalledAppsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager
    private val cacheMutex = Mutex()
    private var cachedApps: List<InstalledAppInfo>? = null

    suspend fun getLaunchableApps(forceRefresh: Boolean = false): List<InstalledAppInfo> =
        cacheMutex.withLock {
            if (!forceRefresh) {
                cachedApps?.let { return@withLock it }
            }
            val loaded = withContext(Dispatchers.IO) {
                queryLaunchableApps()
            }
            cachedApps = loaded
            loaded
        }

    private fun queryLaunchableApps(): List<InstalledAppInfo> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching {
            packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
        }.getOrDefault(emptyList())

        val seenPackages = HashSet<String>()
        val result = ArrayList<InstalledAppInfo>(resolved.size)

        for (resolveInfo in resolved) {
            val activityInfo = resolveInfo.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg == appContext.packageName || pkg == ProtectedPackages.ANDROID_SETTINGS) {
                continue
            }
            if (!seenPackages.add(pkg)) continue

            val label = runCatching {
                resolveInfo.loadLabel(packageManager).toString().ifBlank { pkg }
            }.getOrDefault(pkg)

            val icon = runCatching {
                resolveInfo.loadIcon(packageManager)
            }.getOrNull()

            result.add(
                InstalledAppInfo(
                    packageName = pkg,
                    appLabel = label,
                    icon = icon,
                )
            )
        }

        return result.sortedBy { it.appLabel.lowercase() }
    }
}
