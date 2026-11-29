package com.focuslauncher.apps

import androidx.room.withTransaction
import com.focuslauncher.data.LimiterPhase
import com.focuslauncher.data.LimiterStateDao
import com.focuslauncher.data.LimiterStateEntity
import com.focuslauncher.data.RestrictedAppDao
import com.focuslauncher.data.RestrictedAppEntity
import com.focuslauncher.data.FocusDatabase
import com.focuslauncher.limiter.LimiterOutput
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

data class RestrictedAppDetail(
    val app: RestrictedAppEntity?,
    val state: LimiterStateEntity?
)

@Singleton
class RestrictedAppsRepository @Inject constructor(
    private val database: FocusDatabase,
    private val restrictedAppDao: RestrictedAppDao,
    private val limiterStateDao: LimiterStateDao
) {
    fun observeAll(): Flow<List<RestrictedAppEntity>> = restrictedAppDao.observeAll()

    suspend fun refreshDay(today: LocalDate) = database.withTransaction {
        restrictedAppDao.getAll().forEach { app ->
            val oldState = limiterStateDao.get(app.packageName)
                ?: newLimiterState(app.packageName, today)
            if (oldState.day != today.toString()) {
                if (app.pendingRemoval) {
                    restrictedAppDao.delete(app.packageName)
                    limiterStateDao.delete(app.packageName)
                } else {
                    limiterStateDao.save(resetForDay(oldState, today))
                    val updatedApp = app.pendingAllowanceMinutes?.let { pending ->
                        app.copy(allowanceMinutes = pending, pendingAllowanceMinutes = null)
                    } ?: app
                    if (updatedApp != app) restrictedAppDao.save(updatedApp)
                }
            } else if (limiterStateDao.get(app.packageName) == null) {
                limiterStateDao.save(oldState)
            }
        }
    }

    suspend fun detailForToday(packageName: String, today: LocalDate): RestrictedAppDetail = database.withTransaction {
        detailForTodayInTransaction(packageName, today)
    }

    private suspend fun detailForTodayInTransaction(packageName: String, today: LocalDate): RestrictedAppDetail {
        val app = restrictedAppDao.get(packageName) ?: return RestrictedAppDetail(null, null)
        val state = limiterStateDao.get(packageName) ?: newLimiterState(packageName, today)
        return if (state.day != today.toString()) {
            if (app.pendingRemoval) {
                restrictedAppDao.delete(packageName)
                limiterStateDao.delete(packageName)
                return RestrictedAppDetail(null, null)
            }
            val updatedApp = app.pendingAllowanceMinutes?.let { app.copy(allowanceMinutes = it, pendingAllowanceMinutes = null) } ?: app
            val updatedState = resetForDay(state, today)
            restrictedAppDao.save(updatedApp)
            limiterStateDao.save(updatedState)
            RestrictedAppDetail(updatedApp, updatedState)
        } else {
            if (limiterStateDao.get(packageName) == null) limiterStateDao.save(state)
            RestrictedAppDetail(app, state)
        }
    }

    suspend fun addUsageSeconds(packageName: String, seconds: Long, today: LocalDate) = database.withTransaction {
        if (seconds <= 0) return@withTransaction
        val currentState = limiterStateDao.get(packageName)
        if (currentState != null && currentState.day > today.toString()) return@withTransaction
        val detail = detailForTodayInTransaction(packageName, today)
        detail.state?.let { state ->
            limiterStateDao.save(state.copy(usedSecondsToday = state.usedSecondsToday + seconds))
        }
    }

    suspend fun saveLimiterOutput(packageName: String, output: LimiterOutput) = database.withTransaction {
        val app = restrictedAppDao.get(packageName) ?: return@withTransaction
        val engineState = output.state
        restrictedAppDao.save(
            app.copy(
                allowanceMinutes = output.allowance.currentMinutes,
                pendingAllowanceMinutes = output.allowance.pendingMinutes
            )
        )
        limiterStateDao.save(
            LimiterStateEntity(
                packageName = packageName,
                day = engineState.day.toString(),
                usedSecondsToday = engineState.usedSecondsToday,
                sessionCount = engineState.sessionCount,
                phase = when (engineState.phase) {
                    com.focuslauncher.limiter.LimiterPhase.Free -> LimiterPhase.Free
                    com.focuslauncher.limiter.LimiterPhase.InSession -> LimiterPhase.InSession
                    com.focuslauncher.limiter.LimiterPhase.Cooldown -> LimiterPhase.Cooldown
                },
                sessionEndsAt = engineState.sessionEndsAt?.toEpochMilli(),
                sessionMinutes = engineState.sessionMinutes,
                cooldownEndsAt = engineState.cooldownEndsAt?.toEpochMilli()
            )
        )
    }

    suspend fun saveAllowance(
        packageName: String,
        allowanceMinutes: Int,
        today: LocalDate,
        nowMillis: Long,
        delayLoosening: Boolean
    ) = database.withTransaction {
        val current = restrictedAppDao.get(packageName)
        if (current == null) {
            restrictedAppDao.save(
                RestrictedAppEntity(packageName, allowanceMinutes, createdAt = nowMillis)
            )
            limiterStateDao.save(newLimiterState(packageName, today))
        } else if (delayLoosening && allowanceMinutes > current.allowanceMinutes) {
            restrictedAppDao.save(
                current.copy(pendingAllowanceMinutes = allowanceMinutes, pendingRemoval = false)
            )
        } else {
            restrictedAppDao.save(
                current.copy(
                    allowanceMinutes = allowanceMinutes,
                    pendingAllowanceMinutes = null,
                    pendingRemoval = false
                )
            )
            if (limiterStateDao.get(packageName) == null) limiterStateDao.save(newLimiterState(packageName, today))
        }
    }

    suspend fun removeRestriction(packageName: String, delayLoosening: Boolean) = database.withTransaction {
        val current = restrictedAppDao.get(packageName) ?: return@withTransaction
        if (delayLoosening) {
            restrictedAppDao.save(current.copy(pendingAllowanceMinutes = null, pendingRemoval = true))
        } else {
            restrictedAppDao.delete(packageName)
            limiterStateDao.delete(packageName)
        }
    }

    private fun newLimiterState(packageName: String, today: LocalDate) = LimiterStateEntity(
        packageName = packageName,
        day = today.toString(),
        phase = LimiterPhase.Free
    )

    private fun resetForDay(state: LimiterStateEntity, today: LocalDate) = state.copy(
        day = today.toString(),
        usedSecondsToday = 0,
        sessionCount = 0,
        phase = LimiterPhase.Free,
        sessionEndsAt = null,
        sessionMinutes = null,
        cooldownEndsAt = null
    )
}
