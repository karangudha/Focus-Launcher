package com.focuslauncher.limiter

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

@HiltViewModel
class LimiterDebugViewModel @Inject constructor(tracker: ForegroundTracker) : ViewModel() {
    val status: StateFlow<ForegroundStatus> = tracker.status
}

@Composable
fun LimiterDebugScreen(
    onBack: () -> Unit,
    viewModel: LimiterDebugViewModel = hiltViewModel()
) {
    val status by viewModel.status.collectAsState()
    val context = LocalContext.current
    val overlayAllowed = Settings.canDrawOverlays(context)
    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.Top
    ) {
        TextButton(onClick = onBack) { Text("Back") }
        Text("Limiter debug", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(20.dp))
        Text("Accessibility service: ${if (status.serviceConnected) "Connected" else "Not connected"}")
        Text("Display over other apps: ${if (overlayAllowed) "Allowed" else "Not allowed"}", modifier = Modifier.padding(top = 8.dp))
        Text("Foreground package: ${status.packageName ?: "None detected"}", modifier = Modifier.padding(top = 8.dp))
        Text("Restricted: ${if (status.restricted) "Yes" else "No"}", modifier = Modifier.padding(top = 8.dp))
        Text(
            "Used today: ${status.usedSecondsToday?.let { "$it seconds (${it / 60} min)" } ?: "—"}",
            modifier = Modifier.padding(top = 8.dp)
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Open accessibility settings") }
        Button(
            onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                )
            },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) { Text("Allow display over other apps") }
    }
}
