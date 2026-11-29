package com.focuslauncher.tasks

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.focuslauncher.apps.HomeAppsPickerDialog
import com.focuslauncher.apps.HomeAppsViewModel
import com.focuslauncher.data.Effort
import com.focuslauncher.data.TaskEntity
import com.focuslauncher.data.TaskStatus
import com.focuslauncher.limiter.LimiterOffBanner
import com.focuslauncher.tasks.suggestion.SuggestedEffort
import com.focuslauncher.tasks.suggestion.SuggestionCandidate
import com.focuslauncher.tasks.suggestion.TaskSuggestionEngine
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    onOpenTasks: () -> Unit,
    onOpenRestrictedApps: () -> Unit,
    onOpenLimiterDebug: () -> Unit,
    onOpenSetup: () -> Unit,
    viewModel: TaskViewModel = hiltViewModel(),
    homeAppsViewModel: HomeAppsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val tasks by viewModel.tasks.collectAsState()
    val skippedUntil by viewModel.skippedUntil.collectAsState()
    val chosenApps by homeAppsViewModel.selectedApps.collectAsState()
    val allApps by homeAppsViewModel.availableApps.collectAsState()
    val selectedPackages by homeAppsViewModel.selectedPackages.collectAsState()
    val limitReached by homeAppsViewModel.limitReached.collectAsState()
    var showHomeAppsPicker by remember { mutableStateOf(false) }
    var overflowExpanded by remember { mutableStateOf(false) }
    val now by produceState(initialValue = LocalDateTime.now()) {
        while (true) {
            val current = LocalDateTime.now()
            value = current
            // Align delay with the next minute boundary to eliminate wasteful 1-second recompositions
            val millisToNextMinute = ((60 - current.second) * 1000L - (current.nano / 1_000_000L)).coerceIn(500L, 60_000L)
            delay(millisToNextMinute)
            viewModel.refreshDay()
        }
    }
    val nowMillis = now.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    val currentMinute = now.hour * 60 + now.minute
    val pending = tasks.filter { it.status == TaskStatus.Pending }
    val suggestion = remember(tasks, skippedUntil, now.hour, currentMinute, nowMillis) {
        TaskSuggestionEngine.suggest(
            pending.map(TaskEntity::toSuggestionCandidate),
            now.hour,
            currentMinute,
            skippedUntil.filterValues { it > nowMillis }.keys
        )
    }
    val inProgress = tasks.firstOrNull { it.status == TaskStatus.InProgress }
    val laterTasks = pending
        .filter {
            it.plannedStartMinutes != null &&
                it.plannedStartMinutes >= currentMinute &&
                it.id != (inProgress?.id ?: suggestion?.task?.id)
        }
        .sortedBy { it.plannedStartMinutes }
        .take(3)

    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(now.format(DateTimeFormatter.ofPattern("HH:mm")), style = MaterialTheme.typography.displayMedium)
                Text(greeting(now.hour), style = MaterialTheme.typography.titleMedium)
            }
            androidx.compose.foundation.layout.Box {
                TextButton(onClick = { overflowExpanded = true }) { Text("More") }
                DropdownMenu(expanded = overflowExpanded, onDismissRequest = { overflowExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("Restricted apps") },
                        onClick = { overflowExpanded = false; onOpenRestrictedApps() }
                    )
                    DropdownMenuItem(
                        text = { Text("Limiter debug") },
                        onClick = { overflowExpanded = false; onOpenLimiterDebug() }
                    )
                    DropdownMenuItem(
                        text = { Text("Setup") },
                        onClick = { overflowExpanded = false; onOpenSetup() }
                    )
                }
            }
        }
        LimiterOffBanner(onOpenSetup)
        Spacer(Modifier.height(24.dp))

        Text("Do this now", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                when {
                    inProgress != null -> {
                        Text(inProgress.title, style = MaterialTheme.typography.headlineSmall)
                        val elapsed = inProgress.startedAt?.let { Duration.ofMillis((nowMillis - it).coerceAtLeast(0)) }
                        Text("In progress · ${elapsed?.toHoursAndMinutes() ?: "0 min"}")
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { viewModel.complete(inProgress, nowMillis) }) { Text("Done") }
                    }
                    suggestion != null -> {
                        Text(suggestion.task.title, style = MaterialTheme.typography.headlineSmall)
                        Text("${suggestion.task.durationMinutes} min · ${suggestion.reason}")
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                pending.firstOrNull { it.id == suggestion.task.id }?.let { viewModel.start(it, nowMillis) }
                            }) { Text("Start") }
                            OutlinedButton(onClick = { viewModel.skip(suggestion.task.id, nowMillis) }) { Text("Swap") }
                        }
                    }
                    pending.isEmpty() -> {
                        Text("Add a task to get a suggestion")
                    }
                    else -> Text("No other suggestion right now")
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("Later today", style = MaterialTheme.typography.titleLarge, modifier = Modifier.clickable(onClick = onOpenTasks))
        if (laterTasks.isEmpty()) {
            Text("No upcoming tasks", modifier = Modifier.padding(top = 8.dp))
        } else {
            LazyColumn(modifier = Modifier.weight(1f, fill = false).padding(top = 4.dp)) {
                items(laterTasks, key = { it.id }) { task ->
                    val time = task.plannedStartMinutes!!
                    Text(
                        "%02d:%02d  ·  %s  ·  %d min".format(time / 60, time % 60, task.title, task.durationMinutes),
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenTasks).padding(vertical = 8.dp)
                    )
                }
            }
        }

        TextButton(onClick = onOpenTasks, modifier = Modifier.padding(top = 8.dp)) { Text("Open task list") }

        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (chosenApps.isEmpty()) {
                Text(
                    "Long press to choose apps",
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(onClick = {}, onLongClick = { showHomeAppsPicker = true })
                        .padding(vertical = 14.dp)
                )
            } else {
                chosenApps.forEach { app ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .combinedClickable(
                                onClick = {
                                    context.packageManager.getLaunchIntentForPackage(app.packageName)?.let {
                                        context.startActivity(it)
                                    }
                                },
                                onLongClick = { showHomeAppsPicker = true }
                            )
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            bitmap = app.icon.asImageBitmap(),
                            contentDescription = app.label,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(app.label, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

    }

    if (showHomeAppsPicker) {
        HomeAppsPickerDialog(
            apps = allApps,
            selectedPackages = selectedPackages,
            limitReached = limitReached,
            onToggle = homeAppsViewModel::toggle,
            onDismiss = {
                showHomeAppsPicker = false
                homeAppsViewModel.clearLimitMessage()
            }
        )
    }
}

internal fun TaskEntity.toSuggestionCandidate() = SuggestionCandidate(
    id = id,
    title = title,
    plannedStartMinutes = plannedStartMinutes,
    durationMinutes = durationMinutes,
    effort = when (effort) {
        Effort.Light -> SuggestedEffort.Light
        Effort.Medium -> SuggestedEffort.Medium
        Effort.Deep -> SuggestedEffort.Deep
    }
)

private fun greeting(hour: Int) = when (hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..20 -> "Good evening"
    else -> "Good night"
}

private fun Duration.toHoursAndMinutes(): String {
    val hours = toHours()
    val minutes = toMinutes() % 60
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes} min"
}
