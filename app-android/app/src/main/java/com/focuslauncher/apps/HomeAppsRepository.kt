package com.focuslauncher.apps

import com.focuslauncher.data.HomeAppDao
import com.focuslauncher.data.HomeAppEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class HomeAppsRepository @Inject constructor(
    private val homeAppDao: HomeAppDao,
    private val launchableAppsRepository: LaunchableAppsRepository
) {
    fun observeSelection(): Flow<List<HomeAppEntity>> = homeAppDao.observeAll()

    suspend fun loadAvailableApps(): List<LaunchableApp> = launchableAppsRepository.loadApps()

    fun loadSelectedApps(packageNames: List<String>): List<LaunchableApp> =
        launchableAppsRepository.loadAppsForPackages(packageNames)

    suspend fun replaceSelection(packageNames: List<String>) {
        homeAppDao.replaceAll(packageNames.mapIndexed { index, packageName ->
            HomeAppEntity(packageName = packageName, position = index)
        })
    }
}
