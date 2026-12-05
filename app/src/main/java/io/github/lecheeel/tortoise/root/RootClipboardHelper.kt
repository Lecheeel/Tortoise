package io.github.lecheeel.tortoise.root

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import androidx.core.content.getSystemService

/**
 * Helper class for copying text to system clipboard using root privileges.
 *
 * Provides both root-based clipboard access (for background operation)
 * and standard ClipboardManager fallback.
 */
class RootClipboardHelper(private val context: Context) {

    /**
     * Copies text to the system clipboard.
     *
     * First attempts to use root command for background clipboard access.
     * Falls back to ClipboardManager if root method fails.
     *
     * @param text The text to copy to clipboard
     * @return true if copy was successful (either method), false otherwise
     */
    fun copyToClipboard(text: String): Boolean {
        Log.d(TAG, "Attempting to copy text to clipboard (length: ${text.length})")

        // Try root method first
        if (copyViaRootCommand(text)) {
            Log.i(TAG, "Successfully copied to clipboard via root")
            return true
        }

        // Fallback to standard ClipboardManager
        Log.d(TAG, "Root clipboard failed, trying ClipboardManager")
        return copyViaClipboardManager(text)
    }

    /**
     * Copies text using root command.
     *
     * Uses the 'cmd clipboard' command available on Android 10+.
     *
     * @param text Text to copy
     * @return true if successful, false otherwise
     */
    private fun copyViaRootCommand(text: String): Boolean = try {
        val escapedText = escapeForShell(text)
        val command = "cmd clipboard set text 'Tortoise' '$escapedText'"

        Log.d(TAG, "Executing root clipboard command")
        val result = RootCommandExecutor.execute(command, COMMAND_TIMEOUT_SECONDS)

        when {
            result.timedOut -> {
                Log.w(TAG, "Root clipboard command timed out after $COMMAND_TIMEOUT_SECONDS seconds")
                false
            }
            !result.isSuccess -> {
                Log.w(TAG, "Root clipboard command failed (exit=${result.exitCode}). Output: ${result.output}")
                false
            }
            containsKnownFailureOutput(result.output) -> {
                Log.w(TAG, "Root clipboard command returned failure output despite exit code 0: ${result.output}")
                false
            }
            else -> {
                Log.d(TAG, "Root clipboard command executed successfully")
                true
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Exception during root clipboard operation", e)
        false
    }

    /**
     * Copies text using standard ClipboardManager.
     *
     * Note: This may fail when called from a background service.
     *
     * @param text Text to copy
     * @return true if successful, false otherwise
     */
    private fun copyViaClipboardManager(text: String): Boolean {
        return try {
            val clipboardManager = context.getSystemService<ClipboardManager>()
            if (clipboardManager == null) {
                Log.e(TAG, "ClipboardManager is null")
                return false
            }

            val clip = ClipData.newPlainText("Tortoise AI Result", text)
            clipboardManager.setPrimaryClip(clip)

            Log.i(TAG, "Successfully copied to clipboard via ClipboardManager")
            true

        } catch (e: Exception) {
            Log.e(TAG, "Failed to copy via ClipboardManager", e)
            false
        }
    }

    /**
     * Escapes text for safe use in shell commands.
     */
    private fun escapeForShell(text: String): String {
        return text.replace("'", "'\\''")
    }

    /**
     * Checks if command output contains known failure patterns that indicate
     * clipboard command failure even when exit code is 0.
     */
    private fun containsKnownFailureOutput(output: String): Boolean =
        KNOWN_FAILURE_PATTERNS.any { pattern -> output.contains(pattern, ignoreCase = true) }

    companion object {
        private const val TAG = "RootClipboardHelper"
        private const val COMMAND_TIMEOUT_SECONDS = 10L

        private val KNOWN_FAILURE_PATTERNS = listOf(
            "No shell command implementation.",
            "cmd: Can't find service",
            "cmd: Failure",
            "Permission denial",
            "Security exception"
        )
    }
}
