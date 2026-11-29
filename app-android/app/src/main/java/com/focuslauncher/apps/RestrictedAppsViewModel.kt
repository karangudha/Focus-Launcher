package com.focuslauncher.apps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslauncher.data.LimiterDefaults
import com.focuslauncher.data.RestrictedAppEntity
import com.focuslauncher.data.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class RestrictedAppsViewModel @Inject constructor(
    private val repository: RestrictedAppsRepository,
    private val launchableAppsRepository: LaunchableAppsRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    val restrictedApps: StateFlow<List<RestrictedAppEntity>> = repository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _availableApps = MutableStateFlow<List<LaunchableApp>>(emptyList())
    val availableApps: StateFlow<List<LaunchableApp>> = _availableApps.asStateFlow()

    private val _editorDetail = MutableStateFlow<RestrictedAppDetail?>(null)
    val editorDetail: StateFlow<RestrictedAppDetail?> = _editorDetail.asStateFlow()

    private val _looseningDelayEnabled = MutableStateFlow(LimiterDefaults.LOOSENING_DELAY_ENABLED)
    val looseningDelayEnabled: StateFlow<Boolean> = _looseningDelayEnabled.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _availableApps.value = launchableAppsRepository.loadApps()
            _looseningDelayEnabled.value = settingsRepository.isLooseningDelayEnabled()
            repository.refreshDay(LocalDate.now())
        }
    }

    fun refreshDay() {
        viewModelScope.launch(Dispatchers.IO) { repository.refreshDay(LocalDate.now()) }
    }

    suspend fun loadEditor(packageName: String) {
        val today = LocalDate.now()
        repository.refreshDay(today)
        _editorDetail.value = withContext(Dispatchers.IO) { repository.detailForToday(packageName, today) }
    }

    suspend fun saveAllowance(packageName: String, allowanceMinutes: Int) {
        repository.saveAllowance(
            packageName = packageName,
            allowanceMinutes = allowanceMinutes,
            today = LocalDate.now(),
            nowMillis = System.currentTimeMillis(),
            delayLoosening = _looseningDelayEnabled.value
        )
    }

    suspend fun removeRestriction(packageName: String) {
        repository.removeRestriction(packageName, _looseningDelayEnabled.value)
    }

    fun appFor(packageName: String): LaunchableApp? =
        _availableApps.value.firstOrNull { it.packageName == packageName }
}
