package io.github.lecheeel.tortoise.service

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import androidx.core.app.ServiceCompat
import io.github.lecheeel.tortoise.data.settings.UserPreferencesRepository
import io.github.lecheeel.tortoise.data.settings.VolumeShortcutAction
import io.github.lecheeel.tortoise.data.settings.VolumeInputMode
import io.github.lecheeel.tortoise.permission.MonitorPermissionInitializer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

/** Keeps screenshot and answer shortcuts available while the app is in the background. */
class VolumeKeyMonitorService : Service() {

    private var monitorActions: MonitorActions? = null
    private var rootVolumeMonitor: RootVolumeKeyMonitor? = null
    private var inputPreferences: UserPreferencesRepository? = null
    private val xposedGestures = VolumeKeyGestureDetector()
    private val xposedKeyHandler = Handler(Looper.getMainLooper())
    private var xposedLongPress: Runnable? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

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
            inputPreferences = UserPreferencesRepository(this)
            serviceScope.launch {
                inputPreferences?.preferences?.map { it.volumeInputMode }?.distinctUntilChanged()?.collect(::configureVolumeInput)
            }
            val inputMode = inputPreferences?.preferences?.value?.volumeInputMode ?: VolumeInputMode.ROOT
            MonitorPermissionInitializer(applicationContext, inputMode).start()
            runningState.value = true
            instance = this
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
            MonitorServiceCommands.ACTION_PROCESS_STRUCTURED_QUESTION -> actions.processStructuredQuestion(
                intent.getStringExtra(MonitorServiceCommands.EXTRA_QUESTION_JSON).orEmpty()
            )
            MonitorServiceCommands.ACTION_STOP_SERVICE -> stopSelf()
        }

        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        runningState.value = false
        instance = null
        serviceScope.cancel()
        cancelXposedLongPress()
        xposedGestures.reset()
        rootVolumeMonitor?.stop()
        rootVolumeMonitor = null
        inputPreferences?.cleanup()
        inputPreferences = null
        releaseActions()
        Log.i(TAG, "Service destroyed")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun releaseActions() {
        val actions = monitorActions
        monitorActions = null
        actions?.cleanup()
    }

    private fun configureVolumeInput(mode: VolumeInputMode) {
        cancelXposedLongPress()
        xposedGestures.reset()
        val rootEnabled = mode == VolumeInputMode.ROOT || mode == VolumeInputMode.AUTO
        if (rootEnabled && rootVolumeMonitor == null) {
            val monitor = RootVolumeKeyMonitor(this) { action ->
                if (!MonitorServiceCommands.isPaused(this)) monitorActions?.executeVolumeShortcut(action)
            }
            if (monitor.start()) rootVolumeMonitor = monitor else monitor.stop()
        } else if (!rootEnabled) {
            rootVolumeMonitor?.stop()
            rootVolumeMonitor = null
        }
    }

    private fun handleXposedVolumeKey(keyCode: Int, action: Int, repeatCount: Int) {
        val preferences = inputPreferences?.preferences?.value ?: return
        if (preferences.volumeInputMode != VolumeInputMode.XPOSED || MonitorServiceCommands.isPaused(this)) return

        xposedReceivedEvents.incrementAndGet()
        lastXposedKeyCode = keyCode
        when (action) {
            KeyEvent.ACTION_DOWN -> {
                if (repeatCount > 0 || !xposedGestures.onDown(keyCode, SystemClock.uptimeMillis())) return
                cancelXposedLongPress()
                val thresholdMs = preferences.volumeLongPressThresholdMs
                xposedLongPress = Runnable {
                    xposedGestures.onLongPressTimeout(SystemClock.uptimeMillis(), thresholdMs)
                        ?.let { executeConfiguredShortcut(it, longPress = true) }
                }.also { xposedKeyHandler.postDelayed(it, thresholdMs) }
            }
            KeyEvent.ACTION_UP -> {
                if (!xposedGestures.isTracking(keyCode)) return
                cancelXposedLongPress()
                xposedGestures.onUp(keyCode)?.let { executeConfiguredShortcut(it, longPress = false) }
            }
            else -> {
                cancelXposedLongPress()
                xposedGestures.reset()
            }
        }
    }

    private fun executeConfiguredShortcut(keyCode: Int, longPress: Boolean) {
        val preferences = inputPreferences?.preferences?.value ?: return
        val action = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> if (longPress) preferences.volumeDownLongPressAction else preferences.volumeDownClickAction
            KeyEvent.KEYCODE_VOLUME_UP -> if (longPress) preferences.volumeUpLongPressAction else preferences.volumeUpClickAction
            else -> VolumeShortcutAction.NONE
        }
        Log.i(TAG, "Xposed volume gesture: key=$keyCode, longPress=$longPress, action=$action")
        monitorActions?.executeVolumeShortcut(VolumeShortcutAction.normalize(action))
    }

    private fun cancelXposedLongPress() {
        xposedLongPress?.let(xposedKeyHandler::removeCallbacks)
        xposedLongPress = null
    }

    companion object {
        private const val TAG = "VolumeKeyMonitorSvc"
        @Volatile private var instance: VolumeKeyMonitorService? = null
        private val runningState = MutableStateFlow(false)
        internal val isRunning = runningState.asStateFlow()
        private val xposedReceivedEvents = AtomicLong()
        @Volatile private var lastXposedKeyCode: Int = 0

        internal fun dispatchXposedKey(keyCode: Int, action: Int, repeatCount: Int): Boolean {
            val service = instance ?: return false
            return service.xposedKeyHandler.post { service.handleXposedVolumeKey(keyCode, action, repeatCount) }
        }

        internal fun debugXposedInputSnapshot() = XposedInputSnapshot(
            receivedEvents = xposedReceivedEvents.get(),
            lastKeyCode = lastXposedKeyCode
        )
    }
}

internal data class XposedInputSnapshot(val receivedEvents: Long, val lastKeyCode: Int)
