package com.focuslauncher.limiter

import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime

object LimiterEngine {
    private data class SettledState(val state: LimiterState, val action: LimiterAction)

    fun reduce(
        initialState: LimiterState,
        initialAllowance: LimiterAllowance,
        settings: LimiterSettings,
        clock: LimiterClock,
        event: LimiterEvent
    ): LimiterOutput {
        val now = clock.now()
        var state = initialState
        var allowance = initialAllowance

        if (state.day != now.toLocalDate()) {
            state = state.copy(
                day = now.toLocalDate(),
                usedSecondsToday = 0,
                sessionCount = 0,
                phase = LimiterPhase.Free,
                sessionEndsAt = null,
                sessionMinutes = null,
                cooldownEndsAt = null
            )
            allowance = allowance.pendingMinutes?.let { LimiterAllowance(currentMinutes = it) }
                ?: allowance.copy(pendingMinutes = null)
        }

        when (event) {
            LimiterEvent.AppCameToFront -> {
                state = state.copy(appInForeground = true)
                val settled = settleTimers(state, settings, now)
                state = settled.state
                val action = when (state.phase) {
                    LimiterPhase.Cooldown -> LimiterAction.ShowCooldown(requireNotNull(state.cooldownEndsAt))
                    LimiterPhase.Free -> if (allowanceIsUsed(state, allowance)) {
                        LimiterAction.ShowDurationPicker
                    } else {
                        LimiterAction.None
                    }
                    LimiterPhase.InSession -> LimiterAction.None
                }
                return LimiterOutput(state, allowance, action)
            }

            LimiterEvent.AppLeftFront -> {
                state = state.copy(appInForeground = false)
                val settled = settleTimers(state, settings, now)
                return LimiterOutput(settled.state, allowance, LimiterAction.CloseOverlay)
            }

            LimiterEvent.TimeTick -> {
                val settled = settleTimers(state, settings, now)
                state = settled.state
                val limitSeconds = activeLimitMinutes(state, allowance).toLong() * 60
                if (state.appInForeground && state.phase == LimiterPhase.Free) {
                    if (allowanceIsUsed(state, allowance)) {
                        return LimiterOutput(state, allowance, LimiterAction.ShowDurationPicker)
                    }
                    state = state.copy(
                        usedSecondsToday = (state.usedSecondsToday + 1).coerceAtMost(limitSeconds)
                    )
                    if (allowanceIsUsed(state, allowance)) {
                        return LimiterOutput(state, allowance, LimiterAction.ShowDurationPicker)
                    }
                }
                val action = if (state.phase == LimiterPhase.Cooldown && state.appInForeground) {
                    LimiterAction.ShowCooldown(requireNotNull(state.cooldownEndsAt))
                } else if (settled.action == LimiterAction.CloseOverlay) {
                    LimiterAction.CloseOverlay
                } else {
                    settled.action
                }
                return LimiterOutput(state, allowance, action)
            }

            is LimiterEvent.DurationChosen -> {
                val settled = settleTimers(state, settings, now)
                state = settled.state
                if (event.minutes != 5 && event.minutes != 15) {
                    return LimiterOutput(state, allowance, LimiterAction.ShowDurationPicker)
                }
                if (state.phase != LimiterPhase.Free || !allowanceIsUsed(state, allowance)) {
                    return LimiterOutput(state, allowance, settled.action)
                }
                val sessionCount = state.sessionCount + 1
                val waitMinutes = cooldownMinutes(event.minutes, sessionCount, settings.maximumCooldownMinutes)
                val waitEndsAt = now.toInstant().plus(Duration.ofMinutes(waitMinutes.toLong()))
                state = state.copy(
                    sessionCount = sessionCount,
                    phase = LimiterPhase.Cooldown,
                    sessionEndsAt = null,
                    sessionMinutes = event.minutes,
                    cooldownEndsAt = waitEndsAt,
                    usedSecondsToday = 0
                )
                return LimiterOutput(state, allowance, LimiterAction.ShowCooldown(waitEndsAt))
            }

            LimiterEvent.NeverMind -> {
                val settled = settleTimers(state, settings, now)
                state = settled.state.copy(appInForeground = false)
                return LimiterOutput(state, allowance, LimiterAction.CloseOverlay)
            }
        }
    }

    private fun settleTimers(
        initial: LimiterState,
        settings: LimiterSettings,
        now: ZonedDateTime
    ): SettledState {
        var state = initial
        var action: LimiterAction = LimiterAction.None
        val nowInstant = now.toInstant()

        if (state.phase == LimiterPhase.Cooldown && state.cooldownEndsAt?.let { !nowInstant.isBefore(it) } == true) {
            state = state.copy(
                phase = LimiterPhase.Free,
                cooldownEndsAt = null,
                sessionEndsAt = null
            )
            action = if (state.appInForeground) LimiterAction.CloseOverlay else LimiterAction.None
        }

        if (state.phase == LimiterPhase.InSession && state.sessionEndsAt?.let { !nowInstant.isBefore(it) } == true) {
            state = state.copy(
                phase = LimiterPhase.Free,
                sessionEndsAt = null,
                cooldownEndsAt = null
            )
            if (state.appInForeground) action = LimiterAction.ShowDurationPicker
        }

        return SettledState(state, action)
    }

    private fun cooldownMinutes(sessionMinutes: Int, sessionCount: Int, maximum: Int): Int {
        val calculated = if (sessionMinutes == 5) sessionCount + 1 else 5 + 2 * (sessionCount - 1)
        return calculated.coerceAtLeast(0).coerceAtMost(maximum.coerceAtLeast(0))
    }

    private fun activeLimitMinutes(state: LimiterState, allowance: LimiterAllowance): Int =
        state.sessionMinutes ?: allowance.currentMinutes

    private fun allowanceIsUsed(state: LimiterState, allowance: LimiterAllowance): Boolean =
        state.usedSecondsToday >= activeLimitMinutes(state, allowance).toLong() * 60
}
