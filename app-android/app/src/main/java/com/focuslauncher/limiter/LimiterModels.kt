package com.focuslauncher.limiter

import java.time.Instant
import java.time.LocalDate

enum class LimiterPhase { Free, InSession, Cooldown }

data class LimiterState(
    val day: LocalDate,
    val usedSecondsToday: Long = 0,
    val sessionCount: Int = 0,
    val phase: LimiterPhase = LimiterPhase.Free,
    val sessionEndsAt: Instant? = null,
    val sessionMinutes: Int? = null,
    val cooldownEndsAt: Instant? = null,
    val appInForeground: Boolean = false
)

data class LimiterAllowance(
    val currentMinutes: Int,
    val pendingMinutes: Int? = null
)

data class LimiterSettings(val maximumCooldownMinutes: Int = DEFAULT_MAXIMUM_COOLDOWN_MINUTES) {
    companion object { const val DEFAULT_MAXIMUM_COOLDOWN_MINUTES = 30 }
}

sealed interface LimiterEvent {
    data object AppCameToFront : LimiterEvent
    data object AppLeftFront : LimiterEvent
    data object TimeTick : LimiterEvent
    data class DurationChosen(val minutes: Int, val customWaitSeconds: Long? = null) : LimiterEvent
    data object NeverMind : LimiterEvent
}

sealed interface LimiterAction {
    data object None : LimiterAction
    data object ShowDurationPicker : LimiterAction
    data class ShowCooldown(val endsAt: Instant) : LimiterAction
    data object CloseOverlay : LimiterAction
}

data class LimiterOutput(
    val state: LimiterState,
    val allowance: LimiterAllowance,
    val action: LimiterAction
)
