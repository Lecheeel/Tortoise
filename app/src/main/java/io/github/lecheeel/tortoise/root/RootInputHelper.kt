package io.github.lecheeel.tortoise.root

import android.util.Log
import io.github.lecheeel.tortoise.accessibility.VolumeKeyAccessibilityService

/**
 * Root-based text injection helper using accessibility service.
 *
 * This helper uses the accessibility service's ACTION_SET_TEXT to inject text
 * into the currently focused input field. This method provides:
 * - Full Unicode support
 * - Works on all Android versions that support accessibility services
 * - No root access required (only accessibility service permission)
 * - Reliable text injection for most input fields
 *
 * **Requirements**:
 * - Accessibility service must be enabled
 * - An input field must be focused
 *
 * **Thread Safety**: This class is thread-safe.
 */
class RootInputHelper {

    /**
     * Injects text using accessibility service's ACTION_SET_TEXT.
     *
     * This method attempts to inject the provided text into the currently
     * focused input field using the accessibility service.
     *
     * **Important Notes**:
     * - Requires accessibility service to be enabled
     * - Requires an input field to be focused
     * - Will fail if no input field is focused
     *
     * @param text The text to inject. Must not be blank.
     * @return `true` if text was successfully injected, `false` otherwise
     */
    fun injectTextAsInput(text: String): Boolean {
        if (text.isBlank()) {
            Log.w(TAG, "Cannot inject empty or blank text")
            return false
        }

        Log.d(TAG, "Initiating text injection via accessibility service (length=${text.length} chars)")

        return try {
            val success = VolumeKeyAccessibilityService.setTextToFocusedInput(text)
            if (success) {
                Log.i(TAG, "Text injection succeeded via accessibility service")
            } else {
                Log.w(TAG, "Text injection failed via accessibility service")
            }
            success
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected exception during text injection", e)
            false
        }
    }

    /**
     * Clears the currently focused input field using accessibility ACTION_SET_TEXT.
     */
    fun clearFocusedInput(): Boolean {
        Log.d(TAG, "Initiating focused input clear via accessibility service")

        return try {
            val success = VolumeKeyAccessibilityService.clearFocusedInput()
            if (success) {
                Log.i(TAG, "Focused input clear succeeded via accessibility service")
            } else {
                Log.w(TAG, "Focused input clear failed via accessibility service")
            }
            success
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected exception during focused input clear", e)
            false
        }
    }

    companion object {
        private const val TAG = "RootInputHelper"
    }
}
