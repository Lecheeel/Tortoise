package io.github.lecheeel.tortoise.service

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.lecheeel.tortoise.data.settings.VolumeShortcutAction
import io.github.lecheeel.tortoise.permission.PermissionSetup

/** Sends commands to the foreground service from app and Android entry points. */
internal object MonitorServiceCommands {
    private const val TAG = "VolumeKeyMonitorSvc"
    private const val PREFERENCES = "monitor_service"
    private const val KEY_PAUSED = "paused_by_user"

    const val ACTION_CAPTURE_SCREENSHOT = "io.github.lecheeel.tortoise.action.CAPTURE_SCREENSHOT"

    const val ACTION_REFILL_LATEST_ANSWER = "io.github.lecheeel.tortoise.action.REFILL_LATEST_ANSWER"

    const val ACTION_EXECUTE_VOLUME_SHORTCUT = "io.github.lecheeel.tortoise.action.EXECUTE_VOLUME_SHORTCUT"

    const val ACTION_STOP_SERVICE = "io.github.lecheeel.tortoise.action.STOP_SERVICE"

    const val ACTION_PROCESS_STRUCTURED_QUESTION = "io.github.lecheeel.tortoise.action.PROCESS_STRUCTURED_QUESTION"


    const val EXTRA_TRIGGER_SOURCE = "extra.TRIGGER_SOURCE"

    const val EXTRA_VOLUME_SHORTCUT_ACTION = "extra.VOLUME_SHORTCUT_ACTION"

    const val EXTRA_QUESTION_JSON = "extra.QUESTION_JSON"

    fun isPaused(context: Context): Boolean = preferences(context).getBoolean(KEY_PAUSED, false)

    fun startService(context: Context): Boolean {
        preferences(context).edit().remove(KEY_PAUSED).apply()
        val started = send(context)
        if (!started) {
            preferences(context).edit().putBoolean(KEY_PAUSED, true).apply()
        }
        return started
    }

    fun startAutomatically(context: Context) = send(context)

    fun requestCapture(context: Context, triggerSource: String) =
        send(context, ACTION_CAPTURE_SCREENSHOT) {
            putExtra(EXTRA_TRIGGER_SOURCE, triggerSource)
        }

    fun requestRefillLatestAnswer(context: Context) = send(context, ACTION_REFILL_LATEST_ANSWER)

    fun requestVolumeShortcutAction(context: Context, shortcutAction: String) =
        send(context, ACTION_EXECUTE_VOLUME_SHORTCUT) {
            putExtra(EXTRA_VOLUME_SHORTCUT_ACTION, VolumeShortcutAction.normalize(shortcutAction))
        }

    fun requestStructuredQuestion(context: Context, questionJson: String) =
        send(context, ACTION_PROCESS_STRUCTURED_QUESTION) {
            putExtra(EXTRA_QUESTION_JSON, questionJson)
        }

    fun stopService(context: Context): Boolean {
        preferences(context).edit().putBoolean(KEY_PAUSED, true).apply()
        return try {
            context.stopService(Intent(context, VolumeKeyMonitorService::class.java))
            Log.d(TAG, "Service stop requested")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop service", e)
            false
        }
    }

    private fun preferences(context: Context) = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    private fun send(
        context: Context,
        command: String? = null,
        resume: Boolean = false,
        addExtras: Intent.() -> Unit = {}
    ): Boolean {
        if (!PermissionSetup.isCompleted(context) || (!resume && isPaused(context))) return false
        return try {
            val intent = Intent(context, VolumeKeyMonitorService::class.java).apply {
                action = command
                addExtras()
            }
            ContextCompat.startForegroundService(context, intent)
            Log.d(TAG, "Service command sent: $command")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send service command: $command", e)
            false
        }
    }
}
