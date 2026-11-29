package com.focuslauncher.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RestrictedAppDao {
    @Query("SELECT * FROM restricted_apps ORDER BY packageName")
    fun observeAll(): Flow<List<RestrictedAppEntity>>

    @Query("SELECT * FROM restricted_apps ORDER BY packageName")
    suspend fun getAll(): List<RestrictedAppEntity>

    @Query("SELECT * FROM restricted_apps WHERE packageName = :packageName")
    suspend fun get(packageName: String): RestrictedAppEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(app: RestrictedAppEntity)

    @Query("DELETE FROM restricted_apps WHERE packageName = :packageName")
    suspend fun delete(packageName: String)
}
