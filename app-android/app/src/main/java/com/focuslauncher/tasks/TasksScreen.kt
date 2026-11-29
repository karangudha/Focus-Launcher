package com.focuslauncher.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.focuslauncher.data.TaskEntity
import com.focuslauncher.data.TaskStatus
import kotlinx.coroutines.delay
import java.time.LocalDate

@Composable
fun TasksScreen(viewModel: TaskViewModel = hiltViewModel()) {
    val tasks by viewModel.tasks.collectAsState()
    var formTask by remember { mutableStateOf<TaskEntity?>(null) }
    var showForm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            viewModel.refreshDay()
            delay(60_000)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Tasks", style = MaterialTheme.typography.headlineMedium)
                Text(LocalDate.now().toString(), style = MaterialTheme.typography.bodyMedium)
            }
            Button(onClick = { formTask = null; showForm = true }) { Text("Add task") }
        }

        if (tasks.isEmpty()) {
            Text("No tasks for today. Add one to get started.", modifier = Modifier.padding(top = 24.dp))
        } else {
            LazyColumn(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tasks, key = { it.id }) { task ->
                    TaskListRow(
                        task = task,
                        onToggle = { viewModel.toggleDone(task) },
                        onEdit = { formTask = task; showForm = true },
                        onDelete = { viewModel.delete(task) }
                    )
                }
            }
        }
    }

    if (showForm) {
        TaskFormDialog(
            task = formTask,
            onDismiss = { showForm = false },
            onSave = { viewModel.save(it); showForm = false }
        )
    }
}

@Composable
private fun TaskListRow(
    task: TaskEntity,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = task.status == TaskStatus.Done, onCheckedChange = { onToggle() })
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        textDecoration = if (task.status == TaskStatus.Done) TextDecoration.LineThrough else TextDecoration.None
                    )
                )
                val plannedTime = task.plannedStartMinutes?.let { "%02d:%02d".format(it / 60, it % 60) }
                    ?: "No time set"
                Text("$plannedTime · ${task.durationMinutes} min · ${task.effort.name} · ${task.status.name}")
            }
        }
        Row(modifier = Modifier.align(Alignment.End)) {
            TextButton(onClick = onEdit) { Text("Edit") }
            TextButton(onClick = onDelete) { Text("Delete") }
        }
    }
}
