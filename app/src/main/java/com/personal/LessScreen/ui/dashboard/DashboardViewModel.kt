package com.personal.LessScreen.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personal.LessScreen.core.blocker.BeastModeUiState
import com.personal.LessScreen.core.blocker.StrictModeGuard
import com.personal.LessScreen.core.permissions.PermissionHelper
import com.personal.LessScreen.core.permissions.PermissionState
import com.personal.LessScreen.core.usage.AppUsageStats
import com.personal.LessScreen.core.usage.UsageQueryProvider
import com.personal.LessScreen.data.preferences.PreferencesManager
import com.personal.LessScreen.data.preferences.ThemeMode
import com.personal.LessScreen.data.repository.BlockerRepository
import com.personal.LessScreen.data.repository.DashboardData
import com.personal.LessScreen.data.repository.InstalledAppInfo
import com.personal.LessScreen.data.repository.InstalledAppsRepository
import com.personal.LessScreen.data.repository.StatsRepository
import com.personal.LessScreen.domain.extensions.BlockerEventHook
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardUiState(
    val isRefreshing: Boolean = false,
    val permissionState: PermissionState = PermissionState(),
    val dashboardData: DashboardData = DashboardData(),
    val beastModeState: BeastModeUiState = BeastModeUiState(),
    val beastModeAppCount: Int = 0,
)

class DashboardViewModel(
    private val statsRepository: StatsRepository,
    private val usageTracker: UsageQueryProvider,
    private val installedAppsRepository: InstalledAppsRepository,
    private val blockerRepository: BlockerRepository,
    private val preferencesManager: PreferencesManager,
    private val strictModeGuard: StrictModeGuard,
    private val permissionHelper: PermissionHelper,
    private val blockerHooks: List<BlockerEventHook>,
) : ViewModel() {

    private val todayUsageFlow = MutableStateFlow<Map<String, AppUsageStats>>(emptyMap())
    private val installedAppsFlow = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val isRefreshing = MutableStateFlow(false)

    private val dashboardDataFlow = statsRepository.observeDashboardData(
        todayUsageFlow = todayUsageFlow,
        installedAppsFlow = installedAppsFlow,
    )

    val themeMode: StateFlow<ThemeMode> = preferencesManager.themeMode

    val uiState: StateFlow<DashboardUiState> = combine(
        isRefreshing,
        permissionHelper.state,
        dashboardDataFlow,
        strictModeGuard.observeUiState(),
        blockerRepository.restrictedAppsFlow,
    ) { refreshing, perms, data, beastState, restrictedApps ->
        val beastCount = restrictedApps.count { it.isEnabled && it.blockInBeastMode }
        DashboardUiState(
            isRefreshing = refreshing,
            permissionState = perms,
            dashboardData = data,
            beastModeState = beastState,
            beastModeAppCount = beastCount,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DashboardUiState(),
    )

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            isRefreshing.value = true
            permissionHelper.refresh()
            preferencesManager.finalizeCompletedBeastModeIfNeeded()
            if (installedAppsFlow.value.isEmpty()) {
                installedAppsFlow.value = installedAppsRepository.getLaunchableApps()
            }
            todayUsageFlow.value = usageTracker.getTodayUsage()
            isRefreshing.value = false
        }
    }

    fun dismissYesterdayReview(dateIso: String) {
        viewModelScope.launch {
            statsRepository.dismissYesterdayReview(dateIso)
        }
    }

    fun updateDailyGoal(minutes: Int) {
        viewModelScope.launch {
            statsRepository.updateDailyGoalMinutes(minutes)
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

    fun refreshPermissions() {
        permissionHelper.refresh()
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesManager.setThemeMode(mode)
        }
    }

    fun createNotificationSettingsIntent() = permissionHelper.createNotificationSettingsIntent()
    fun createAppDetailsSettingsIntent() = permissionHelper.createAppDetailsSettingsIntent()

    companion object {
        fun factory(
            statsRepository: StatsRepository,
            usageTracker: UsageQueryProvider,
            installedAppsRepository: InstalledAppsRepository,
            blockerRepository: BlockerRepository,
            preferencesManager: PreferencesManager,
            strictModeGuard: StrictModeGuard,
            permissionHelper: PermissionHelper,
            blockerHooks: List<BlockerEventHook>,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DashboardViewModel(
                    statsRepository = statsRepository,
                    usageTracker = usageTracker,
                    installedAppsRepository = installedAppsRepository,
                    blockerRepository = blockerRepository,
                    preferencesManager = preferencesManager,
                    strictModeGuard = strictModeGuard,
                    permissionHelper = permissionHelper,
                    blockerHooks = blockerHooks,
                ) as T
            }
        }
    }
}
