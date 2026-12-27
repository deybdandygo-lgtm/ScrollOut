package com.personal.LessScreen.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.personal.LessScreen.core.blocker.AppBlockRule

@Entity(tableName = "restricted_apps")
data class RestrictedAppEntity(
    @PrimaryKey val packageName: String,
    val appLabel: String,
    val isEnabled: Boolean = true,
    val dailyLimitMinutes: Int? = null,
    val perOpenLimitMinutes: Int? = null,
    val maxDailyOpens: Int? = null,
    val blockInBeastMode: Boolean = false,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
)

fun RestrictedAppEntity.toBlockRule(): AppBlockRule = AppBlockRule(
    packageName = packageName,
    isEnabled = isEnabled,
    dailyLimitMinutes = dailyLimitMinutes,
    perOpenLimitMinutes = perOpenLimitMinutes,
    maxDailyOpens = maxDailyOpens,
    blockInBeastMode = blockInBeastMode,
)
