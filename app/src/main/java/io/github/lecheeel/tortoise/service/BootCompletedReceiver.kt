package io.github.lecheeel.tortoise.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Broadcast receiver that starts the monitoring service automatically
 * when the device boots up or is quickly rebooted.
 *
 * This receiver listens for:
 * - ACTION_BOOT_COMPLETED: Standard boot completion
 * - ACTION_QUICKBOOT_POWERON: Quick boot on some devices
 *
 * Note: Auto-start requires RECEIVE_BOOT_COMPLETED permission and
 * that the user has enabled accessibility service.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    /**
     * Called when the broadcast is received.
     * Starts the monitoring service if boot-related action is detected.
     *
     * @param context The context in which the receiver is running
     * @param intent The Intent being received
     */
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) {
            Log.w(TAG, "Received null context or intent")
            return
        }

        val action = intent.action
        Log.d(TAG, "Broadcast received: $action")

        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            ACTION_QUICKBOOT_POWERON -> {
                handleBootCompleted(context)
            }
            else -> {
                Log.d(TAG, "Ignoring unrelated action: $action")
            }
        }
    }

    /**
     * Handles boot completed event by starting the monitoring service.
     *
     * @param context Application context
     */
    private fun handleBootCompleted(context: Context) {
        Log.i(TAG, "Device boot detected - starting monitoring service")

        try {
            if (MonitorServiceCommands.startAutomatically(context.applicationContext)) {
                Log.i(TAG, "Monitoring service start requested successfully")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start monitoring service on boot", e)
        }
    }

    companion object {
        private const val TAG = "BootCompletedReceiver"

        /**
         * Quick boot action for some manufacturer-specific fast boot implementations.
         */
        private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
    }
}
