package com.personal.LessScreen.ui.apps

import android.graphics.drawable.Drawable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personal.LessScreen.core.blocker.BeastModeUiState
import com.personal.LessScreen.core.blocker.StrictModeGuard
import com.personal.LessScreen.core.usage.AppUsageStats
import com.personal.LessScreen.core.usage.UsageQueryProvider
import com.personal.LessScreen.data.local.entity.RestrictedAppEntity
import com.personal.LessScreen.data.preferences.PreferencesManager
import com.personal.LessScreen.data.repository.BlockerRepository
import com.personal.LessScreen.data.repository.InstalledAppInfo
import com.personal.LessScreen.data.repository.InstalledAppsRepository
import com.personal.LessScreen.domain.extensions.BlockerEventHook
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppFilter {
    ALL,
    RESTRICTED,
    BEAST_MODE,
}

data class AppListItemUi(
    val packageName: String,
    val appLabel: String,
    val icon: Drawable?,
    val isRestricted: Boolean,
    val dailyLimitMinutes: Int?,
    val perOpenLimitMinutes: Int?,
    val maxDailyOpens: Int?,
    val blockInBeastMode: Boolean,
    val usedMinutesToday: Int,
    val opensToday: Int,
)

data class AppsUiState(
    val isLoading: Boolean = true,
    val searchQuery: String = "",
    val filter: AppFilter = AppFilter.ALL,
    val items: List<AppListItemUi> = emptyList(),
    val restrictedCount: Int = 0,
    val beastModeAppCount: Int = 0,
    val beastModeState: BeastModeUiState = BeastModeUiState(),
    val lockedMessage: String? = null,
)

