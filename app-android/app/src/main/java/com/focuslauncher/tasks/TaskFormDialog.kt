package com.focuslauncher.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.focuslauncher.data.Effort
import com.focuslauncher.data.TaskEntity

@Composable
fun TaskFormDialog(
    task: TaskEntity?,
    onDismiss: () -> Unit,
    onSave: (TaskEntity) -> Unit
) {
    var title by remember(task?.id) { mutableStateOf(task?.title.orEmpty()) }
    var timeText by remember(task?.id) {
        mutableStateOf(task?.plannedStartMinutes?.let { "%02d:%02d".format(it / 60, it % 60) }.orEmpty())
    }
    var durationText by remember(task?.id) { mutableStateOf((task?.durationMinutes ?: 25).toString()) }
    var effort by remember(task?.id) { mutableStateOf(task?.effort ?: Effort.Medium) }
    val duration = durationText.toIntOrNull()
    val plannedMinutes = parseTime(timeText)
    val timeValid = timeText.isBlank() || plannedMinutes != null
    val canSave = title.isNotBlank() && duration != null && duration > 0 && timeValid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (task == null) "Add task" else "Edit task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = timeText,
                    onValueChange = { timeText = it },
                    label = { Text("Start time (optional, HH:MM)") },
                    supportingText = { if (!timeValid) Text("Enter a time such as 09:30") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = durationText,
                    onValueChange = { durationText = it.filter { character -> character.isDigit() } },
                    label = { Text("Duration (minutes)") },
                    supportingText = { if (durationText.isNotEmpty() && (duration == null || duration <= 0)) Text("Enter a positive number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Effort")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Effort.entries.forEach { option ->
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = effort == option, onClick = { effort = option })
                            Text(option.name)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    onSave(
                        (task ?: TaskEntity(title = title.trim(), createdDay = "" )).copy(
                            title = title.trim(),
                            plannedStartMinutes = plannedMinutes,
                            durationMinutes = duration!!,
                            effort = effort
                        )
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun parseTime(value: String): Int? {
    if (value.isBlank()) return null
    val parts = value.split(":")
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour * 60 + minute
}
