package com.focuslauncher.apps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class AppSearchViewModel @Inject constructor(
    private val repository: LaunchableAppsRepository
) : ViewModel() {
    private val _apps = MutableStateFlow<List<LaunchableApp>>(emptyList())
    val apps: StateFlow<List<LaunchableApp>> = _apps.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _apps.value = repository.loadApps()
        }
    }

    fun refresh(force: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            _apps.value = repository.loadApps(forceRefresh = force)
        }
    }
}
