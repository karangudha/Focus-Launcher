package com.focuslauncher.tasks.suggestion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskSuggestionEngineTest {
    private fun task(
        id: Long,
        effort: SuggestedEffort,
        planned: Int? = null
    ) = SuggestionCandidate(id, "Task $id", planned, 25, effort)

    @Test
    fun `effort preference follows time of day`() {
        val tasks = listOf(
            task(1, SuggestedEffort.Light),
            task(2, SuggestedEffort.Medium),
            task(3, SuggestedEffort.Deep)
        )
        val cases = listOf(
            Triple(8, 3L, "Deep task for the morning"),
            Triple(13, 1L, "Light task for the afternoon"),
            Triple(19, 2L, "Medium task for the evening"),
            Triple(2, 2L, "Medium task for the evening")
        )

        cases.forEach { (hour, expectedId, expectedReason) ->
            val suggestion = TaskSuggestionEngine.suggest(tasks, hour, 0)
            assertEquals(expectedId, suggestion?.task?.id)
            assertEquals(expectedReason, suggestion?.reason)
        }
    }

    @Test
    fun `closest task in the planned window wins over effort preference`() {
        val tasks = listOf(
            task(1, SuggestedEffort.Deep, planned = 600),
            task(2, SuggestedEffort.Light, planned = 620),
            task(3, SuggestedEffort.Medium, planned = 645)
        )

        val suggestion = TaskSuggestionEngine.suggest(tasks, 10, 619)

        assertEquals(2L, suggestion?.task?.id)
        assertEquals("Planned for now", suggestion?.reason)
    }

    @Test
    fun `planned window includes fifteen minutes before and thirty after`() {
        val before = task(1, SuggestedEffort.Light, planned = 585)
        val after = task(2, SuggestedEffort.Light, planned = 630)
        val outside = task(3, SuggestedEffort.Deep, planned = 631)

        assertEquals(1L, TaskSuggestionEngine.suggest(listOf(before), 10, 600)?.task?.id)
        assertEquals(2L, TaskSuggestionEngine.suggest(listOf(after), 10, 600)?.task?.id)
        assertEquals(3L, TaskSuggestionEngine.suggest(listOf(outside), 10, 600)?.task?.id)
    }

    @Test
    fun `ties break by planned time then creation order`() {
        val tasks = listOf(
            task(3, SuggestedEffort.Light, planned = 700),
            task(2, SuggestedEffort.Light, planned = 690),
            task(1, SuggestedEffort.Light, planned = 690)
        )

        assertEquals(1L, TaskSuggestionEngine.suggest(tasks, 18, 800)?.task?.id)
    }

    @Test
    fun `swap skips current task and returns null when none remain`() {
        val tasks = listOf(task(1, SuggestedEffort.Medium), task(2, SuggestedEffort.Light))

        assertEquals(2L, TaskSuggestionEngine.suggest(tasks, 18, 800, setOf(1))?.task?.id)
        assertNull(TaskSuggestionEngine.suggest(tasks, 18, 800, setOf(1, 2)))
    }
}
