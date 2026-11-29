package com.focuslauncher.limiter

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay

data class LimiterOverlayContent(
    val appName: String,
    val mode: Mode,
    val cooldownEndsAt: Instant? = null,
    val sessionCount: Int = 0,
    val sessionMinutes: Int? = null,
    val suggestion: String? = null,
    val maximumCooldownMinutes: Int = LimiterSettings.DEFAULT_MAXIMUM_COOLDOWN_MINUTES,
    val waitSeconds5Min: Long = 0L,
    val waitSeconds15Min: Long = 0L
) {
    enum class Mode { DurationPicker, Cooldown }
}

@Composable
fun LimiterOverlay(
    content: LimiterOverlayContent,
    onChooseDuration: (Int) -> Unit,
    onBackToHome: () -> Unit
) {
    val cooldownEndsAt = content.cooldownEndsAt
    var remainingSeconds by remember(cooldownEndsAt) { mutableLongStateOf(0L) }
    LaunchedEffect(cooldownEndsAt) {
        while (cooldownEndsAt != null) {
            remainingSeconds = Duration.between(Instant.now(), cooldownEndsAt).seconds.coerceAtLeast(0)
            delay(1_000)
        }
    }
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.82f)).padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.Center) {
                if (content.mode == LimiterOverlayContent.Mode.DurationPicker) {
                    Text(content.appName, style = MaterialTheme.typography.titleMedium)
                    Text("Your free time for today is used.", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp))
                    Spacer(Modifier.height(20.dp))
                    val wait5 = if (content.waitSeconds5Min > 0L) content.waitSeconds5Min else LimiterEngine.calculateWaitSeconds(5, content.sessionCount + 1, 1.35)
                    val wait15 = if (content.waitSeconds15Min > 0L) content.waitSeconds15Min else LimiterEngine.calculateWaitSeconds(15, content.sessionCount + 1, 1.35)
                    Button(onClick = { onChooseDuration(5) }, modifier = Modifier.fillMaxWidth()) {
                        Text("5 minutes · then ${formatWaitTime(wait5)} wait")
                    }
                    Button(onClick = { onChooseDuration(15) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text("15 minutes · then ${formatWaitTime(wait15)} wait")
                    }
                    Button(onClick = onBackToHome, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text("Back to home")
                    }
                } else {
                    Text("${content.appName} is resting", style = MaterialTheme.typography.headlineSmall)
                    Text("%02d:%02d".format(remainingSeconds / 60, remainingSeconds % 60), style = MaterialTheme.typography.displayMedium, modifier = Modifier.padding(top = 12.dp))
                    Text(
                        "Your ${content.sessionMinutes ?: 5}-minute session starts when this timer ends.",
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    content.suggestion?.let {
                        Text("Do this now", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 18.dp))
                        Text(it)
                    }
                    Text("Session ${content.sessionCount} today", modifier = Modifier.padding(top = 14.dp))
                    Button(onClick = onBackToHome, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        Text("Back to home")
                    }
                }
            }
        }
    }
}

fun formatWaitTime(seconds: Long): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%dm %02ds".format(m, s)
}
