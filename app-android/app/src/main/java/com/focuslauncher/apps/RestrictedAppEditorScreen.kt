package com.focuslauncher.apps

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.launch

private val AllowancePresets = listOf(0, 15, 30, 45, 60)

@Composable
fun RestrictedAppEditorScreen(
    packageName: String,
    onBack: () -> Unit,
    viewModel: RestrictedAppsViewModel = hiltViewModel()
) {
    val detail by viewModel.editorDetail.collectAsState()
    val delayEnabled by viewModel.looseningDelayEnabled.collectAsState()
    val scope = rememberCoroutineScope()
    var allowanceText by remember(packageName) { mutableStateOf("30") }
    var initialized by remember(packageName) { mutableStateOf(false) }
    var removalScheduled by remember(packageName) { mutableStateOf(false) }
    val app = viewModel.appFor(packageName)

    LaunchedEffect(packageName) {
        initialized = false
        viewModel.loadEditor(packageName)
    }

    LaunchedEffect(detail?.app?.packageName, detail?.state?.day) {
        if (detail != null && !initialized) {
            allowanceText = (detail?.app?.pendingAllowanceMinutes ?: detail?.app?.allowanceMinutes ?: 30).toString()
            initialized = true
        }
    }

    val selectedAllowance = allowanceText.toIntOrNull()
    val validAllowance = selectedAllowance != null && selectedAllowance in 0..180
    val activeAllowance = detail?.app?.allowanceMinutes ?: 30
    val usedMinutes = (detail?.state?.usedSecondsToday ?: 0L) / 60
    val isPendingRemoval = detail?.app?.pendingRemoval == true
    val increaseIsDelayed = delayEnabled && selectedAllowance != null && selectedAllowance > activeAllowance

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TextButton(onClick = onBack) { Text("Back") }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (app != null) Image(app.icon.asImageBitmap(), contentDescription = null, modifier = Modifier.size(48.dp))
            Text(app?.label ?: packageName, style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(Modifier.height(24.dp))

        Text("Free daily allowance", style = MaterialTheme.typography.titleLarge)
        Text("Choose a preset or enter 0–180 minutes.", modifier = Modifier.padding(top = 4.dp))
        AllowancePresets.chunked(3).forEach { rowPresets ->
            Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowPresets.forEach { preset ->
                    val selected = selectedAllowance == preset
                    if (selected) {
                        Button(onClick = { allowanceText = preset.toString() }, modifier = Modifier.weight(1f)) {
                            Text("$preset min")
                        }
                    } else {
                        OutlinedButton(onClick = { allowanceText = preset.toString() }, modifier = Modifier.weight(1f)) {
                            Text("$preset min")
                        }
                    }
                }
                repeat(3 - rowPresets.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        OutlinedTextField(
            value = allowanceText,
            onValueChange = { allowanceText = it.filter { character -> character.isDigit() } },
            label = { Text("Allowance in minutes") },
            isError = allowanceText.isNotEmpty() && !validAllowance,
            supportingText = {
                if (!validAllowance) Text("Enter a whole number from 0 to 180")
                else if (allowanceText.toIntOrNull()?.let { it !in AllowancePresets } == true) Text("Custom allowance")
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )

        Text("Used today: $usedMinutes of $activeAllowance min", modifier = Modifier.padding(top = 12.dp))
        if (isPendingRemoval || removalScheduled) {
            Text("Restriction removal is scheduled for local midnight.", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
        } else if (detail?.app?.pendingAllowanceMinutes != null) {
            Text(
                "${detail?.app?.pendingAllowanceMinutes} min will take effect at local midnight.",
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        if (increaseIsDelayed && detail?.app?.pendingAllowanceMinutes != selectedAllowance) {
            Text(
                "This increase will take effect at local midnight. Your current allowance remains $activeAllowance min until then.",
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Spacer(Modifier.height(20.dp))
        Button(
            enabled = validAllowance && detail != null,
            onClick = {
                scope.launch {
                    viewModel.saveAllowance(packageName, selectedAllowance!!)
                    onBack()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save") }
        if (detail?.app != null) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        viewModel.removeRestriction(packageName)
                        if (delayEnabled) removalScheduled = true else onBack()
                    }
                },
                enabled = !removalScheduled,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) { Text(if (removalScheduled) "Removal scheduled" else "Remove restriction") }
        }
    }
}
