package com.focuslauncher.di

import android.content.Context
import androidx.room.Room
import com.focuslauncher.data.FocusDatabase
import com.focuslauncher.data.HomeAppDao
import com.focuslauncher.data.LimiterStateDao
import com.focuslauncher.data.RestrictedAppDao
import com.focuslauncher.data.TaskDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object StorageModule {
    @Provides @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FocusDatabase =
        Room.databaseBuilder(context, FocusDatabase::class.java, "focus-launcher.db").build()

    @Provides
    fun provideTaskDao(database: FocusDatabase): TaskDao = database.taskDao()

    @Provides
    fun provideHomeAppDao(database: FocusDatabase): HomeAppDao = database.homeAppDao()

    @Provides
    fun provideRestrictedAppDao(database: FocusDatabase): RestrictedAppDao = database.restrictedAppDao()

    @Provides
    fun provideLimiterStateDao(database: FocusDatabase): LimiterStateDao = database.limiterStateDao()
}
