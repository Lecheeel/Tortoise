package io.github.lecheeel.tortoise.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.ui.MainActivity

/**
 * Helper class for managing foreground service notifications.
 *
 * This class handles:
 * - Notification channel creation
 * - Foreground service notifications
 *
 * @property context Application or service context
 */
class NotificationHelper(private val context: Context) {

    /**
     * Creates notification channel required for the foreground service.
     * Must be called before posting any notifications on Android O+.
     */
    fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Log.d(TAG, "Notification channels not required for API < 26")
            return
        }

        val notificationManager = context.getSystemService<NotificationManager>()
        if (notificationManager == null) {
            Log.e(TAG, "NotificationManager is null, cannot create channels")
            return
        }

        // Channel for foreground service monitoring
        val monitorChannel = NotificationChannel(
            CHANNEL_ID_MONITOR,
            context.getString(R.string.notification_channel_monitor_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notification_channel_monitor_description)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
        }

        notificationManager.createNotificationChannel(monitorChannel)

        Log.d(TAG, "Notification channel created successfully")
    }

    /**
     * Builds the persistent notification for the foreground service.
     * This notification is required to keep the service running in the background.
     *
     * @return Notification object for foreground service
     */
    fun buildForegroundServiceNotification(): Notification {
        val pendingIntent = createMainActivityPendingIntent()

        return NotificationCompat.Builder(context, CHANNEL_ID_MONITOR)
            .setContentTitle(context.getString(R.string.notification_monitor_title))
            .setContentText(context.getString(R.string.notification_monitor_text))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setShowWhen(false)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /**
     * Creates a PendingIntent that opens the main activity.
     *
     * @return PendingIntent for MainActivity
     */
    private fun createMainActivityPendingIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        return PendingIntent.getActivity(context, 0, intent, flags)
    }

    companion object {
        private const val TAG = "NotificationHelper"

        /** Channel ID for foreground service monitoring */
        const val CHANNEL_ID_MONITOR = "volume_key_monitor_channel"

        /** Notification ID for foreground service */
        const val NOTIFICATION_ID_SERVICE = 1001
    }
}
