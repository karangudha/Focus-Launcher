package com.focuslauncher.apps

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.focuslauncher.data.RestrictedAppEntity
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun RestrictedAppsScreen(
    onBack: () -> Unit,
    onOpenEditor: (String) -> Unit,
    viewModel: RestrictedAppsViewModel = hiltViewModel()
) {
    val restrictedApps by viewModel.restrictedApps.collectAsState()
    val availableApps by viewModel.availableApps.collectAsState()
    var showPicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            viewModel.refreshDay()
            delay(60_000)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onBack) { Text("Back") }
            Text("Restricted apps", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Button(onClick = { showPicker = true }) { Text("Add app") }
        }

        if (restrictedApps.isEmpty()) {
            Text("No restricted apps yet. Add one to start.", modifier = Modifier.padding(top = 24.dp))
        } else {
            LazyColumn(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(restrictedApps, key = { it.packageName }) { app ->
                    val launchable = availableApps.firstOrNull { it.packageName == app.packageName }
                    Column(
                        modifier = Modifier.fillMaxWidth().clickable { onOpenEditor(app.packageName) }.padding(vertical = 8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (launchable != null) {
                                Image(
                                    bitmap = launchable.icon.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                            Column {
                                Text(launchable?.label ?: app.packageName, style = MaterialTheme.typography.titleMedium)
                                Text(allowanceSummary(app), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        AddRestrictedAppDialog(
            apps = availableApps,
            restrictedPackages = restrictedApps.map { it.packageName }.toSet(),
            onSelect = { packageName -> showPicker = false; onOpenEditor(packageName) },
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
private fun AddRestrictedAppDialog(
    apps: List<LaunchableApp>,
    restrictedPackages: Set<String>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filteredApps = remember(apps, query) {
        val normalizedQuery = query.trim().lowercase(Locale.getDefault())
        apps.filter { it.label.lowercase(Locale.getDefault()).contains(normalizedQuery) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add restricted app") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search apps") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onSelect(app.packageName) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(app.icon.asImageBitmap(), contentDescription = null, modifier = Modifier.size(36.dp))
                            Text(app.label, modifier = Modifier.weight(1f))
                            if (app.packageName in restrictedPackages) Text("Edit", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun allowanceSummary(app: RestrictedAppEntity): String = when {
    app.pendingRemoval -> "Removal takes effect at midnight"
    app.pendingAllowanceMinutes != null -> "${app.allowanceMinutes} min free per day · ${app.pendingAllowanceMinutes} min at midnight"
    else -> "${app.allowanceMinutes} min free per day"
}
