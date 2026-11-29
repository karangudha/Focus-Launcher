package com.focuslauncher.limiter

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ForegroundStatus(
    val serviceConnected: Boolean = false,
    val packageName: String? = null,
    val restricted: Boolean = false,
    val usedSecondsToday: Long? = null
)

@Singleton
class ForegroundTracker @Inject constructor() {
    private val _status = MutableStateFlow(ForegroundStatus())
    val status: StateFlow<ForegroundStatus> = _status.asStateFlow()

    fun update(status: ForegroundStatus) { _status.value = status }
}
