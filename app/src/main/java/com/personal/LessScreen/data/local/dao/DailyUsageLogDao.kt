package com.personal.LessScreen.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.personal.LessScreen.data.local.entity.DailyUsageLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyUsageLogDao {
    @Upsert
    suspend fun upsertAll(logs: List<DailyUsageLogEntity>)

    @Query("SELECT * FROM daily_usage_logs WHERE dateIso = :dateIso ORDER BY foregroundTimeMs DESC")
    fun observeForDate(dateIso: String): Flow<List<DailyUsageLogEntity>>

    @Query("SELECT * FROM daily_usage_logs WHERE dateIso = :dateIso")
    suspend fun getForDate(dateIso: String): List<DailyUsageLogEntity>
}
