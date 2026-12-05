package io.github.lecheeel.tortoise.service

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import io.github.lecheeel.tortoise.data.settings.VolumeShortcutAction
import io.github.lecheeel.tortoise.permission.MonitorPermissionInitializer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Keeps screenshot and answer shortcuts available while the app is in the background. */
class VolumeKeyMonitorService : Service() {

    private var monitorActions: MonitorActions? = null

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "Service created")

        try {
            val notifications = NotificationHelper(this)
            notifications.createNotificationChannels()
            val notification = notifications.buildForegroundServiceNotification()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    NotificationHelper.NOTIFICATION_ID_SERVICE,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(
                    NotificationHelper.NOTIFICATION_ID_SERVICE,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            }

            monitorActions = MonitorActions(this)
            MonitorPermissionInitializer(applicationContext).start()
            runningState.value = true
            Log.i(TAG, "Service initialized successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize service", e)
            releaseActions()
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val actions = monitorActions ?: return START_NOT_STICKY
        if (MonitorServiceCommands.isPaused(this)) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        when (intent?.action) {
            MonitorServiceCommands.ACTION_CAPTURE_SCREENSHOT -> actions.capture(
                intent.getStringExtra(MonitorServiceCommands.EXTRA_TRIGGER_SOURCE) ?: "unknown"
            )
            MonitorServiceCommands.ACTION_REFILL_LATEST_ANSWER -> actions.refillLatestAnswer()
            MonitorServiceCommands.ACTION_EXECUTE_VOLUME_SHORTCUT -> actions.executeVolumeShortcut(
                intent.getStringExtra(MonitorServiceCommands.EXTRA_VOLUME_SHORTCUT_ACTION)
                    ?: VolumeShortcutAction.NONE
            )
            MonitorServiceCommands.ACTION_STOP_SERVICE -> stopSelf()
        }

        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        runningState.value = false
        releaseActions()
        Log.i(TAG, "Service destroyed")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun releaseActions() {
        val actions = monitorActions
        monitorActions = null
        actions?.cleanup()
    }

    companion object {
        private const val TAG = "VolumeKeyMonitorSvc"
        private val runningState = MutableStateFlow(false)
        internal val isRunning = runningState.asStateFlow()
    }
}
