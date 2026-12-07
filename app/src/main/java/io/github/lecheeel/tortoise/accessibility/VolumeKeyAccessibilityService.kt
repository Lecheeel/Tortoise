package io.github.lecheeel.tortoise.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.KeyguardManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import io.github.lecheeel.tortoise.data.settings.UserPreferencesRepository
import io.github.lecheeel.tortoise.data.settings.VolumeShortcutAction
import io.github.lecheeel.tortoise.service.MonitorServiceCommands
import io.github.lecheeel.tortoise.data.settings.VolumeInputMode
import io.github.lecheeel.tortoise.permission.PermissionSetup
import io.github.lecheeel.tortoise.service.RootVolumeKeyMonitor
import java.util.concurrent.atomic.AtomicLong
import kotlin.jvm.Volatile
import io.github.lecheeel.tortoise.service.VolumeKeyGestureDetector

/**
 * Accessibility service that monitors volume key shortcuts globally.
 *
 * This service:
 * Maps volume-key clicks and long presses to the user's configured shortcuts.
 */
class VolumeKeyAccessibilityService : AccessibilityService() {

    /** Handler for long-press detection. */
    private val keyHandler = Handler(Looper.getMainLooper())

    /** Pending long-press runnable for the current key press. */
    private var pendingLongPressRunnable: Runnable? = null
    private val gestures = VolumeKeyGestureDetector()

    /** Flag to track if service is properly initialized */
    private var isServiceReady = false

    /** Repository for shortcut preferences */
    private lateinit var userPreferencesRepository: UserPreferencesRepository

