package com.focuslauncher.tasks

import com.focuslauncher.data.TaskDao
import com.focuslauncher.data.TaskEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class TaskRepository @Inject constructor(private val taskDao: TaskDao) {
    fun observeForDay(day: String): Flow<List<TaskEntity>> = taskDao.observeForDay(day)
    suspend fun save(task: TaskEntity) = taskDao.save(task)
    suspend fun delete(task: TaskEntity) = taskDao.delete(task)
}
