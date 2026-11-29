package com.focuslauncher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val FocusColors = darkColorScheme(
    primary = Color(0xFF9CC9A7),
    onPrimary = Color(0xFF12351D),
    background = Color(0xFF101311),
    surface = Color(0xFF191E1A),
    onBackground = Color(0xFFE4E8E3),
    onSurface = Color(0xFFE4E8E3)
)

@Composable
fun FocusLauncherTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = FocusColors, content = content)
}
