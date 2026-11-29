package com.focuslauncher.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface HomeAppDao {
    @Query("SELECT * FROM home_apps ORDER BY position")
    fun observeAll(): Flow<List<HomeAppEntity>>

    @Query("DELETE FROM home_apps")
    suspend fun clearAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(apps: List<HomeAppEntity>)

    @Transaction
    suspend fun replaceAll(apps: List<HomeAppEntity>) {
        clearAll()
        insertAll(apps)
    }
}