class AppsViewModel(
    private val installedAppsRepository: InstalledAppsRepository,
    private val blockerRepository: BlockerRepository,
    private val usageTracker: UsageQueryProvider,
    private val preferencesManager: PreferencesManager,
    private val strictModeGuard: StrictModeGuard,
    private val blockerHooks: List<BlockerEventHook>,
) : ViewModel() {

    private val installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val todayUsage = MutableStateFlow<Map<String, AppUsageStats>>(emptyMap())
    private val isLoading = MutableStateFlow(true)
    private val searchQuery = MutableStateFlow("")
    private val selectedFilter = MutableStateFlow(AppFilter.ALL)
    private val lockedMessage = MutableStateFlow<String?>(null)

    private val rawState = combine(
        installedApps,
        blockerRepository.restrictedAppsFlow,
        todayUsage,
        isLoading,
    ) { apps, restricted, usage, loading ->
        Quadruple(apps, restricted, usage, loading)
    }

    val uiState: StateFlow<AppsUiState> = combine(
        rawState,
        searchQuery,
        selectedFilter,
        strictModeGuard.observeUiState(),
        lockedMessage,
    ) { (apps, restrictedList, usageMap, loading), query, filter, beastState, lockedMsg ->
        val restrictedByPkg = restrictedList.associateBy { it.packageName }

        val merged = apps.map { app ->
            val rule = restrictedByPkg[app.packageName]
            val stats = usageMap[app.packageName]
            AppListItemUi(
                packageName = app.packageName,
                appLabel = app.appLabel,
                icon = app.icon,
                isRestricted = rule?.isEnabled == true,
                dailyLimitMinutes = rule?.dailyLimitMinutes,
                perOpenLimitMinutes = rule?.perOpenLimitMinutes,
                maxDailyOpens = rule?.maxDailyOpens,
                blockInBeastMode = rule?.blockInBeastMode == true,
                usedMinutesToday = ((stats?.foregroundTimeMs ?: 0L) / 60_000L).toInt(),
                opensToday = stats?.openCount ?: 0,
            )
        }

        val restrictedCount = merged.count { it.isRestricted }
        val beastModeAppCount = merged.count { it.isRestricted && it.blockInBeastMode }
        val trimmedQuery = query.trim().lowercase()

        val filtered = merged
            .filter { item ->
                val matchesFilter = when (filter) {
                    AppFilter.ALL -> true
                    AppFilter.RESTRICTED -> item.isRestricted
                    AppFilter.BEAST_MODE -> item.isRestricted && item.blockInBeastMode
                }
                val matchesQuery = trimmedQuery.isEmpty() ||
                    item.appLabel.lowercase().contains(trimmedQuery) ||
                    item.packageName.lowercase().contains(trimmedQuery)
                matchesFilter && matchesQuery
            }
            .sortedWith(
                compareByDescending<AppListItemUi> { it.isRestricted }
                    .thenBy { it.appLabel.lowercase() }
            )

        AppsUiState(
            isLoading = loading,
            searchQuery = query,
            filter = filter,
            items = filtered,
            restrictedCount = restrictedCount,
            beastModeAppCount = beastModeAppCount,
            beastModeState = beastState,
            lockedMessage = lockedMsg,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppsUiState(),
    )

    init {
        loadInitial()
    }

    private fun loadInitial() {
        viewModelScope.launch {
            isLoading.value = true
            installedApps.value = installedAppsRepository.getLaunchableApps()
            todayUsage.value = usageTracker.getTodayUsage()
            isLoading.value = false
        }
    }

    fun refreshUsage() {
        viewModelScope.launch {
            todayUsage.value = usageTracker.getTodayUsage()
        }
    }

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onFilterChange(filter: AppFilter) {
        selectedFilter.value = filter
    }

    fun toggleQuickRestrict(item: AppListItemUi, enabled: Boolean) {
        viewModelScope.launch {
            val saved = blockerRepository.toggleAppEnabled(
                packageName = item.packageName,
                appLabel = item.appLabel,
                enabled = enabled,
            )
            if (!saved) {
                lockedMessage.value = LOCKED_BANNER_MSG
            }
        }
    }

    fun saveAppLimit(
        item: AppListItemUi,
        isEnabled: Boolean,
        dailyLimitMinutes: Int?,
        perOpenLimitMinutes: Int?,
        maxDailyOpens: Int?,
        blockInBeastMode: Boolean,
    ) {
        viewModelScope.launch {
            val saved = blockerRepository.upsertRestrictedApp(
                RestrictedAppEntity(
                    packageName = item.packageName,
                    appLabel = item.appLabel,
                    isEnabled = isEnabled,
                    dailyLimitMinutes = dailyLimitMinutes,
                    perOpenLimitMinutes = perOpenLimitMinutes,
                    maxDailyOpens = maxDailyOpens,
                    blockInBeastMode = blockInBeastMode,
                )
            )
            if (!saved) {
                lockedMessage.value = LOCKED_BANNER_MSG
            }
        }
    }

    fun removeAppLimit(packageName: String) {
        viewModelScope.launch {
            val removed = blockerRepository.removeRestrictedApp(packageName)
            if (!removed) {
                lockedMessage.value = LOCKED_BANNER_MSG
            }
        }
    }

    fun startBeastMode(durationMinutes: Int) {
        viewModelScope.launch {
            val endEpochMs = preferencesManager.startBeastMode(durationMinutes)
            blockerHooks.forEach { hook ->
                runCatching { hook.onFocusSessionStarted(endEpochMs) }
            }
        }
    }

    fun cancelBeastMode() {
        viewModelScope.launch {
            preferencesManager.cancelBeastMode()
        }
    }

    fun clearLockedMessage() {
        lockedMessage.value = null
    }

    private data class Quadruple<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
    )

    companion object {
        private const val LOCKED_BANNER_MSG =
            "Beast Mode is active — limits cannot be edited until the timer ends."

        fun factory(
            installedAppsRepository: InstalledAppsRepository,
            blockerRepository: BlockerRepository,
            usageTracker: UsageQueryProvider,
            preferencesManager: PreferencesManager,
            strictModeGuard: StrictModeGuard,
            blockerHooks: List<BlockerEventHook>,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return AppsViewModel(
                    installedAppsRepository = installedAppsRepository,
                    blockerRepository = blockerRepository,
                    usageTracker = usageTracker,
                    preferencesManager = preferencesManager,
                    strictModeGuard = strictModeGuard,
                    blockerHooks = blockerHooks,
                ) as T
            }
        }
    }
}
