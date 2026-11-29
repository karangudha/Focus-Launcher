package com.focuslauncher.limiter

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.focuslauncher.ui.theme.FocusLauncherTheme

class LimiterOverlayWindow(private val context: Context) : SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)

    init {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val content = mutableStateOf<LimiterOverlayContent?>(null)
    private var onChooseDuration: (Int) -> Unit = {}
    private var onNeverMind: () -> Unit = {}
    private var onBackToHome: () -> Unit = {}
    private var view: ComposeView? = null
    private var backCallback: OnBackInvokedCallback? = null
    private var backDispatcher: OnBackInvokedDispatcher? = null

    fun canDraw(): Boolean = Settings.canDrawOverlays(context)
    fun isShowing(): Boolean = view != null

    fun show(
        overlayContent: LimiterOverlayContent,
        chooseDuration: (Int) -> Unit,
        neverMind: () -> Unit,
        backToHome: () -> Unit
    ): Boolean {
        if (!canDraw()) {
            dismiss()
            return false
        }
        content.value = overlayContent
        onChooseDuration = chooseDuration
        onNeverMind = neverMind
        onBackToHome = backToHome
        if (view != null) return true

        val composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(this@LimiterOverlayWindow)
            setViewTreeSavedStateRegistryOwner(this@LimiterOverlayWindow)
            setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    if (content.value?.mode == LimiterOverlayContent.Mode.DurationPicker) onNeverMind()
                    else onBackToHome()
                    true
                } else {
                    false
                }
            }
            isFocusable = true
            isFocusableInTouchMode = true
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                FocusLauncherTheme {
                    content.value?.let { current ->
                        LimiterOverlay(
                            content = current,
                            onChooseDuration = { onChooseDuration(it) },
                            onBackToHome = { onBackToHome() }
                        )
                    }
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_DIM_BEHIND,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            dimAmount = 0.8f
        }
        return try {
            lifecycleRegistry.currentState = Lifecycle.State.RESUMED
            windowManager.addView(composeView, params)
            view = composeView
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                composeView.findOnBackInvokedDispatcher()?.let { dispatcher ->
                    val callback = OnBackInvokedCallback {
                        if (content.value?.mode == LimiterOverlayContent.Mode.DurationPicker) onNeverMind()
                        else onBackToHome()
                    }
                    dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
                    backDispatcher = dispatcher
                    backCallback = callback
                }
            }
            true
        } catch (_: SecurityException) {
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
            content.value = null
            false
        }
    }

    fun dismiss() {
        val current = view ?: return
        view = null
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        content.value = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val callback = backCallback
            if (callback != null) backDispatcher?.unregisterOnBackInvokedCallback(callback)
            backCallback = null
            backDispatcher = null
        }
        try {
            windowManager.removeViewImmediate(current)
        } catch (_: IllegalArgumentException) {
            // The system can remove an application overlay when its permission is revoked.
        }
    }
}
