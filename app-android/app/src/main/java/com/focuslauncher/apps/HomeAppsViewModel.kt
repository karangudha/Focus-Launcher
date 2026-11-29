package com.focuslauncher.apps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslauncher.data.HomeAppEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@HiltViewModel
class HomeAppsViewModel @Inject constructor(
    private val repository: HomeAppsRepository
) : ViewModel() {
    companion object { const val MAX_HOME_APPS = 4 }

    private val _availableApps = MutableStateFlow<List<LaunchableApp>>(emptyList())
    val availableApps: StateFlow<List<LaunchableApp>> = _availableApps.asStateFlow()

    private val _selectedPackages = MutableStateFlow<List<String>>(emptyList())
    val selectedPackages: StateFlow<List<String>> = _selectedPackages.asStateFlow()

    private val _selectedApps = MutableStateFlow<List<LaunchableApp>>(emptyList())
    val selectedApps: StateFlow<List<LaunchableApp>> = _selectedApps.asStateFlow()

    private val _limitReached = MutableStateFlow(false)
    val limitReached: StateFlow<Boolean> = _limitReached.asStateFlow()
    private val saveMutex = Mutex()

    init {
        // 1. Observe selected packages and immediately resolve just those (up to 4) apps
        viewModelScope.launch {
            repository.observeSelection().collect { saved ->
                val packages = saved.sortedBy(HomeAppEntity::position).map(HomeAppEntity::packageName)
                _selectedPackages.value = packages
                val loaded = withContext(Dispatchers.IO) {
                    repository.loadSelectedApps(packages)
                }
                _selectedApps.value = loaded
            }
        }
        // 2. Preload all available apps into repository cache in the background
        viewModelScope.launch(Dispatchers.IO) {
            val all = repository.loadAvailableApps()
            _availableApps.value = all
            val byPackage = all.associateBy { it.packageName }
            val refreshed = _selectedPackages.value.mapNotNull(byPackage::get)
            if (refreshed.isNotEmpty()) {
                _selectedApps.value = refreshed
            }
        }
    }

    fun toggle(packageName: String) {
        val current = _selectedPackages.value
        val updated = if (packageName in current) {
            current - packageName
        } else {
            if (current.size >= MAX_HOME_APPS) {
                _limitReached.value = true
                return
            }
            _limitReached.value = false
            current + packageName
        }
        _limitReached.value = false
        _selectedPackages.value = updated
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                repository.loadSelectedApps(updated)
            }
            _selectedApps.value = loaded
            saveMutex.withLock {
                withContext(Dispatchers.IO) { repository.replaceSelection(updated) }
            }
        }
    }

    fun clearLimitMessage() {
        _limitReached.value = false
    }
}
