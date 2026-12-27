package com.personal.LessScreen.data.local.entity

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "daily_usage_logs",
    primaryKeys = ["dateIso", "packageName"],
    indices = [Index(value = ["dateIso"])],
)
data class DailyUsageLogEntity(
    val dateIso: String,
    val packageName: String,
    val foregroundTimeMs: Long,
    val openCount: Int,
    val dailyLimitMinutesSnapshot: Int?,
    val metLimit: Boolean,
)
