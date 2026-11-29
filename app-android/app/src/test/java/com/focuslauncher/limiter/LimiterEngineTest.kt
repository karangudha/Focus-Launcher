package com.focuslauncher.limiter

import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LimiterEngineTest {
    private class FakeClock(var current: ZonedDateTime) : LimiterClock {
        override fun now(): ZonedDateTime = current
        fun advanceSeconds(seconds: Long) { current = current.plusSeconds(seconds) }
    }

    private val now = ZonedDateTime.of(2026, 11, 16, 10, 0, 0, 0, ZoneOffset.UTC)

    private fun freeState(
        clock: FakeClock,
        usedSeconds: Long = 0,
        allowanceMinutes: Int = 30,
        foreground: Boolean = false
    ) = LimiterState(
        day = clock.now().toLocalDate(),
        usedSecondsToday = usedSeconds,
        appInForeground = foreground
    ) to LimiterAllowance(allowanceMinutes)

    @Test
    fun `app opening with allowance remaining does not show overlay and ticks accumulate usage`() {
        val clock = FakeClock(now)
        val (state, allowance) = freeState(clock, allowanceMinutes = 1)

        val opened = LimiterEngine.reduce(state, allowance, LimiterSettings(), clock, LimiterEvent.AppCameToFront)
        val firstTick = LimiterEngine.reduce(opened.state, opened.allowance, LimiterSettings(), clock, LimiterEvent.TimeTick)
        val ticked = LimiterEngine.reduce(firstTick.state, firstTick.allowance, LimiterSettings(), clock, LimiterEvent.TimeTick)

        assertEquals(LimiterAction.None, opened.action)
        assertEquals(LimiterAction.None, firstTick.action)
        assertEquals(LimiterAction.None, ticked.action)
        assertEquals(2L, ticked.state.usedSecondsToday)
    }

    @Test
    fun `allowance reaching zero while in front shows duration picker`() {
        val clock = FakeClock(now)
        val state = LimiterState(clock.now().toLocalDate(), usedSecondsToday = 59, appInForeground = true)

        val result = LimiterEngine.reduce(state, LimiterAllowance(1), LimiterSettings(), clock, LimiterEvent.TimeTick)

        assertEquals(60L, result.state.usedSecondsToday)
        assertEquals(LimiterAction.ShowDurationPicker, result.action)
    }

    @Test
    fun `choosing 5 minute duration resets used time to zero and sets cooldown`() {
        val clock = FakeClock(now)
        val state = LimiterState(clock.now().toLocalDate(), usedSecondsToday = 1800, appInForeground = true)
        val allowance = LimiterAllowance(30)

        // Session 1: 5 min -> W(1) with p=1.20 is 2.495 min (150s)
        val waitSeconds = LimiterEngine.calculateWaitSeconds(5, 1, 1.20)
        assertEquals(150L, waitSeconds)

        val result = LimiterEngine.reduce(state, allowance, LimiterSettings(), clock, LimiterEvent.DurationChosen(5, waitSeconds))

        assertEquals(1, result.state.sessionCount)
        assertEquals(LimiterPhase.Cooldown, result.state.phase)
        assertEquals(5, result.state.sessionMinutes)
        assertEquals(0L, result.state.usedSecondsToday)
        assertEquals(now.toInstant().plusSeconds(150), result.state.cooldownEndsAt)
        assertEquals(LimiterAction.ShowCooldown(now.toInstant().plusSeconds(150)), result.action)
    }

    @Test
    fun `choosing 15 minute duration calculates dynamic cooldown based on session count`() {
        val clock = FakeClock(now)
        // Session count already 1, next is 2: 15-min wait is 2 * W(2). With p=1.20: 2 * 4.093 min = 491s
        val waitSeconds15 = LimiterEngine.calculateWaitSeconds(15, 2, 1.20)
        assertEquals(491L, waitSeconds15)

        val state = LimiterState(clock.now().toLocalDate(), usedSecondsToday = 300, sessionCount = 1, sessionMinutes = 5, appInForeground = true)
        val allowance = LimiterAllowance(30)

        val result = LimiterEngine.reduce(state, allowance, LimiterSettings(), clock, LimiterEvent.DurationChosen(15, waitSeconds15))

        assertEquals(2, result.state.sessionCount)
        assertEquals(LimiterPhase.Cooldown, result.state.phase)
        assertEquals(15, result.state.sessionMinutes)
        assertEquals(0L, result.state.usedSecondsToday)
        assertEquals(now.toInstant().plusSeconds(491), result.state.cooldownEndsAt)
    }

    @Test
    fun `ticks during cooldown do not increment usedSecondsToday`() {
        val clock = FakeClock(now)
        val state = LimiterState(
            day = clock.now().toLocalDate(),
            usedSecondsToday = 0,
            sessionCount = 1,
            phase = LimiterPhase.Cooldown,
            cooldownEndsAt = now.toInstant().plusSeconds(120),
            sessionMinutes = 5,
            appInForeground = true
        )
        val allowance = LimiterAllowance(30)

        val result = LimiterEngine.reduce(state, allowance, LimiterSettings(), clock, LimiterEvent.TimeTick)

        assertEquals(0L, result.state.usedSecondsToday)
        assertEquals(LimiterPhase.Cooldown, result.state.phase)
    }

    @Test
    fun `opening app during cooldown shows stored cooldown end time and keeps time stopped`() {
        val clock = FakeClock(now)
        val end = now.toInstant().plusSeconds(120)
        val state = LimiterState(clock.now().toLocalDate(), phase = LimiterPhase.Cooldown, cooldownEndsAt = end, usedSecondsToday = 0)

        val result = LimiterEngine.reduce(state, LimiterAllowance(30), LimiterSettings(), clock, LimiterEvent.AppCameToFront)

        assertEquals(LimiterAction.ShowCooldown(end), result.action)
        assertEquals(0L, result.state.usedSecondsToday)
    }

    @Test
    fun `after cooldown ends, usage accumulates from zero up to chosen duration at any later time`() {
        val clock = FakeClock(now)
        // 1. Choose 5 minutes
        val stateUsed = LimiterState(clock.now().toLocalDate(), usedSecondsToday = 1800, appInForeground = true)
        val chosen = LimiterEngine.reduce(stateUsed, LimiterAllowance(30), LimiterSettings(), clock, LimiterEvent.DurationChosen(5))

        // 2. User leaves to home screen during cooldown
        val left = LimiterEngine.reduce(chosen.state, chosen.allowance, LimiterSettings(), clock, LimiterEvent.AppLeftFront)
        assertEquals(0L, left.state.usedSecondsToday)
        assertFalse(left.state.appInForeground)

        // 3. Cooldown finishes (advance 3 hours later)
        clock.advanceSeconds(3 * 3600)

        // 4. User opens the app 3 hours later -> opens freely!
        val opened = LimiterEngine.reduce(left.state, left.allowance, LimiterSettings(), clock, LimiterEvent.AppCameToFront)
        assertEquals(LimiterAction.None, opened.action)
        assertEquals(LimiterPhase.Free, opened.state.phase)
        assertNull(opened.state.cooldownEndsAt)
        assertEquals(0L, opened.state.usedSecondsToday)

        // 5. User uses the app for 299 seconds -> still permitted
        var current = opened
        repeat(299) {
            clock.advanceSeconds(1)
            current = LimiterEngine.reduce(current.state, current.allowance, LimiterSettings(), clock, LimiterEvent.TimeTick)
        }
        assertEquals(299L, current.state.usedSecondsToday)
        assertEquals(LimiterAction.None, current.action)

        // 6. User reaches 300 seconds (5 min chosen limit) -> ShowDurationPicker!
        clock.advanceSeconds(1)
        val limitReached = LimiterEngine.reduce(current.state, current.allowance, LimiterSettings(), clock, LimiterEvent.TimeTick)
        assertEquals(300L, limitReached.state.usedSecondsToday)
        assertEquals(LimiterAction.ShowDurationPicker, limitReached.action)
    }

    @Test
    fun `never mind does not reset used seconds and reopening immediately asks for duration`() {
        val clock = FakeClock(now)
        val (state, allowance) = freeState(clock, usedSeconds = 30 * 60L, allowanceMinutes = 30, foreground = true)

        val dismissed = LimiterEngine.reduce(state, allowance, LimiterSettings(), clock, LimiterEvent.NeverMind)

        assertEquals(LimiterPhase.Free, dismissed.state.phase)
        assertEquals(1800L, dismissed.state.usedSecondsToday)
        assertFalse(dismissed.state.appInForeground)
        assertEquals(LimiterAction.CloseOverlay, dismissed.action)

        // User reopens the app later without picking a duration -> popup appears again
        clock.advanceSeconds(600)
        val reopened = LimiterEngine.reduce(dismissed.state, dismissed.allowance, LimiterSettings(), clock, LimiterEvent.AppCameToFront)
        assertEquals(LimiterAction.ShowDurationPicker, reopened.action)
    }

    @Test
    fun `cooldown grows without maximum cap when session count is high`() {
        val clock = FakeClock(now)
        val state = LimiterState(clock.now().toLocalDate(), usedSecondsToday = 1800, sessionCount = 59, appInForeground = true)
        val wait60 = LimiterEngine.calculateWaitSeconds(5, 60, 1.20)

        // Session 60 wait time exceeds 30 minutes (1800s) because max cap is removed
        assertTrue("Expected wait time to exceed 1800s but was $wait60", wait60 > 1800L)

        val result = LimiterEngine.reduce(state, LimiterAllowance(30), LimiterSettings(), clock, LimiterEvent.DurationChosen(5, wait60))

        assertEquals(now.toInstant().plusSeconds(wait60), result.state.cooldownEndsAt)
    }

    @Test
    fun `waiting time equation calculates exact fractional minutes for 5-min and 15-min sessions`() {
        // n = 1, p = 1.20
        // W(1) = 1.0 + [3.5^1.2 - 2.5^1.2] = 2.495 min -> 150 seconds
        val wait5_p12 = LimiterEngine.calculateWaitSeconds(5, 1, 1.20)
        assertEquals(150L, wait5_p12)

        // 15-min session is 2 * W(1) -> 300 seconds
        val wait15_p12 = LimiterEngine.calculateWaitSeconds(15, 1, 1.20)
        assertEquals(300L, wait15_p12)

        // n = 1, p = 1.50
        // W(1) = 1.0 + [3.5^1.5 - 2.5^1.5] = 3.595 min -> 216 seconds
        val wait5_p15 = LimiterEngine.calculateWaitSeconds(5, 1, 1.50)
        assertEquals(216L, wait5_p15)

        // 15-min session is 2 * W(1) -> 431 seconds
        val wait15_p15 = LimiterEngine.calculateWaitSeconds(15, 1, 1.50)
        assertEquals(431L, wait15_p15)
    }

    @Test
    fun `random exponent is always within 1_20 and 1_50`() {
        repeat(100) {
            val p = LimiterEngine.randomExponent()
            assertTrue(p >= 1.20)
            assertTrue(p < 1.50)
        }
    }

    @Test
    fun `formatWaitTime produces mm ss Option A format`() {
        assertEquals("2m 30s", formatWaitTime(150))
        assertEquals("5m 00s", formatWaitTime(300))
        assertEquals("4m 06s", formatWaitTime(246))
        assertEquals("8m 11s", formatWaitTime(491))
    }

    @Test
    fun `day rollover resets usage sessions phase and times`() {
        val clock = FakeClock(now)
        val state = LimiterState(
            day = clock.now().toLocalDate().minusDays(1),
            usedSecondsToday = 900,
            sessionCount = 3,
            phase = LimiterPhase.Cooldown,
            sessionEndsAt = null,
            sessionMinutes = 15,
            cooldownEndsAt = now.toInstant().plusSeconds(900)
        )

        val result = LimiterEngine.reduce(state, LimiterAllowance(30), LimiterSettings(), clock, LimiterEvent.AppCameToFront)

        assertEquals(clock.now().toLocalDate(), result.state.day)
        assertEquals(0L, result.state.usedSecondsToday)
        assertEquals(0, result.state.sessionCount)
        assertEquals(LimiterPhase.Free, result.state.phase)
        assertNull(result.state.sessionEndsAt)
        assertNull(result.state.sessionMinutes)
        assertNull(result.state.cooldownEndsAt)
    }

    @Test
    fun `zero allowance asks for a duration on first opening`() {
        val clock = FakeClock(now)
        val (state, allowance) = freeState(clock, allowanceMinutes = 0)

        val result = LimiterEngine.reduce(state, allowance, LimiterSettings(), clock, LimiterEvent.AppCameToFront)

        assertEquals(LimiterAction.ShowDurationPicker, result.action)
        assertEquals(0, result.state.sessionCount)
    }

    @Test
    fun `pending allowance increase applies on rollover and stays pending before rollover`() {
        val clock = FakeClock(now)
        val yesterday = LimiterState(day = now.toLocalDate().minusDays(1), usedSecondsToday = 1800)
        val pending = LimiterAllowance(currentMinutes = 30, pendingMinutes = 60)
        val rolled = LimiterEngine.reduce(yesterday, pending, LimiterSettings(), clock, LimiterEvent.AppCameToFront)

        assertEquals(60, rolled.allowance.currentMinutes)
        assertNull(rolled.allowance.pendingMinutes)
        assertEquals(LimiterAction.None, rolled.action)

        val todayUsed = LimiterState(clock.now().toLocalDate(), usedSecondsToday = 30 * 60L)
        val beforeMidnight = LimiterEngine.reduce(todayUsed, pending, LimiterSettings(), clock, LimiterEvent.AppCameToFront)
        assertEquals(30, beforeMidnight.allowance.currentMinutes)
        assertEquals(60, beforeMidnight.allowance.pendingMinutes)
        assertEquals(LimiterAction.ShowDurationPicker, beforeMidnight.action)
    }
}
