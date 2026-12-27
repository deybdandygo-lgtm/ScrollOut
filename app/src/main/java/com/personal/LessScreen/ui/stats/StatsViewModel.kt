package com.personal.LessScreen.ui.stats

import android.graphics.drawable.Drawable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.personal.LessScreen.core.permissions.PermissionHelper
import com.personal.LessScreen.core.permissions.PermissionState
import com.personal.LessScreen.core.usage.UsageQueryProvider
import com.personal.LessScreen.data.local.LessScreenDatabase
import com.personal.LessScreen.data.preferences.PreferencesManager
import com.personal.LessScreen.data.repository.InstalledAppInfo
import com.personal.LessScreen.data.repository.InstalledAppsRepository
import com.personal.LessScreen.data.repository.StatsRepository
import com.personal.LessScreen.data.repository.TodayStatsInput
import com.personal.LessScreen.domain.stats.StatsBundle
import com.personal.LessScreen.domain.stats.StatsTimeframe
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StatsUiState(
    val selectedTimeframe: StatsTimeframe = StatsTimeframe.DAILY,
    val isRefreshing: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val permissionState: PermissionState = PermissionState(),
    val statsBundle: StatsBundle = StatsBundle(),
    val appIconsByPackage: Map<String, Drawable?> = emptyMap(),
)

class StatsViewModel(
    private val statsRepository: StatsRepository,
    private val usageTracker: UsageQueryProvider,
    private val installedAppsRepository: InstalledAppsRepository,
    private val preferencesManager: PreferencesManager,
    private val permissionHelper: PermissionHelper,
    private val database: LessScreenDatabase,
) : ViewModel() {

    private val selectedTimeframe = MutableStateFlow(StatsTimeframe.DAILY)
    private val isRefreshing = MutableStateFlow(false)
    private val hasLoadedOnce = MutableStateFlow(false)

    private val todayInputFlow = MutableStateFlow(TodayStatsInput())
    private val osBackfillFlow = MutableStateFlow<Map<LocalDate, Map<String, Long>>>(emptyMap())
    private val installedAppsFlow = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val excludedPackagesFlow = MutableStateFlow<Set<String>>(emptySet())

    private var lastHistoricalLoadedDate: LocalDate? = null
    private var lastUsagePermissionGranted: Boolean = false

    private val statsBundleFlow = statsRepository.observeStatsBundle(
        todayInputFlow = todayInputFlow,
        osBackfillFlow = osBackfillFlow,
        installedAppsFlow = installedAppsFlow,
        excludedPackagesFlow = excludedPackagesFlow,
    )

    private val viewMetaFlow = combine(
        selectedTimeframe,
        isRefreshing,
        hasLoadedOnce,
        permissionHelper.state,
    ) { timeframe, refreshing, loaded, permissions ->
        ViewMeta(timeframe, refreshing, loaded, permissions)
    }

    val uiState: StateFlow<StatsUiState> = combine(
        viewMetaFlow,
        statsBundleFlow,
        installedAppsFlow,
    ) { meta, bundle, installedApps ->
        StatsUiState(
            selectedTimeframe = meta.timeframe,
            isRefreshing = meta.isRefreshing,
            hasLoadedOnce = meta.hasLoadedOnce,
            permissionState = meta.permissions,
            statsBundle = bundle,
            appIconsByPackage = installedApps.associate { it.packageName to it.icon },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = StatsUiState(),
    )

    init {
        refresh(forceHistoricalReload = true)
    }

    fun onSelectTimeframe(timeframe: StatsTimeframe) {
        selectedTimeframe.value = timeframe
    }

    fun refresh(forceHistoricalReload: Boolean = false) {
        viewModelScope.launch {
            isRefreshing.value = true
            try {
                val permState = permissionHelper.refresh()
                preferencesManager.finalizeCompletedBeastModeIfNeeded()

                if (installedAppsFlow.value.isEmpty()) {
                    installedAppsFlow.value = installedAppsRepository.getLaunchableApps()
                }
                excludedPackagesFlow.value = usageTracker.getExcludedPackagesSnapshot()

                val today = LocalDate.now()
                val todaySnapshot = usageTracker.getTodayUsageSnapshot()
                val beastSessions = preferencesManager.getCompletedBeastModeSessionsForDate(today.toString())

                todayInputFlow.value = TodayStatsInput(
                    date = today,
                    snapshot = todaySnapshot,
                    beastModeSessionsCompleted = beastSessions,
                )

                val permissionJustRestored = !lastUsagePermissionGranted && permState.hasUsageStats
                if (forceHistoricalReload || lastHistoricalLoadedDate != today || permissionJustRestored) {
                    val startDate = today.minusDays(29L)
                    val endDate = today.minusDays(1L)
                    val existingRoomDates = runCatching {
                        database.dailyXpRecordDao()
                            .getRange(startDate.toString(), endDate.toString())
                            .mapNotNull { record -> runCatching { LocalDate.parse(record.dateIso) }.getOrNull() }
                            .toSet()
                    }.getOrDefault(emptySet())

                    osBackfillFlow.value = usageTracker.getHistoricalDailyUsage(
                        startDate = startDate,
                        endDateInclusive = endDate,
                        excludedDates = existingRoomDates,
                    )
                    lastHistoricalLoadedDate = today
                }
                lastUsagePermissionGranted = permState.hasUsageStats
                hasLoadedOnce.value = true
            } finally {
                isRefreshing.value = false
            }
        }
    }

    private data class ViewMeta(
        val timeframe: StatsTimeframe,
        val isRefreshing: Boolean,
        val hasLoadedOnce: Boolean,
        val permissions: PermissionState,
    )

    companion object {
        fun factory(
            statsRepository: StatsRepository,
            usageTracker: UsageQueryProvider,
            installedAppsRepository: InstalledAppsRepository,
            preferencesManager: PreferencesManager,
            permissionHelper: PermissionHelper,
            database: LessScreenDatabase,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return StatsViewModel(
                    statsRepository = statsRepository,
                    usageTracker = usageTracker,
                    installedAppsRepository = installedAppsRepository,
                    preferencesManager = preferencesManager,
                    permissionHelper = permissionHelper,
                    database = database,
                ) as T
            }
        }
    }
}
