package com.sureapp.android.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sureapp.android.R
import com.sureapp.android.data.ActiveSession
import com.sureapp.android.ui.MainActivity

class NotificationHelper(private val context: Context) {

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private var channelCreated = false

    fun ensureChannel() {
        if (channelCreated) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "HoldOn Active Session",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Shows remaining time and quick End & Lock control during an active HoldOn session."
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        notificationManager.createNotificationChannel(channel)
        channelCreated = true
    }

    fun canPostNotifications(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun showOrUpdateSessionNotification(session: ActiveSession, remainingSeconds: Int) {
        if (!canPostNotifications()) return
        ensureChannel()

        val clamped = remainingSeconds.coerceAtLeast(0)
        val targetEndEpochMs = System.currentTimeMillis() + clamped * 1000L

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val endAndLockIntent = Intent(ACTION_END_AND_LOCK).apply {
            setPackage(context.packageName)
        }
        val endAndLockPendingIntent = PendingIntent.getBroadcast(
            context,
            REQ_END_AND_LOCK,
            endAndLockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val contentText = session.customReason?.takeIf { it.isNotBlank() } ?: "Active session"

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_holdon)
            .setContentTitle("HoldOn · ${session.categoryName}")
            .setContentText(contentText)
            .setWhen(targetEndEpochMs)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openAppPendingIntent)
            .addAction(0, "End & Lock", endAndLockPendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    fun cancelSessionNotification() {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
    }

    companion object {
        const val CHANNEL_ID = "sure_session"
        const val NOTIFICATION_ID = 1001
        const val ACTION_END_AND_LOCK = "com.sureapp.android.ACTION_END_AND_LOCK"
        private const val REQ_OPEN_APP = 101
        private const val REQ_END_AND_LOCK = 102
    }
}
