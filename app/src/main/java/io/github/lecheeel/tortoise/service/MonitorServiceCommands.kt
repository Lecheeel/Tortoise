package io.github.lecheeel.tortoise.service

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.lecheeel.tortoise.data.settings.VolumeShortcutAction

/** Sends commands to the foreground service from app and Android entry points. */
internal object MonitorServiceCommands {
    private const val TAG = "VolumeKeyMonitorSvc"

    const val ACTION_CAPTURE_SCREENSHOT = "io.github.lecheeel.tortoise.action.CAPTURE_SCREENSHOT"

    const val ACTION_REFILL_LATEST_ANSWER = "io.github.lecheeel.tortoise.action.REFILL_LATEST_ANSWER"

    const val ACTION_EXECUTE_VOLUME_SHORTCUT = "io.github.lecheeel.tortoise.action.EXECUTE_VOLUME_SHORTCUT"

    const val ACTION_STOP_SERVICE = "io.github.lecheeel.tortoise.action.STOP_SERVICE"

    const val EXTRA_TRIGGER_SOURCE = "extra.TRIGGER_SOURCE"

    const val EXTRA_VOLUME_SHORTCUT_ACTION = "extra.VOLUME_SHORTCUT_ACTION"

    fun startService(context: Context) = send(context)

    fun requestCapture(context: Context, triggerSource: String) =
        send(context, ACTION_CAPTURE_SCREENSHOT) {
            putExtra(EXTRA_TRIGGER_SOURCE, triggerSource)
        }

    fun requestRefillLatestAnswer(context: Context) = send(context, ACTION_REFILL_LATEST_ANSWER)

    fun requestVolumeShortcutAction(context: Context, shortcutAction: String) =
        send(context, ACTION_EXECUTE_VOLUME_SHORTCUT) {
            putExtra(EXTRA_VOLUME_SHORTCUT_ACTION, VolumeShortcutAction.normalize(shortcutAction))
        }

    fun stopService(context: Context) {
        try {
            context.stopService(Intent(context, VolumeKeyMonitorService::class.java))
            Log.d(TAG, "Service stop requested")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop service", e)
        }
    }

    private fun send(
        context: Context,
        command: String? = null,
        addExtras: Intent.() -> Unit = {}
    ) {
        try {
            val intent = Intent(context, VolumeKeyMonitorService::class.java).apply {
                action = command
                addExtras()
            }
            ContextCompat.startForegroundService(context, intent)
            Log.d(TAG, "Service command sent: $command")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send service command: $command", e)
        }
    }
}