    /**
     * Called when the accessibility service is connected and ready to use.
     * Configures service behavior and starts the monitoring service.
     */
    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "Accessibility service connected")

        userPreferencesRepository = UserPreferencesRepository(this)
        setInstance(this)
        configureService()
        isServiceReady = true
        ensureMonitorServiceRunning()
    }

    /**
     * Configures the accessibility service with required permissions.
     * We need to filter key events and retrieve window content for text input.
     */
    private fun configureService() {
        val config = (serviceInfo ?: AccessibilityServiceInfo()).apply {
            // Minimal event types - we only care about key events
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED

            // Generic feedback type since we don't provide haptic/audio feedback
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC

            // Request permission to filter key events globally
            flags = flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS

            // Enable window content retrieval for text input
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS

            // Set minimal notification timeout
            notificationTimeout = 100L
        }

        serviceInfo = config
        Log.d(TAG, "Service configured with key event filtering and window content retrieval")
    }

    /**
     * Ensures the foreground monitoring service is running.
     * The accessibility service and foreground service work together.
     */
    private fun ensureMonitorServiceRunning() {
        try {
            if (MonitorServiceCommands.startAutomatically(this)) Log.d(TAG, "Monitor service start requested")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start monitor service", e)
        }
    }

    /**
     * Called when an accessibility event occurs.
     * We don't need to handle these events since we only care about key events.
     */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally empty - we only need key events
    }

    /**
     * Called when the service is interrupted.
     */
    override fun onInterrupt() {
        resetGesture()
    }

    /**
     * Called when a key event occurs anywhere in the system.
     * This is where we detect volume key shortcut presses.
     *
     * @param event The key event
     * @return true to consume the event, false to let it pass through
     */
    override fun onKeyEvent(event: KeyEvent?): Boolean {
        receivedKeyEvents.incrementAndGet()
        lastKeyEventAt = System.currentTimeMillis()
        if (event == null || !isServiceReady) {
            return super.onKeyEvent(event)
        }

        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
        ) {
            lastVolumeKeyCode = event.keyCode
            consumedVolumeKeyEvents.incrementAndGet()
            val inputMode = userPreferencesRepository.preferences.value.volumeInputMode
            if (!canFilter() || !userPreferencesRepository.preferences.value.hasVolumeShortcut(event.keyCode)) {
                resetGesture()
                return false
            }
            if ((inputMode == VolumeInputMode.ROOT || inputMode == VolumeInputMode.AUTO) &&
                RootVolumeKeyMonitor.running
            ) {
                resetGesture()
                return true
            }
            return when (event.action) {
                KeyEvent.ACTION_DOWN -> handleVolumeKeyDown(event)
                KeyEvent.ACTION_UP -> handleVolumeKeyUp(event)
                else -> true
            }
        }

        // Let other key events pass through
        return super.onKeyEvent(event)
    }

    /**
     * Handles a volume key down event and schedules long-press detection.
     *
     * @return true if the key is consumed
     */
    private fun handleVolumeKeyDown(event: KeyEvent): Boolean {
        if (event.repeatCount > 0) {
            return true
        }

        val thresholdMs = userPreferencesRepository.preferences.value.volumeLongPressThresholdMs
        if (!gestures.onDown(event.keyCode, SystemClock.uptimeMillis())) return true
        cancelPendingLongPress()
        val runnable = Runnable {
            if (canFilter()) gestures.onLongPressTimeout(SystemClock.uptimeMillis(), thresholdMs)
                ?.let { executeConfiguredVolumeAction(it, longPress = true) }
        }
        pendingLongPressRunnable = runnable
        keyHandler.postDelayed(runnable, thresholdMs)

        return true
    }

    /**
     * Handles a volume key up event and fires click action when no long press was handled.
     *
     * @return true if the key is consumed
     */
    private fun handleVolumeKeyUp(event: KeyEvent): Boolean {
        if (!gestures.isTracking(event.keyCode)) return false
        cancelPendingLongPress()
        gestures.onUp(event.keyCode)?.let { executeConfiguredVolumeAction(it, longPress = false) }
        return true
    }

    private fun executeConfiguredVolumeAction(keyCode: Int, longPress: Boolean) {
        val prefs = userPreferencesRepository.preferences.value
        val action = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (longPress) prefs.volumeDownLongPressAction else prefs.volumeDownClickAction
            }
            KeyEvent.KEYCODE_VOLUME_UP -> {
                if (longPress) prefs.volumeUpLongPressAction else prefs.volumeUpClickAction
            }
            else -> VolumeShortcutAction.NONE
        }

        val normalized = VolumeShortcutAction.normalize(action)
        Log.i(TAG, "Volume shortcut detected: key=$keyCode, longPress=$longPress, action=$normalized")

        if (MonitorServiceCommands.isPaused(this)) return
        MonitorServiceCommands.requestVolumeShortcutAction(this, normalized)
    }

    private fun cancelPendingLongPress() {
        pendingLongPressRunnable?.let { keyHandler.removeCallbacks(it) }
        pendingLongPressRunnable = null
    }

    private fun canFilter(): Boolean = isServiceReady &&
        PermissionSetup.isCompleted(this) &&
        !MonitorServiceCommands.isPaused(this) &&
        !getSystemService(KeyguardManager::class.java).isKeyguardLocked &&
        userPreferencesRepository.preferences.value.volumeInputMode != VolumeInputMode.XPOSED

    private fun resetGesture() {
        cancelPendingLongPress()
        gestures.reset()
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        isServiceReady = false
        resetGesture()
        if (instance === this) setInstance(null)
        return super.onUnbind(intent)
    }

    /**
     * Called when service is destroyed or disabled.
     */
    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "Accessibility service destroyed")
        isServiceReady = false
        cancelPendingLongPress()
        gestures.reset()
        if (::userPreferencesRepository.isInitialized) {
            userPreferencesRepository.cleanup()
        }
        if (instance === this) setInstance(null)
    }

    companion object {
        private const val TAG = "VolumeKeyA11yService"

        /**
         * Static reference to the accessibility service instance.
         * Used to access the service from other parts of the app.
         */
        @Volatile
        private var instance: VolumeKeyAccessibilityService? = null

        internal val isConnected: Boolean get() = instance != null

        private val receivedKeyEvents = AtomicLong()
        private val consumedVolumeKeyEvents = AtomicLong()
        @Volatile private var lastKeyEventAt: Long = 0L
        @Volatile private var lastVolumeKeyCode: Int? = null

        internal fun debugKeyEventSnapshot(): KeyEventSnapshot = KeyEventSnapshot(
            received = receivedKeyEvents.get(),
            volume = consumedVolumeKeyEvents.get(),
            lastEventAt = lastKeyEventAt,
            lastVolumeKeyCode = lastVolumeKeyCode,
            serviceConnected = instance != null
        )

        /**
         * Sets the service instance when connected.
         */
        private fun setInstance(service: VolumeKeyAccessibilityService?) {
            instance = service
        }

        /**
         * Injects text into the currently focused input field using ACTION_SET_TEXT.
         *
         * @param text The text to inject
         * @return true if text was successfully injected, false otherwise
         */
        fun setTextToFocusedInput(text: String): Boolean {
            return FocusedInputEditor.setText(instance, text, allowBlank = false)
        }

        fun clearFocusedInput(): Boolean {
            return FocusedInputEditor.setText(instance, "", allowBlank = true)
        }
    }
}

internal data class KeyEventSnapshot(
    val received: Long,
    val volume: Long,
    val lastEventAt: Long,
    val lastVolumeKeyCode: Int?,
    val serviceConnected: Boolean
)
