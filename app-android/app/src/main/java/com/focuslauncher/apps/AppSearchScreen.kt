package com.focuslauncher.apps

import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import java.util.Locale

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun AppSearchScreen(
    onRestrictApp: (String) -> Unit,
    viewModel: AppSearchViewModel = hiltViewModel(),
    homeAppsViewModel: HomeAppsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val apps by viewModel.apps.collectAsState()
    val homePackages by homeAppsViewModel.selectedPackages.collectAsState()
    val selectionLimitReached by homeAppsViewModel.limitReached.collectAsState()
    var query by remember { mutableStateOf("") }
    var menuPackage by remember { mutableStateOf<String?>(null) }
    val filteredApps = remember(apps, query) {
        val normalizedQuery = query.trim().lowercase(Locale.getDefault())
        apps.filter { it.label.lowercase(Locale.getDefault()).contains(normalizedQuery) }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp).focusRequester(focusRequester),
            label = { Text("Search apps") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
        )

        if (selectionLimitReached) {
            Text(
                "You can choose up to 4 apps for Home.",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        if (filteredApps.isEmpty()) {
            Text(
                text = if (apps.isEmpty()) "No launchable apps found" else "No apps match your search",
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 24.dp),
                style = MaterialTheme.typography.bodyLarge
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(filteredApps, key = { it.packageName }) { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    context.packageManager.getLaunchIntentForPackage(app.packageName)?.let {
                                        context.startActivity(it)
                                    }
                                },
                                onLongClick = { menuPackage = app.packageName }
                            )
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Image(
                            bitmap = app.icon.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(app.label, style = MaterialTheme.typography.bodyLarge)
                        DropdownMenu(
                            expanded = menuPackage == app.packageName,
                            onDismissRequest = { menuPackage = null }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (app.packageName in homePackages) "Remove from Home apps" else "Add to Home apps") },
                                onClick = { homeAppsViewModel.toggle(app.packageName); menuPackage = null }
                            )
                            DropdownMenuItem(
                                text = { Text("Restrict this app") },
                                onClick = { menuPackage = null; onRestrictApp(app.packageName) }
                            )
                        }
                    }
                }
            }
        }
    }
}
