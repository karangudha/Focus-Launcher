package com.focuslauncher.limiter

import java.time.ZonedDateTime

fun interface LimiterClock {
    fun now(): ZonedDateTime
}

object SystemLimiterClock : LimiterClock {
    override fun now(): ZonedDateTime = ZonedDateTime.now()
}
