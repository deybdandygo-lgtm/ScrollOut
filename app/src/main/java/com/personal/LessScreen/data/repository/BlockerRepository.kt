package com.personal.LessScreen.data.repository

import com.personal.LessScreen.core.blocker.AppBlockRule
import com.personal.LessScreen.core.blocker.BlockingRuleProvider
import com.personal.LessScreen.core.blocker.StrictModeGuard
import com.personal.LessScreen.data.local.dao.RestrictedAppDao
import com.personal.LessScreen.data.local.entity.RestrictedAppEntity
import com.personal.LessScreen.data.local.entity.toBlockRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Room-backed source of truth for app blocking rules.
 * Enforces [StrictModeGuard.isLimitEditingLocked] on all rule mutations as defense in depth.
 */
class BlockerRepository(
    private val restrictedAppDao: RestrictedAppDao,
    private val strictModeGuard: StrictModeGuard,
    appScope: CoroutineScope,
) : BlockingRuleProvider {

    val restrictedAppsFlow: StateFlow<List<RestrictedAppEntity>> =
        restrictedAppDao.observeAll()
            .stateIn(appScope, SharingStarted.Eagerly, emptyList())

    override val rulesFlow: StateFlow<Map<String, AppBlockRule>> =
        restrictedAppsFlow
            .map { entities -> entities.associate { it.packageName to it.toBlockRule() } }
            .stateIn(appScope, SharingStarted.Eagerly, emptyMap())

    suspend fun upsertRestrictedApp(entity: RestrictedAppEntity): Boolean {
        if (strictModeGuard.isLimitEditingLocked()) return false
        restrictedAppDao.upsert(entity.copy(updatedAtEpochMs = System.currentTimeMillis()))
        return true
    }

    suspend fun toggleAppEnabled(
        packageName: String,
        appLabel: String,
        enabled: Boolean,
        defaultLimitMinutes: Int = DEFAULT_LIMIT_MINUTES,
        defaultBlockInBeastMode: Boolean = true,
    ): Boolean {
        if (strictModeGuard.isLimitEditingLocked()) return false
        val now = System.currentTimeMillis()
        val existing = restrictedAppDao.getByPackage(packageName)
        if (existing == null) {
            if (!enabled) return true
            restrictedAppDao.upsert(
                RestrictedAppEntity(
                    packageName = packageName,
                    appLabel = appLabel,
                    isEnabled = true,
                    dailyLimitMinutes = defaultLimitMinutes,
                    maxDailyOpens = null,
                    blockInBeastMode = defaultBlockInBeastMode,
                    updatedAtEpochMs = now,
                )
            )
        } else {
            restrictedAppDao.setEnabled(
                packageName = packageName,
                isEnabled = enabled,
                updatedAtEpochMs = now,
            )
        }
        return true
    }

    suspend fun removeRestrictedApp(packageName: String): Boolean {
        if (strictModeGuard.isLimitEditingLocked()) return false
        restrictedAppDao.deleteByPackage(packageName)
        return true
    }

    private companion object {
        const val DEFAULT_LIMIT_MINUTES = 30
    }
}
