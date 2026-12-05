package io.github.lecheeel.tortoise.debug

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import java.io.IOException

/** Started on demand by ADB, independently of the activity and the monitoring service. */
class DebugBridgeService : Service() {
    private var server: DebugHttpServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (server != null) return START_NOT_STICKY

        val title = "Tortoise Debug API"
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, title, NotificationManager.IMPORTANCE_LOW)
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setContentTitle(title)
            .setContentText("ADB debugging is active")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        try {
            server = DebugHttpServer(DebugRoutes(applicationContext)::handle)
        } catch (e: IOException) {
            Log.e(TAG, "Unable to open the debug socket", e)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        try {
            server?.close()
        } catch (e: IOException) {
            Log.w(TAG, "Unable to close the debug socket", e)
        }
        super.onDestroy()
    }

    private companion object {
        const val TAG = "TortoiseDebug"
        const val CHANNEL = "tortoise_debug_bridge"
        const val NOTIFICATION_ID = 19065
    }
}
