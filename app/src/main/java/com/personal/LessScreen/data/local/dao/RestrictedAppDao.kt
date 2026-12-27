package com.personal.LessScreen.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.personal.LessScreen.data.local.entity.RestrictedAppEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RestrictedAppDao {
    @Query("SELECT * FROM restricted_apps ORDER BY appLabel COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<RestrictedAppEntity>>

    @Query("SELECT * FROM restricted_apps WHERE isEnabled = 1 ORDER BY appLabel COLLATE NOCASE ASC")
    fun observeEnabled(): Flow<List<RestrictedAppEntity>>

    @Query("SELECT * FROM restricted_apps")
    suspend fun getAll(): List<RestrictedAppEntity>

    @Query("SELECT * FROM restricted_apps WHERE packageName = :packageName LIMIT 1")
    suspend fun getByPackage(packageName: String): RestrictedAppEntity?

    @Upsert
    suspend fun upsert(entity: RestrictedAppEntity)

    @Query("UPDATE restricted_apps SET isEnabled = :isEnabled, updatedAtEpochMs = :updatedAtEpochMs WHERE packageName = :packageName")
    suspend fun setEnabled(packageName: String, isEnabled: Boolean, updatedAtEpochMs: Long)

    @Query("DELETE FROM restricted_apps WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)
}
