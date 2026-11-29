package com.focuslauncher.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(entities = [TaskEntity::class, RestrictedAppEntity::class, LimiterStateEntity::class, HomeAppEntity::class], version = 1, exportSchema = true)
@TypeConverters(Converters::class)
abstract class FocusDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun homeAppDao(): HomeAppDao
    abstract fun restrictedAppDao(): RestrictedAppDao
    abstract fun limiterStateDao(): LimiterStateDao
}
