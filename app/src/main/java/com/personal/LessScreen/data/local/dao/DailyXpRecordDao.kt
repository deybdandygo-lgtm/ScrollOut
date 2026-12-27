package com.personal.LessScreen.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.personal.LessScreen.data.local.entity.DailyXpRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyXpRecordDao {
    @Upsert
    suspend fun upsert(record: DailyXpRecordEntity)

    @Query("SELECT * FROM daily_xp_records WHERE dateIso = :dateIso LIMIT 1")
    suspend fun getByDate(dateIso: String): DailyXpRecordEntity?

    @Query("SELECT * FROM daily_xp_records WHERE dateIso BETWEEN :startDateIso AND :endDateIso ORDER BY dateIso ASC")
    fun observeRange(startDateIso: String, endDateIso: String): Flow<List<DailyXpRecordEntity>>

    @Query("SELECT * FROM daily_xp_records WHERE dateIso BETWEEN :startDateIso AND :endDateIso ORDER BY dateIso ASC")
    suspend fun getRange(startDateIso: String, endDateIso: String): List<DailyXpRecordEntity>

    @Query("SELECT * FROM daily_xp_records ORDER BY dateIso DESC LIMIT 1")
    fun observeLatest(): Flow<DailyXpRecordEntity?>

    @Query("SELECT COALESCE(SUM(xpEarned), 0) FROM daily_xp_records")
    fun observeTotalXp(): Flow<Int>

    @Query("UPDATE daily_xp_records SET reviewDismissed = 1 WHERE dateIso = :dateIso")
    suspend fun markReviewDismissed(dateIso: String)
}
