package io.github.lecheeel.tortoise.service

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import io.github.lecheeel.tortoise.data.settings.UserPreferencesRepository
import io.github.lecheeel.tortoise.data.settings.VolumeShortcutAction
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.atomic.AtomicBoolean

/** Reads Linux input events through a Root-owned getevent process. */
internal class RootVolumeKeyMonitor(
    context: Context,
    private val onAction: (String) -> Unit
) {
    private val preferences = UserPreferencesRepository(context.applicationContext)
    private val handler = Handler(Looper.getMainLooper())
    private val stopping = AtomicBoolean(false)
    private val gestures = VolumeKeyGestureDetector()
    private var process: Process? = null
    private var longPress: Runnable? = null

    fun start(): Boolean {
        if (process != null) return true
        return try {
            stopping.set(false)
            val startedProcess = ProcessBuilder("su", "-c", "exec getevent -lt")
                .redirectErrorStream(true)
                .start()
            process = startedProcess
            running = true
            Thread({ readEvents(startedProcess) }, "tortoise-root-volume").apply {
                isDaemon = true
                start()
            }
            Log.i(TAG, "Root volume listener started")
            true
        } catch (error: Exception) {
            Log.e(TAG, "Root volume listener failed to start", error)
            running = false
            process = null
            false
        }
    }

    fun stop() {
        stopping.set(true)
        cancelLongPress()
        gestures.reset()
        process?.destroy()
        process = null
        running = false
        preferences.cleanup()
        Log.i(TAG, "Root volume listener stopped")
    }

    private fun readEvents(current: Process) {
        try {
            BufferedReader(InputStreamReader(current.inputStream)).useLines { lines ->
                lines.forEach { line ->
                    if (!stopping.get()) {
                        RootVolumeEventParser.parse(line)?.let { event ->
                            handler.post { handle(event) }
                        }
                    }
                }
            }
        } catch (error: Exception) {
            if (!stopping.get()) Log.e(TAG, "Root volume listener stopped unexpectedly", error)
        } finally {
            if (!stopping.get()) {
                running = false
                process = null
                handler.post {
                    cancelLongPress()
                    gestures.reset()
                }
            }
        }
    }

    private fun handle(event: RootVolumeEvent) {
        if (stopping.get()) return
        when (event.action) {
            RootVolumeEvent.Action.DOWN -> {
                if (!gestures.onDown(event.keyCode, SystemClock.uptimeMillis())) return
                cancelLongPress()
                val timeoutMs = preferences.preferences.value.volumeLongPressThresholdMs
                longPress = Runnable {
                    gestures.onLongPressTimeout(SystemClock.uptimeMillis(), timeoutMs)?.let { keyCode ->
                        dispatch(keyCode, long = true)
                    }
                }.also { handler.postDelayed(it, timeoutMs) }
            }

            RootVolumeEvent.Action.UP -> {
                cancelLongPress()
                gestures.onUp(event.keyCode)?.let { keyCode -> dispatch(keyCode, long = false) }
            }
        }
    }

    private fun dispatch(keyCode: Int, long: Boolean) {
        val prefs = preferences.preferences.value
        val configured = when (keyCode) {
            android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> if (long) prefs.volumeDownLongPressAction else prefs.volumeDownClickAction
            android.view.KeyEvent.KEYCODE_VOLUME_UP -> if (long) prefs.volumeUpLongPressAction else prefs.volumeUpClickAction
            else -> VolumeShortcutAction.NONE
        }
        val action = VolumeShortcutAction.normalize(configured)
        lastAction = action
        Log.i(TAG, "Root volume gesture: key=$keyCode, longPress=$long, action=$action")
        runCatching { onAction(action) }
            .onFailure { Log.e(TAG, "Failed to execute Root volume shortcut: $action", it) }
    }

    private fun cancelLongPress() {
        longPress?.let(handler::removeCallbacks)
        longPress = null
    }

    companion object {
        private const val TAG = "TortoiseRootVolume"

        @Volatile
        var running: Boolean = false
            private set

        @Volatile
        var lastAction: String = VolumeShortcutAction.NONE
            private set
    }
}
