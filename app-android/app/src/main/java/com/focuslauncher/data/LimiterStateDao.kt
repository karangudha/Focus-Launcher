package com.focuslauncher.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface LimiterStateDao {
    @Query("SELECT * FROM limiter_states WHERE packageName = :packageName")
    suspend fun get(packageName: String): LimiterStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(state: LimiterStateEntity)

    @Query("DELETE FROM limiter_states WHERE packageName = :packageName")
    suspend fun delete(packageName: String)
}
