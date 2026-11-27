package com.sureapp.android.service

import android.accessibilityservice.AccessibilityService
import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.sureapp.android.BuildConfig
import com.sureapp.android.data.PurposeCategory
import com.sureapp.android.data.SureRepository
import com.sureapp.android.domain.FrictionMode
import com.sureapp.android.domain.GateUiState
import com.sureapp.android.domain.SessionSideEffect
import com.sureapp.android.domain.SessionState
import com.sureapp.android.domain.SessionStateMachine
import com.sureapp.android.domain.TransitionResult
import com.sureapp.android.ui.overlay.GateOverlayCallbacks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SureAccessibilityService : AccessibilityService(), ServiceBridge.Host {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val stateMachine = SessionStateMachine()

    private lateinit var repository: SureRepository
    private lateinit var overlayController: OverlayController
    private lateinit var notificationHelper: NotificationHelper
    private lateinit var alarmManager: AlarmManager
    private lateinit var audioManager: AudioManager
    private lateinit var powerManager: PowerManager
    private lateinit var keyguardManager: KeyguardManager

    private var currentState = SessionState()
    private var tickerJob: Job? = null
    private var unlockWatchJob: Job? = null
    private var callMonitorJob: Job? = null
    private var receiversRegistered = false
    private var isScreenInteractive = true
    private var awaitingUnlock = false
    private var lastLockActionElapsedMs = 0L
    private var sessionNotificationPosted = false
    private var modeListener: AudioManager.OnModeChangedListener? = null

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = true
                    handlePhoneUnlocked()
                }
                Intent.ACTION_SCREEN_ON -> {
                    isScreenInteractive = true
                    lastLockActionElapsedMs = 0L
                    if (!keyguardManager.isKeyguardLocked) {
                        handlePhoneUnlocked()
                    } else {
                        awaitingUnlock = true
                        startUnlockWatch()
                        syncTicker()
                    }
                }
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    awaitingUnlock = true
                    unlockWatchJob?.cancel()
                    unlockWatchJob = null
                    handleScreenOff()
                }
            }
        }
    }

    private val internalReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            when (intent?.action) {
                NotificationHelper.ACTION_END_AND_LOCK -> endAndLockNow()
                ACTION_DEBUG_SHORT_SESSION -> {
                    if (!BuildConfig.DEBUG) return
                    val secs = intent.getIntExtra(EXTRA_DURATION_SECONDS, 6)
                    startDebugShortSession(secs)
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        repository = SureRepository.getInstance(applicationContext)
        overlayController = OverlayController(this)
        notificationHelper = NotificationHelper(this)
        alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        isScreenInteractive = powerManager.isInteractive
        awaitingUnlock = !powerManager.isInteractive || keyguardManager.isKeyguardLocked

        notificationHelper.ensureChannel()
        registerReceivers()
        registerCallModeListener()
        ServiceBridge.attachHost(this)
        overlayController.warmUp(repository.categories.value)

        val persisted = repository.loadActiveSession()
        if (persisted != null) {
            val isScreenUnlocked = powerManager.isInteractive && !keyguardManager.isKeyguardLocked
            val restored = stateMachine.onRestorePersistedSession(
                persisted = persisted,
                nowElapsedMs = SystemClock.elapsedRealtime(),
                nowEpochMs = System.currentTimeMillis(),
                isScreenOn = isScreenUnlocked,
                isCallActive = isCallActive(),
                settings = repository.settings.value,
                categories = repository.categories.value,
            )
            applyTransition(restored)
        } else {
            notificationHelper.cancelSessionNotification()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.packageName?.toString() == packageName) return
        // Trigger unlock gate as soon as Keyguard lifts without waiting for ACTION_USER_PRESENT queue lag.
        if (awaitingUnlock &&
            isScreenInteractive &&
            powerManager.isInteractive &&
            !keyguardManager.isKeyguardLocked
        ) {
            handlePhoneUnlocked()
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (currentState.gateState is GateUiState.Hidden) {
            return false
        }
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                handleOverlayBack()
            }
            return true
        }
        return super.onKeyEvent(event)
    }

    override fun onInterrupt() {
        val result = stateMachine.onServiceInterrupted(currentState)
        applyTransition(result)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    override fun triggerTestGate() {
        serviceScope.launch {
            val result = stateMachine.onTestGateRequested(
                state = currentState,
                categories = repository.categories.value,
            )
            applyTransition(result)
        }
    }

    override fun startDebugShortSession(seconds: Int) {
        if (!BuildConfig.DEBUG) return
        serviceScope.launch {
            if (currentState.gateState !is GateUiState.Hidden) return@launch
            val safeSeconds = seconds.coerceIn(3, 60)
            val debugCategory = PurposeCategory(
                id = "debug_short",
                name = "Quick look",
                emoji = "⚡",
                defaultMinutes = 1,
                presetMinutes = listOf(1),
            )
            val result = stateMachine.onDebugShortSession(
                state = currentState,
                category = debugCategory,
                durationSeconds = safeSeconds,
                customReason = "Short session timer",
                nowElapsedMs = SystemClock.elapsedRealtime(),
                nowEpochMs = System.currentTimeMillis(),
            )
            applyTransition(result)
        }
    }

    override fun endAndLockNow() {
        serviceScope.launch {
            val result = stateMachine.onLockRequested(
                state = currentState,
                nowEpochMs = System.currentTimeMillis(),
                nowElapsedMs = SystemClock.elapsedRealtime(),
            )
            applyTransition(result)
        }
    }

    override fun onPaused() {
        serviceScope.launch {
            val result = stateMachine.onPaused(
                state = currentState,
                nowEpochMs = System.currentTimeMillis(),
                nowElapsedMs = SystemClock.elapsedRealtime(),
            )
            applyTransition(result)
        }
    }

    override fun onAlarmExpired() {
        serviceScope.launch {
            handleTimerExpired()
        }
    }

    private fun startUnlockWatch() {
        if (unlockWatchJob?.isActive == true) return
        unlockWatchJob = serviceScope.launch {
            while (isActive && awaitingUnlock && isScreenInteractive && powerManager.isInteractive) {
                if (!keyguardManager.isKeyguardLocked) {
                    handlePhoneUnlocked()
                    break
                }
                delay(50L)
            }
            unlockWatchJob = null
        }
    }

    private fun handlePhoneUnlocked() {
        val nowElapsed = SystemClock.elapsedRealtime()
        if (lastLockActionElapsedMs > 0L && nowElapsed - lastLockActionElapsedMs < LOCK_COOLDOWN_MS) {
            return
        }
        awaitingUnlock = false
        unlockWatchJob?.cancel()
        unlockWatchJob = null
        val result = stateMachine.onPhoneUnlocked(
            state = currentState,
            nowElapsedMs = nowElapsed,
            nowEpochMs = System.currentTimeMillis(),
            isCallActive = isCallActive(),
            settings = repository.settings.value,
            categories = repository.categories.value,
        )
        applyTransition(result)
    }

    private fun handleScreenOff() {
        val result = stateMachine.onScreenOff(
            state = currentState,
            nowElapsedMs = SystemClock.elapsedRealtime(),
            nowEpochMs = System.currentTimeMillis(),
        )
        applyTransition(result)
    }

    private fun handleCallStarted() {
        val result = stateMachine.onCallStarted(
            state = currentState,
            nowEpochMs = System.currentTimeMillis(),
            settings = repository.settings.value,
        )
        applyTransition(result)
    }

    private fun handleTimerExpired() {
        val isScreenInteractiveUnlocked = powerManager.isInteractive && !keyguardManager.isKeyguardLocked
        val result = stateMachine.onTimerExpired(
            state = currentState,
            isScreenOn = isScreenInteractiveUnlocked,
            nowElapsedMs = SystemClock.elapsedRealtime(),
            nowEpochMs = System.currentTimeMillis(),
            categories = repository.categories.value,
            isCallActive = isCallActive(),
            settings = repository.settings.value,
        )
        applyTransition(result)
    }

    private fun applyTransition(result: TransitionResult) {
        currentState = result.state
        val nowElapsed = SystemClock.elapsedRealtime()
        val active = currentState.activeSession
        repository.saveActiveSession(active)
        ServiceBridge.updateSession(active, active?.remainingSecondsAt(nowElapsed) ?: 0)

        when (val gate = currentState.gateState) {
            is GateUiState.Hidden -> overlayController.hide()
            else -> overlayController.show(
                gateState = gate,
                overlayCallbacks = buildOverlayCallbacks(),
                onBackIntercepted = ::handleOverlayBack,
            )
        }

        var shouldLock = false
        for (effect in result.sideEffects) {
            when (effect) {
                is SessionSideEffect.RecordSession -> repository.addHistoryRecord(effect.record)
                is SessionSideEffect.CancelExpiry -> cancelExpiryAlarm()
                is SessionSideEffect.ScheduleExpiry -> scheduleExpiryAlarm(effect.endElapsedMs)
                is SessionSideEffect.CancelNotification -> {
                    notificationHelper.cancelSessionNotification()
                    sessionNotificationPosted = false
                }
                is SessionSideEffect.UpdateNotification -> {
                    if (repository.settings.value.showCountdownNotification) {
                        notificationHelper.showOrUpdateSessionNotification(
                            session = effect.session,
                            remainingSeconds = effect.session.remainingSecondsAt(nowElapsed),
                        )
                        sessionNotificationPosted = true
                    }
                }
                is SessionSideEffect.LockScreen -> shouldLock = true
            }
        }

        syncTicker()
        syncLegacyCallMonitor()

        if (shouldLock) {
            overlayController.hide()
            lastLockActionElapsedMs = SystemClock.elapsedRealtime()
            val locked = performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ||
                performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            if (!locked) {
                lastLockActionElapsedMs = 0L
                val fallback = stateMachine.onLockFailed(currentState, repository.categories.value)
                applyTransition(fallback)
            }
        }
    }

    private fun buildOverlayCallbacks() = GateOverlayCallbacks(
        onCategoryAndDurationSelected = { category, durationSeconds, customReason ->
            val res = stateMachine.onCategoryAndDurationSelected(
                state = currentState,
                category = category,
                durationSeconds = durationSeconds,
                customReason = customReason,
                nowElapsedMs = SystemClock.elapsedRealtime(),
                nowEpochMs = System.currentTimeMillis(),
            )
            applyTransition(res)
        },
        onFrictionCompleted = { customReason ->
            val res = stateMachine.onFrictionCompleted(
                state = currentState,
                nowElapsedMs = SystemClock.elapsedRealtime(),
                nowEpochMs = System.currentTimeMillis(),
                customReason = customReason,
            )
            applyTransition(res)
        },
        onBackFromFriction = {
            handleOverlayBack()
        },
        onExtendSelected = { extraSeconds ->
            val res = stateMachine.onExtendSelected(
                state = currentState,
                extraSeconds = extraSeconds,
                nowElapsedMs = SystemClock.elapsedRealtime(),
                categories = repository.categories.value,
            )
            applyTransition(res)
        },
        onLockRequested = {
            val res = stateMachine.onLockRequested(
                state = currentState,
                nowEpochMs = System.currentTimeMillis(),
                nowElapsedMs = SystemClock.elapsedRealtime(),
            )
            applyTransition(res)
        },
    )

    private fun handleOverlayBack() {
        if (currentState.gateState is GateUiState.FrictionPrompt) {
            val res = stateMachine.onBackFromFriction(
                state = currentState,
                categories = repository.categories.value,
            )
            applyTransition(res)
        }
    }

    private fun syncTicker() {
        val active = currentState.activeSession
        val waitingOnExtension = currentState.gateState is GateUiState.TimeUpPrompt ||
            (currentState.gateState is GateUiState.FrictionPrompt &&
                (currentState.gateState as GateUiState.FrictionPrompt).mode == FrictionMode.EXTENSION)

        if (active == null || waitingOnExtension || !isScreenInteractive || !powerManager.isInteractive) {
            tickerJob?.cancel()
            tickerJob = null
            return
        }

        if (tickerJob?.isActive == true) return
        tickerJob = serviceScope.launch {
            while (isActive) {
                val session = currentState.activeSession ?: break
                if (!isScreenInteractive || !powerManager.isInteractive) break

                val nowElapsed = SystemClock.elapsedRealtime()
                val settings = repository.settings.value

                if (settings.ignoreDuringCalls && isCallActive() && currentState.gateState !is GateUiState.Hidden) {
                    handleCallStarted()
                }

                val remaining = session.remainingSecondsAt(nowElapsed)
                ServiceBridge.updateSession(session, remaining)

                if (sessionNotificationPosted && !settings.showCountdownNotification) {
                    notificationHelper.cancelSessionNotification()
                    sessionNotificationPosted = false
                }

                if (nowElapsed >= session.endElapsedMs) {
                    handleTimerExpired()
                    break
                }
                delay(1000L)
            }
            tickerJob = null
        }
    }

    private fun syncLegacyCallMonitor() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return
        val needsPolling = currentState.gateState !is GateUiState.Hidden &&
            repository.settings.value.ignoreDuringCalls
        if (!needsPolling) {
            callMonitorJob?.cancel()
            callMonitorJob = null
            return
        }
        if (callMonitorJob?.isActive == true) return
        callMonitorJob = serviceScope.launch {
            while (isActive && currentState.gateState !is GateUiState.Hidden) {
                if (repository.settings.value.ignoreDuringCalls && isCallActive()) {
                    handleCallStarted()
                    break
                }
                delay(1000L)
            }
            callMonitorJob = null
        }
    }

    private fun scheduleExpiryAlarm(endElapsedMs: Long) {
        val pendingIntent = expiryPendingIntent()
        alarmManager.cancel(pendingIntent)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (canExact) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    endElapsedMs,
                    pendingIntent,
                )
                return
            } catch (_: SecurityException) {
                // Fall back to inexact alarm if exact alarm permission was revoked.
            }
        }
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            endElapsedMs,
            pendingIntent,
        )
    }

    private fun cancelExpiryAlarm() {
        alarmManager.cancel(expiryPendingIntent())
    }

    private fun expiryPendingIntent(): PendingIntent {
        val intent = Intent(this, SessionExpiryReceiver::class.java).apply {
            action = SessionExpiryReceiver.ACTION_SESSION_EXPIRED
        }
        return PendingIntent.getBroadcast(
            this,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun isCallActive(): Boolean {
        val mode = audioManager.mode
        if (mode == AudioManager.MODE_RINGTONE ||
            mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && mode == AudioManager.MODE_CALL_SCREENING) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            (mode == AudioManager.MODE_CALL_REDIRECT || mode == AudioManager.MODE_COMMUNICATION_REDIRECT)
        ) {
            return true
        }
        return false
    }

    private fun registerReceivers() {
        if (receiversRegistered) return
        val systemFilter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(
            this,
            systemReceiver,
            systemFilter,
            ContextCompat.RECEIVER_EXPORTED,
        )

        val internalFilter = IntentFilter().apply {
            addAction(NotificationHelper.ACTION_END_AND_LOCK)
            if (BuildConfig.DEBUG) {
                addAction(ACTION_DEBUG_SHORT_SESSION)
            }
        }
        ContextCompat.registerReceiver(
            this,
            internalReceiver,
            internalFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiversRegistered = true
    }

    private fun registerCallModeListener() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && modeListener == null) {
            val listener = AudioManager.OnModeChangedListener {
                if (isCallActive()) {
                    serviceScope.launch { handleCallStarted() }
                }
            }
            modeListener = listener
            runCatching {
                audioManager.addOnModeChangedListener(mainExecutor, listener)
            }
        }
    }

    private fun cleanup() {
        ServiceBridge.detachHost(this)
        tickerJob?.cancel()
        tickerJob = null
        unlockWatchJob?.cancel()
        unlockWatchJob = null
        callMonitorJob?.cancel()
        callMonitorJob = null
        if (receiversRegistered) {
            runCatching { unregisterReceiver(systemReceiver) }
            runCatching { unregisterReceiver(internalReceiver) }
            receiversRegistered = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && ::audioManager.isInitialized) {
            modeListener?.let { listener ->
                runCatching { audioManager.removeOnModeChangedListener(listener) }
            }
            modeListener = null
        }
        if (::overlayController.isInitialized) {
            runCatching { overlayController.dispose() }
        }
        if (::notificationHelper.isInitialized) {
            runCatching { notificationHelper.cancelSessionNotification() }
        }
        if (::alarmManager.isInitialized) {
            runCatching { cancelExpiryAlarm() }
        }
        serviceScope.cancel()
    }

    companion object {
        const val ACTION_DEBUG_SHORT_SESSION = "com.sureapp.android.ACTION_DEBUG_SHORT_SESSION"
        const val EXTRA_DURATION_SECONDS = "duration_seconds"
        private const val ALARM_REQUEST_CODE = 2001
        private const val LOCK_COOLDOWN_MS = 600L
    }
}
