package com.focuslauncher.tasks.suggestion

enum class SuggestedEffort { Light, Medium, Deep }

data class SuggestionCandidate(
    val id: Long,
    val title: String,
    val plannedStartMinutes: Int?,
    val durationMinutes: Int,
    val effort: SuggestedEffort
)

data class TaskSuggestion(val task: SuggestionCandidate, val reason: String)

object SuggestionTimeConfig {
    const val MORNING_START = 5
    const val AFTERNOON_START = 12
    const val EVENING_START = 17
    const val PLANNED_EARLY_WINDOW_MINUTES = 15
    const val PLANNED_LATE_WINDOW_MINUTES = 30

    val morningEffortOrder = listOf(SuggestedEffort.Deep, SuggestedEffort.Medium, SuggestedEffort.Light)
    val afternoonEffortOrder = listOf(SuggestedEffort.Light, SuggestedEffort.Medium, SuggestedEffort.Deep)
    val eveningEffortOrder = listOf(SuggestedEffort.Medium, SuggestedEffort.Light, SuggestedEffort.Deep)

    fun period(hourOfDay: Int): String = when {
        hourOfDay in MORNING_START until AFTERNOON_START -> "morning"
        hourOfDay in AFTERNOON_START until EVENING_START -> "afternoon"
        else -> "evening"
    }

    fun effortOrder(hourOfDay: Int): List<SuggestedEffort> = when (period(hourOfDay)) {
        "morning" -> morningEffortOrder
        "afternoon" -> afternoonEffortOrder
        else -> eveningEffortOrder
    }
}

object TaskSuggestionEngine {
    fun suggest(
        tasks: List<SuggestionCandidate>,
        hourOfDay: Int,
        minuteOfDay: Int,
        skippedIds: Set<Long> = emptySet()
    ): TaskSuggestion? {
        val available = tasks.filterNot { it.id in skippedIds }
        val plannedNow = available
            .filter { task ->
                val planned = task.plannedStartMinutes ?: return@filter false
                val delta = planned - minuteOfDay
                delta in -SuggestionTimeConfig.PLANNED_EARLY_WINDOW_MINUTES..
                    SuggestionTimeConfig.PLANNED_LATE_WINDOW_MINUTES
            }
            .minWithOrNull(compareBy<SuggestionCandidate> { kotlin.math.abs(it.plannedStartMinutes!! - minuteOfDay) }
                .thenBy { it.plannedStartMinutes }
                .thenBy { it.id })

        if (plannedNow != null) return TaskSuggestion(plannedNow, "Planned for now")
        if (available.isEmpty()) return null

        val period = SuggestionTimeConfig.period(hourOfDay)
        val effortOrder = SuggestionTimeConfig.effortOrder(hourOfDay)
        val selected = available.minWithOrNull(
            compareBy<SuggestionCandidate> { effortOrder.indexOf(it.effort) }
                .thenBy { it.plannedStartMinutes ?: Int.MAX_VALUE }
                .thenBy { it.id }
        ) ?: return null

        val reason = "${selected.effort.name} task for the $period"
        return TaskSuggestion(selected, reason)
    }
}
