package com.focuslauncher.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class Effort { Light, Medium, Deep }
enum class TaskStatus { Pending, InProgress, Done }
enum class LimiterPhase { Free, InSession, Cooldown }

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val plannedStartMinutes: Int? = null,
    val durationMinutes: Int = 25,
    val effort: Effort = Effort.Medium,
    val status: TaskStatus = TaskStatus.Pending,
    val startedAt: Long? = null,
    val completedAt: Long? = null,
    val createdDay: String
)

@Entity(tableName = "restricted_apps")
data class RestrictedAppEntity(
    @PrimaryKey val packageName: String,
    val allowanceMinutes: Int = 30,
    val pendingAllowanceMinutes: Int? = null,
    val pendingRemoval: Boolean = false,
    val createdAt: Long
)

@Entity(tableName = "limiter_states")
data class LimiterStateEntity(
    @PrimaryKey val packageName: String,
    val day: String,
    val usedSecondsToday: Long = 0,
    val sessionCount: Int = 0,
    val phase: LimiterPhase = LimiterPhase.Free,
    val sessionEndsAt: Long? = null,
    val sessionMinutes: Int? = null,
    val cooldownEndsAt: Long? = null
)

@Entity(tableName = "home_apps")
data class HomeAppEntity(@PrimaryKey val packageName: String, val position: Int)
