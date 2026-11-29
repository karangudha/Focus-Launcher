package com.focuslauncher.limiter

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuslauncher.data.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SetupStatus(
    val defaultHome: Boolean,
    val overlayAllowed: Boolean,
    val accessibilityEnabled: Boolean,
    val batteryOptimizationIgnored: Boolean
) {
    val limiterReady: Boolean get() = overlayAllowed && accessibilityEnabled
}

fun readSetupStatus(context: Context): SetupStatus {
    val homeRoleManager = context.getSystemService(RoleManager::class.java)
    val defaultHome = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        homeRoleManager?.isRoleHeld(RoleManager.ROLE_HOME) == true
    } else false
    val accessibilityManager = context.getSystemService(AccessibilityManager::class.java)
    val accessibilityEnabled = accessibilityManager
        ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        ?.any {
            val service = it.resolveInfo.serviceInfo
            service.packageName == context.packageName &&
                service.name.endsWith("ForegroundTrackingAccessibilityService")
        } == true
    val powerManager = context.getSystemService(PowerManager::class.java)
    return SetupStatus(
        defaultHome = defaultHome,
        overlayAllowed = Settings.canDrawOverlays(context),
        accessibilityEnabled = accessibilityEnabled,
        batteryOptimizationIgnored = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
    )
}

@HiltViewModel
class LauncherStartupViewModel @Inject constructor(settings: SettingsRepository) : ViewModel() {
    private val _setupCompleted = MutableStateFlow<Boolean?>(null)
    val setupCompleted = _setupCompleted.asStateFlow()

    init {
        viewModelScope.launch { _setupCompleted.value = settings.isSetupCompleted() }
    }

}

@HiltViewModel
class LimiterSetupViewModel @Inject constructor(
    private val settings: SettingsRepository,
    tracker: ForegroundTracker
) : ViewModel() {
    val foregroundStatus = tracker.status
    fun complete(onComplete: () -> Unit) {
        viewModelScope.launch {
            settings.setSetupCompleted(true)
            onComplete()
        }
    }
}

@Composable
fun LimiterSetupScreen(onContinue: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewModel: LimiterSetupViewModel = hiltViewModel()
    val foregroundStatus by viewModel.foregroundStatus.collectAsState()
    var status by remember { mutableStateOf(readSetupStatus(context)) }
    val homeRoleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        status = readSetupStatus(context)
        if (!status.defaultHome) context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) status = readSetupStatus(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack) { Text("Back") }
        Text("Set up your limiter", style = MaterialTheme.typography.headlineMedium)
        Text("Complete these steps to let Focus Launcher enforce app limits. You can continue now and finish later.")
        SetupStep(
            title = "1. Set as default home app",
            reason = "This lets the Home button return to Focus Launcher.",
            complete = status.defaultHome,
            actionLabel = "Choose default home",
            onClick = {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && roleManager?.isRoleAvailable(RoleManager.ROLE_HOME) == true) {
                    homeRoleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME))
                } else {
                    context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                }
            }
        )
        SetupStep(
            title = "2. Display over other apps",
            reason = "The limiter needs this permission to show its blocking pop-over.",
            complete = status.overlayAllowed,
            actionLabel = "Allow overlays",
            onClick = {
                context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
            }
        )
        SetupStep(
            title = "3. Accessibility service",
            reason = when {
                !status.accessibilityEnabled -> "Android has turned off the service. Re-enable it in Accessibility settings."
                !foregroundStatus.serviceConnected -> "The service is enabled but has not connected yet. Reopen Accessibility settings and toggle it off, then on."
                else -> "Connected. The service checks only which app is open so it can apply your limits."
            },
            complete = status.accessibilityEnabled && foregroundStatus.serviceConnected,
            actionLabel = "Open accessibility settings",
            onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        )
        SetupStep(
            title = "4. Battery optimization",
            reason = "Allowing background operation helps keep the limiter running.",
            complete = status.batteryOptimizationIgnored,
            actionLabel = "Allow background operation",
            onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                        .setData(Uri.parse("package:${context.packageName}"))
                )
            }
        )
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = {
                if (status.limiterReady) LimiterKeepAliveService.start(context)
                viewModel.complete(onContinue)
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Continue to Home") }
    }
}

@Composable
private fun SetupStep(title: String, reason: String, complete: Boolean, actionLabel: String, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(if (complete) "Done" else "Needed", color = if (complete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(reason, modifier = Modifier.padding(top = 6.dp))
            if (!complete) TextButton(onClick = onClick, modifier = Modifier.padding(top = 4.dp)) { Text(actionLabel) }
        }
    }
}

@Composable
fun LimiterOffBanner(onOpenSetup: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewModel: LimiterSetupViewModel = hiltViewModel()
    val foregroundStatus by viewModel.foregroundStatus.collectAsState()
    var status by remember { mutableStateOf(readSetupStatus(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                status = readSetupStatus(context)
                if (status.limiterReady) LimiterKeepAliveService.start(context)
                else LimiterKeepAliveService.stop(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    if (!status.limiterReady || !foregroundStatus.serviceConnected) {
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp), onClick = onOpenSetup) {
            val message = if (status.accessibilityEnabled && !foregroundStatus.serviceConnected) {
                "Limiter is off: accessibility service is not connected"
            } else {
                "Limiter is off: finish setup"
            }
            Text(message, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.primary)
        }
    }
}
