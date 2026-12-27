package com.personal.LessScreen.di

import android.content.Context
import com.personal.LessScreen.core.blocker.BlockingRuleProvider
import com.personal.LessScreen.core.blocker.StrictModeGuard
import com.personal.LessScreen.core.blocker.StrictModeStateProvider
import com.personal.LessScreen.core.blocker.SystemPackageFilter
import com.personal.LessScreen.core.permissions.PermissionHelper
import com.personal.LessScreen.core.usage.UsageQueryProvider
import com.personal.LessScreen.core.usage.UsageTracker
import com.personal.LessScreen.data.local.LessScreenDatabase
import com.personal.LessScreen.data.preferences.PreferencesManager
import com.personal.LessScreen.data.repository.BlockerRepository
import com.personal.LessScreen.data.repository.InstalledAppsRepository
import com.personal.LessScreen.data.repository.StatsRepository
import com.personal.LessScreen.domain.extensions.BlockerEventHook
import com.personal.LessScreen.domain.gamification.GamificationManager
import com.personal.LessScreen.domain.stats.StatsAggregator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Manual dependency container owned by [com.personal.LessScreen.LessScreenApp].
 * Keeps core system services decoupled from UI and gamification without Hilt/KSP friction.
 */
interface AppContainer {
    val appScope: CoroutineScope
    val permissionHelper: PermissionHelper
    val usageTracker: UsageQueryProvider
    val systemPackageFilter: SystemPackageFilter
    val database: LessScreenDatabase
    val preferencesManager: PreferencesManager
    val strictModeGuard: StrictModeGuard
    val blockerRepository: BlockerRepository
    val installedAppsRepository: InstalledAppsRepository
    val gamificationManager: GamificationManager
    val statsAggregator: StatsAggregator
    val statsRepository: StatsRepository
    val blockingRuleProvider: BlockingRuleProvider
    val strictModeStateProvider: StrictModeStateProvider
    val blockerHooks: List<BlockerEventHook>
}

class DefaultAppContainer(context: Context) : AppContainer {
    private val appContext = context.applicationContext

    override val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val permissionHelper: PermissionHelper by lazy {
        PermissionHelper(appContext)
    }

    override val systemPackageFilter: SystemPackageFilter by lazy {
        SystemPackageFilter(appContext)
    }

    override val usageTracker: UsageQueryProvider by lazy {
        UsageTracker(appContext, permissionHelper, systemPackageFilter)
    }

    override val database: LessScreenDatabase by lazy {
        LessScreenDatabase.create(appContext)
    }

    override val preferencesManager: PreferencesManager by lazy {
        PreferencesManager(appContext, appScope)
    }

    override val strictModeGuard: StrictModeGuard by lazy {
        StrictModeGuard(preferencesManager)
    }

    override val blockerRepository: BlockerRepository by lazy {
        BlockerRepository(
            restrictedAppDao = database.restrictedAppDao(),
            strictModeGuard = strictModeGuard,
            appScope = appScope,
        )
    }

    override val installedAppsRepository: InstalledAppsRepository by lazy {
        InstalledAppsRepository(appContext)
    }

    override val gamificationManager: GamificationManager by lazy {
        GamificationManager()
    }

    override val statsAggregator: StatsAggregator by lazy {
        StatsAggregator()
    }

    override val statsRepository: StatsRepository by lazy {
        StatsRepository(
            database = database,
            preferencesManager = preferencesManager,
            gamificationManager = gamificationManager,
            statsAggregator = statsAggregator,
        )
    }

    override val blockingRuleProvider: BlockingRuleProvider
        get() = blockerRepository

    override val strictModeStateProvider: StrictModeStateProvider
        get() = preferencesManager

    override val blockerHooks: List<BlockerEventHook> = emptyList()
}
