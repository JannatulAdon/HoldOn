package com.sureapp.android.service

import com.sureapp.android.data.ActiveSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-process bridge connecting [SureAccessibilityService], [SessionExpiryReceiver], and UI screens.
 */
object ServiceBridge {

    interface Host {
        fun triggerTestGate()
        fun startDebugShortSession(seconds: Int)
        fun endAndLockNow()
        fun onPaused()
        fun onAlarmExpired()
    }

    private val lock = Any()

    @Volatile
    private var host: Host? = null

    private val _isServiceConnected = MutableStateFlow(false)
    val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

    private val _activeSession = MutableStateFlow<ActiveSession?>(null)
    val activeSession: StateFlow<ActiveSession?> = _activeSession.asStateFlow()

    private val _remainingSeconds = MutableStateFlow(0)
    val remainingSeconds: StateFlow<Int> = _remainingSeconds.asStateFlow()

    fun attachHost(serviceHost: Host) {
        synchronized(lock) {
            host = serviceHost
            _isServiceConnected.value = true
        }
    }

    fun detachHost(serviceHost: Host) {
        synchronized(lock) {
            if (host === serviceHost) {
                host = null
                _isServiceConnected.value = false
                _activeSession.value = null
                _remainingSeconds.value = 0
            }
        }
    }

    fun updateSession(session: ActiveSession?, remainingSeconds: Int) {
        _activeSession.value = session
        _remainingSeconds.value = if (session == null) 0 else remainingSeconds.coerceAtLeast(0)
    }

    fun triggerTestGate(): Boolean {
        val currentHost = synchronized(lock) { host } ?: return false
        currentHost.triggerTestGate()
        return true
    }

    fun startDebugShortSession(seconds: Int): Boolean {
        val currentHost = synchronized(lock) { host } ?: return false
        currentHost.startDebugShortSession(seconds)
        return true
    }

    fun endAndLockNow(): Boolean {
        val currentHost = synchronized(lock) { host } ?: return false
        currentHost.endAndLockNow()
        return true
    }

    fun onPaused() {
        val currentHost = synchronized(lock) { host }
        currentHost?.onPaused()
    }

    fun onAlarmExpired() {
        val currentHost = synchronized(lock) { host }
        currentHost?.onAlarmExpired()
    }
}
