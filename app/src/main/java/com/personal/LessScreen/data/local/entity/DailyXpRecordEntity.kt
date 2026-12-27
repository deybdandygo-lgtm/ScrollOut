package com.personal.LessScreen.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_xp_records")
data class DailyXpRecordEntity(
    @PrimaryKey val dateIso: String,
    val totalScreenTimeMs: Long,
    val dailyGoalMinutes: Int,
    val metScreenTimeGoal: Boolean,
    val restrictedAppsKeptUnderLimit: Int,
    val restrictedAppsTotal: Int,
    val beastModeSessionsCompleted: Int,
    val xpEarned: Int,
    val streakAfterDay: Int,
    val reviewDismissed: Boolean = false,
)
