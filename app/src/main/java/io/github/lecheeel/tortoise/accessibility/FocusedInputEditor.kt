package io.github.lecheeel.tortoise.accessibility

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

internal object FocusedInputEditor {
    private const val TAG = "VolumeKeyA11yService"

    fun setText(service: AccessibilityService?, text: String, allowBlank: Boolean): Boolean {
        if (service == null) {
            Log.w(TAG, "Accessibility service instance not available")
            return false
        }

        if (!allowBlank && text.isBlank()) {
            Log.w(TAG, "Cannot inject empty or blank text")
            return false
        }

        Log.d(TAG, "Attempting to inject text via accessibility service (length=${text.length} chars)")

        return try {
            // Get root node from all windows
            val rootNodes = service.rootInActiveWindow ?: run {
                Log.w(TAG, "No root node available")
                return false
            }

            try {
                // Find the focused input node
                val focusedNode = findFocusedEditText(rootNodes) ?: run {
                    Log.w(TAG, "No focused input field found")
                    return false
                }

                try {
                    // Set text using ACTION_SET_TEXT
                    val arguments = Bundle().apply {
                        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
                    }

                    val success = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        focusedNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
                    } else {
                        false
                    }

                    if (success) {
                        Log.i(TAG, "Text successfully injected via accessibility service")
                    } else {
                        Log.w(TAG, "Failed to perform ACTION_SET_TEXT")
                    }

                    success
                } finally {
                    focusedNode.recycle()
                }
            } finally {
                rootNodes.recycle()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error injecting text via accessibility service", e)
            false
        }
    }

    /**
     * Recursively finds the focused EditText node.
     *
     * @param node The root node to search from
     * @return The focused EditText node, or null if not found
     * Note: The caller is responsible for recycling the returned node.
     */
    private fun findFocusedEditText(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null

        try {
            // Check if this node is focused and is an EditText
            if (node.isFocused) {
                val className = node.className?.toString() ?: ""
                if (className.contains("EditText", ignoreCase = true) ||
                    className.contains("TextView", ignoreCase = true)) {
                    // Return the node (caller will recycle it)
                    return node
                }
            }

            // Recursively search children
            for (i in 0 until node.childCount) {
                val child = node.getChild(i)
                val result = findFocusedEditText(child)
                if (result != null) {
                    // Found the node, don't recycle child here (it might be the result)
                    // Only recycle if result is different from child
                    if (result != child) {
                        child?.recycle()
                    }
                    return result
                }
                // No result found, safe to recycle child
                child?.recycle()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error searching for focused EditText", e)
        }

        return null
    }
}
