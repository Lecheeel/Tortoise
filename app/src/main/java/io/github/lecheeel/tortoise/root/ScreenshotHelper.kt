package io.github.lecheeel.tortoise.root

import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import io.github.lecheeel.tortoise.data.screenshots.FileRepository
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Helper class for executing screenshot captures using root privileges.
 *
 * This class manages:
 * - Queuing screenshot capture requests
 * - Executing screencap commands via su (superuser)
 * - Handling command timeouts and failures
 * - Callback notifications for results
 *
 * All screenshot operations are performed on a background thread to avoid
 * blocking the UI or service threads.
 *
 * @property fileRepository Repository for file management
 */
class ScreenshotHelper(
    private val fileRepository: FileRepository
) {

    /**
     * Callback interface for screenshot capture events.
     * Allows external components to be notified of capture results.
     */
    interface ScreenshotCallback {
        /**
         * Called when a screenshot is successfully captured.
         *
         * @param file The screenshot file that was saved
         * @param triggerSource Description of what triggered the screenshot
         */
        fun onScreenshotSuccess(file: File, triggerSource: String)

        /**
         * Called when screenshot capture fails.
         *
         * @param error Description of the error that occurred
         */
        fun onScreenshotFailure(error: String)
    }

    /** Background thread for executing root commands */
    private val workerThread = HandlerThread("ScreenshotWorker").apply {
        start()
        Log.d(TAG, "Screenshot worker thread started")
    }

    /** Handler for posting tasks to worker thread */
    private val backgroundHandler = Handler(workerThread.looper)

    /** Handler for posting results to main thread */
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Counter for tracking total screenshots attempted */
    private val screenshotCounter = AtomicInteger(0)

    /** Flag to prevent concurrent screenshot operations */
    private val isCaptureInProgress = AtomicBoolean(false)

    /** Optional callback for screenshot events */
    private var callback: ScreenshotCallback? = null

    /**
     * Sets the callback for screenshot events.
     *
     * @param callback The callback to receive screenshot events
     */
    fun setCallback(callback: ScreenshotCallback) {
        this.callback = callback
        Log.d(TAG, "Screenshot callback set")
    }

    /**
     * Enqueues a screenshot capture request.
     * The actual capture is performed asynchronously on a background thread.
     *
     * @param triggerSource Description of what triggered this screenshot (e.g., "volume_key")
     */
    fun enqueueCapture(triggerSource: String = "unknown") {
        val captureId = screenshotCounter.incrementAndGet()
        Log.d(TAG, "Enqueuing screenshot capture #$captureId, source: $triggerSource")

        backgroundHandler.post {
            performCapture(captureId, triggerSource)
        }
    }

    /**
     * Performs the actual screenshot capture operation.
     * This method runs on the background thread.
     *
     * @param captureId Unique identifier for this capture
     * @param triggerSource Description of what triggered this screenshot
     */
    private fun performCapture(captureId: Int, triggerSource: String) {
        // Prevent concurrent captures to avoid race conditions
        // Use atomic compareAndSet for lock-free synchronization
        if (!isCaptureInProgress.compareAndSet(false, true)) {
            Log.w(TAG, "Screenshot capture #$captureId skipped: Another capture in progress")
            return
        }

        try {
            Log.d(TAG, "Starting screenshot capture #$captureId")
            val startTime = System.currentTimeMillis()

            val destinationFile = fileRepository.createScreenshotFile()
            val success = executeScreencapCommand(destinationFile)

            val duration = System.currentTimeMillis() - startTime
            Log.d(TAG, "Screenshot capture #$captureId completed in ${duration}ms, success: $success")

            if (success && destinationFile.exists() && destinationFile.length() > 0) {
                // Trigger media scanner to make file visible in gallery
                fileRepository.scanMediaFile(destinationFile)

                // Invoke callback
                callback?.onScreenshotSuccess(destinationFile, triggerSource)
            } else {
                // Clean up failed file
                if (destinationFile.exists()) {
                    destinationFile.delete()
                }

                // Log failure
                val errorMsg = when {
                    !success -> "Root command execution failed"
                    !destinationFile.exists() -> "Screenshot file was not created"
                    destinationFile.length() == 0L -> "Screenshot file is empty"
                    else -> "Unknown error"
                }

                Log.w(TAG, "Screenshot capture #$captureId failed: $errorMsg")

                // Invoke callback
                callback?.onScreenshotFailure(errorMsg)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception during screenshot capture #$captureId", e)
        } finally {
            isCaptureInProgress.set(false)
        }
    }

    /**
     * Executes the screencap command using root privileges.
     *
     * @param outputFile The file where the screenshot will be saved
     * @return true if command executed successfully, false otherwise
     */
    private fun executeScreencapCommand(outputFile: File): Boolean {
        val command = "screencap -p \"${outputFile.absolutePath}\""
        Log.d(TAG, "Executing root command: $command")
        return RootCommandExecutor.executeForSuccess(command, COMMAND_TIMEOUT_SECONDS)
    }

    /**
     * Cleans up resources when the helper is no longer needed.
     * Should be called when the service is destroyed.
     */
    fun cleanup() {
        Log.d(TAG, "Cleaning up screenshot helper")
        backgroundHandler.removeCallbacksAndMessages(null)
        workerThread.quitSafely()
    }

    /**
     * Returns statistics about screenshot operations.
     *
     * @return Map of statistics
     */
    fun getStatistics(): Map<String, Any> {
        return mapOf(
            "total_captures" to screenshotCounter.get(),
            "worker_thread_alive" to workerThread.isAlive,
            "capture_in_progress" to isCaptureInProgress.get()
        )
    }

    companion object {
        private const val TAG = "ScreenshotHelper"

        /** Timeout for screencap command execution in seconds */
        private const val COMMAND_TIMEOUT_SECONDS = 15L
    }
}
