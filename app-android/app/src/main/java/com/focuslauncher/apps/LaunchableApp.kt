package com.focuslauncher.apps

import android.graphics.Bitmap

data class LaunchableApp(
    val label: String,
    val packageName: String,
    val icon: Bitmap
)
