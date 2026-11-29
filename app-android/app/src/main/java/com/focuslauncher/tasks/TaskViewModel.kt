package com.focuslauncher.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslauncher.data.TaskEntity
import com.focuslauncher.data.TaskStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class TaskViewModel @Inject constructor(
    private val repository: TaskRepository
) : ViewModel() {
    private val day = MutableStateFlow(LocalDate.now().toString())
    val tasks: StateFlow<List<TaskEntity>> = day
        .flatMapLatest(repository::observeForDay)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _skippedUntil = MutableStateFlow<Map<Long, Long>>(emptyMap())
    val skippedUntil: StateFlow<Map<Long, Long>> = _skippedUntil.asStateFlow()

    fun refreshDay() {
        day.value = LocalDate.now().toString()
    }

    fun save(task: TaskEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.save(task.copy(createdDay = day.value))
        }
    }

    fun delete(task: TaskEntity) {
        viewModelScope.launch(Dispatchers.IO) { repository.delete(task) }
    }

    fun start(task: TaskEntity, nowMillis: Long) {
        save(task.copy(status = TaskStatus.InProgress, startedAt = nowMillis, completedAt = null))
    }

    fun complete(task: TaskEntity, nowMillis: Long) {
        save(task.copy(status = TaskStatus.Done, completedAt = nowMillis))
    }

    fun toggleDone(task: TaskEntity) {
        save(
            if (task.status == TaskStatus.Done) {
                task.copy(status = TaskStatus.Pending, completedAt = null)
            } else {
                task.copy(status = TaskStatus.Done, completedAt = System.currentTimeMillis())
            }
        )
    }

    fun skip(taskId: Long, nowMillis: Long) {
        _skippedUntil.value = _skippedUntil.value.filterValues { it > nowMillis } +
            (taskId to nowMillis + 30 * 60 * 1000L)
    }

}
