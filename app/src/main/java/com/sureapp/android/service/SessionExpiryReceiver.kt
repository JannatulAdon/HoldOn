package com.sureapp.android.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class SessionExpiryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_SESSION_EXPIRED) {
            ServiceBridge.onAlarmExpired()
        }
    }

    companion object {
        const val ACTION_SESSION_EXPIRED = "com.sureapp.android.ACTION_SESSION_EXPIRED"
    }
}
