package com.focuslauncher.limiter

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import com.focuslauncher.apps.RestrictedAppsRepository
import com.focuslauncher.data.LimiterPhase as StoredPhase
import com.focuslauncher.data.LimiterStateEntity
import com.focuslauncher.data.SettingsRepository
import com.focuslauncher.tasks.TaskRepository
import com.focuslauncher.tasks.toSuggestionCandidate
import com.focuslauncher.tasks.suggestion.TaskSuggestionEngine
import dagger.hilt.android.AndroidEntryPoint
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@AndroidEntryPoint
class ForegroundTrackingAccessibilityService : AccessibilityService() {
    @Inject lateinit var repository: RestrictedAppsRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var taskRepository: TaskRepository
    @Inject lateinit var tracker: ForegroundTracker

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private val eventMutex = Mutex()
    private lateinit var overlay: LimiterOverlayWindow
    private var maximumCooldownMinutes = LimiterSettings.DEFAULT_MAXIMUM_COOLDOWN_MINUTES
    private var foregroundPackage: String? = null
    private var currentOutput: LimiterOutput? = null
    private var pendingTicks = 0
    private var lastTick = 0L
    private var suggestionText: String? = null
    private var screenReceiverRegistered = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    scope.launch {
                        eventMutex.withLock {
                            if (currentOutput != null) {
                                reduce(LimiterEvent.AppLeftFront, forcePersist = true)
                                currentOutput = null
                                pendingTicks = 0
                            }
                            foregroundPackage = null
                            publish(null, null)
                        }
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    scope.launch {
                        eventMutex.withLock {
                            val active = safeRootPackageName()
                            if (!active.isNullOrBlank() && !isTransientPackage(active)) {
                                switchForeground(active)
                            }
                        }
                    }
                }
            }
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            val now = SystemClock.elapsedRealtime()
            if (currentOutput != null) {
                val elapsedTicks = ((now - lastTick) / TICK_INTERVAL_MILLIS).coerceIn(1, 60).toInt()
                lastTick = now
                scope.launch {
                    eventMutex.withLock { repeat(elapsedTicks) { reduce(LimiterEvent.TimeTick) } }
                }
            } else {
                lastTick = now
                scope.launch {
                    eventMutex.withLock {
                        if (currentOutput == null) {
                            val active = safeRootPackageName()
                            if (!active.isNullOrBlank() && !isTransientPackage(active) && active != foregroundPackage) {
                                switchForeground(active)
                            }
                        }
                    }
                }
            }
            handler.postDelayed(this, TICK_INTERVAL_MILLIS)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlay = LimiterOverlayWindow(this)
        tracker.update(ForegroundStatus(serviceConnected = true))
        scope.launch { maximumCooldownMinutes = settingsRepository.maximumCooldownMinutes() }
        lastTick = SystemClock.elapsedRealtime()

        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            registerReceiver(screenReceiver, filter)
            screenReceiverRegistered = true
        } catch (_: Exception) {
            // Receiver registration fallback
        }

        handler.postDelayed(ticker, TICK_INTERVAL_MILLIS)

        scope.launch {
            eventMutex.withLock {
                val active = safeRootPackageName()
                if (!active.isNullOrBlank() && !isTransientPackage(active)) {
                    switchForeground(active)
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (::overlay.isInitialized && overlay.isShowing()) return
        val packageName = event?.packageName?.toString()
        if (packageName.isNullOrBlank() || packageName == foregroundPackage) return
        if (isTransientPackage(packageName)) return
        scope.launch {
            eventMutex.withLock {
                if (::overlay.isInitialized && overlay.isShowing()) return@withLock
                if (isTransientPackage(packageName)) return@withLock
                switchForeground(packageName)
            }
        }
    }

    private fun isTransientPackage(packageName: String): Boolean {
        if (packageName == "com.android.systemui" ||
            packageName == "android" ||
            packageName.startsWith("com.android.permissioncontroller") ||
            packageName.startsWith("com.google.android.permissioncontroller")
        ) {
            return true
        }
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val imePackages = imm?.enabledInputMethodList?.map { it.packageName }.orEmpty()
        return packageName in imePackages
    }

    private fun safeRootPackageName(): String? = try {
        rootInActiveWindow?.packageName?.toString()
    } catch (_: Exception) {
        null
    }

    private suspend fun switchForeground(packageName: String?) {
        if (packageName.isNullOrBlank() || isTransientPackage(packageName)) return
        if (packageName == foregroundPackage && currentOutput != null) return

        if (currentOutput != null) {
            reduce(LimiterEvent.AppLeftFront, forcePersist = true)
            currentOutput = null
            pendingTicks = 0
        }
        foregroundPackage = packageName
        lastTick = SystemClock.elapsedRealtime()
        suggestionText = null

        val today = LocalDate.now()
        val detail = repository.detailForToday(packageName, today)
        val app = detail.app
        val storedState = detail.state
        if (app == null || storedState == null) {
            publish(packageName, null)
            return
        }
        val initial = LimiterOutput(
            state = storedState.toEngineState(appInForeground = true),
            allowance = LimiterAllowance(app.allowanceMinutes, app.pendingAllowanceMinutes),
            action = LimiterAction.None
        )
        val result = LimiterEngine.reduce(
            initial.state,
            initial.allowance,
            limiterSettings(),
            SystemLimiterClock,
            LimiterEvent.AppCameToFront
        )
        currentOutput = result
        repository.saveLimiterOutput(packageName, result)
        applyAction(result.action)
        publish(packageName, result)
    }

    private suspend fun reduce(event: LimiterEvent, forcePersist: Boolean = false) {
        var previous = currentOutput ?: return
        val packageName = foregroundPackage ?: return
        if (event == LimiterEvent.TimeTick && previous.state.day != LocalDate.now()) {
            val detail = repository.detailForToday(packageName, LocalDate.now())
            val app = detail.app
            val storedState = detail.state
            if (app == null || storedState == null) {
                currentOutput = null
                overlay.dismiss()
                publish(packageName, null)
                return
            }
            previous = LimiterOutput(
                storedState.toEngineState(appInForeground = true),
                LimiterAllowance(app.allowanceMinutes, app.pendingAllowanceMinutes),
                LimiterAction.None
            )
            currentOutput = previous
            pendingTicks = 0
        }
        val result = LimiterEngine.reduce(
            previous.state,
            previous.allowance,
            limiterSettings(),
            SystemLimiterClock,
            event
        )
        currentOutput = result
        pendingTicks = if (event == LimiterEvent.TimeTick) pendingTicks + 1 else 0
        val phaseChanged = result.state.phase != previous.state.phase
        val allowanceChanged = result.allowance != previous.allowance
        val actionChanged = result.action != previous.action
        val usageCheckpoint = pendingTicks >= PERSIST_AFTER_TICKS
        if (forcePersist || phaseChanged || allowanceChanged || actionChanged || usageCheckpoint) {
            repository.saveLimiterOutput(packageName, result)
            pendingTicks = 0
        }
        applyAction(result.action)
        publish(packageName, result)
    }

    private fun limiterSettings() = LimiterSettings(maximumCooldownMinutes)

    private suspend fun applyAction(action: LimiterAction) {
        when (action) {
            LimiterAction.None -> Unit
            LimiterAction.CloseOverlay -> overlay.dismiss()
            LimiterAction.ShowDurationPicker -> {
                val output = currentOutput ?: return
                val packageName = foregroundPackage ?: return
                val name = applicationName(packageName)
                val nextSessionCount = output.state.sessionCount + 1
                val p = LimiterEngine.randomExponent()
                val wait5 = LimiterEngine.calculateWaitSeconds(5, nextSessionCount, p)
                val wait15 = LimiterEngine.calculateWaitSeconds(15, nextSessionCount, p)
                overlay.show(
                    LimiterOverlayContent(
                        appName = name,
                        mode = LimiterOverlayContent.Mode.DurationPicker,
                        sessionCount = output.state.sessionCount,
                        maximumCooldownMinutes = maximumCooldownMinutes,
                        waitSeconds5Min = wait5,
                        waitSeconds15Min = wait15
                    ),
                    chooseDuration = { minutes ->
                        val chosenWaitSeconds = if (minutes == 5) wait5 else wait15
                        scope.launch {
                            eventMutex.withLock {
                                reduce(LimiterEvent.DurationChosen(minutes, chosenWaitSeconds), forcePersist = true)
                            }
                        }
                    },
                    neverMind = { scope.launch { eventMutex.withLock { neverMind() } } },
                    backToHome = { scope.launch { eventMutex.withLock { neverMind() } } }
                )
            }
            is LimiterAction.ShowCooldown -> {
                val output = currentOutput ?: return
                val packageName = foregroundPackage ?: return
                if (suggestionText == null) suggestionText = currentSuggestion()
                overlay.show(
                    LimiterOverlayContent(
                        appName = applicationName(packageName),
                        mode = LimiterOverlayContent.Mode.Cooldown,
                        cooldownEndsAt = action.endsAt,
                        sessionCount = output.state.sessionCount,
                        sessionMinutes = output.state.sessionMinutes,
                        suggestion = suggestionText
                    ),
                    chooseDuration = {},
                    neverMind = {},
                    backToHome = { scope.launch { eventMutex.withLock { goHome() } } }
                )
            }
        }
    }

    private suspend fun neverMind() {
        reduce(LimiterEvent.NeverMind, forcePersist = true)
        goHome()
    }

    private fun goHome() {
        overlay.dismiss()
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    private suspend fun currentSuggestion(): String? {
        val now = ZonedDateTime.now()
        val tasks = taskRepository.observeForDay(now.toLocalDate().toString()).first()
        val suggestion = TaskSuggestionEngine.suggest(
            tasks.filter { it.status == com.focuslauncher.data.TaskStatus.Pending }
                .map { it.toSuggestionCandidate() },
            now.hour,
            now.hour * 60 + now.minute
        )
        return suggestion?.task?.title
    }

    private fun applicationName(packageName: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
    } catch (_: Exception) {
        packageName
    }

    override fun onInterrupt() {
        scope.launch {
            eventMutex.withLock {
                if (!::overlay.isInitialized || !overlay.isShowing()) {
                    reduce(LimiterEvent.AppLeftFront, forcePersist = true)
                }
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        if (screenReceiverRegistered) {
            try {
                unregisterReceiver(screenReceiver)
                screenReceiverRegistered = false
            } catch (_: Exception) {
                // Ignore if already unregistered
            }
        }
        if (currentOutput != null) {
            scope.launch {
                eventMutex.withLock {
                    reduce(LimiterEvent.AppLeftFront, forcePersist = true)
                    currentOutput = null
                }
            }
        }
        if (::overlay.isInitialized) overlay.dismiss()
        tracker.update(ForegroundStatus())
        super.onDestroy()
    }

    private fun publish(packageName: String?, output: LimiterOutput?) {
        tracker.update(
            ForegroundStatus(
                serviceConnected = true,
                packageName = packageName,
                restricted = output != null,
                usedSecondsToday = output?.state?.usedSecondsToday
            )
        )
    }

    private fun LimiterStateEntity.toEngineState(appInForeground: Boolean) = LimiterState(
        day = LocalDate.parse(day),
        usedSecondsToday = usedSecondsToday,
        sessionCount = sessionCount,
        phase = when (phase) {
            StoredPhase.Free -> LimiterPhase.Free
            StoredPhase.InSession -> LimiterPhase.InSession
            StoredPhase.Cooldown -> LimiterPhase.Cooldown
        },
        sessionEndsAt = sessionEndsAt?.let(Instant::ofEpochMilli),
        sessionMinutes = sessionMinutes,
        cooldownEndsAt = cooldownEndsAt?.let(Instant::ofEpochMilli),
        appInForeground = appInForeground
    )

    private companion object {
        const val TICK_INTERVAL_MILLIS = 1_000L
        const val PERSIST_AFTER_TICKS = 10
    }
}
