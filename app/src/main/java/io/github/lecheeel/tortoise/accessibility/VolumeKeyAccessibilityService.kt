package io.github.lecheeel.tortoise.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/** Exposes focused text editing. The component name preserves existing grants on upgrade. */
class VolumeKeyAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var instance: VolumeKeyAccessibilityService? = null

        internal val isConnected: Boolean get() = instance != null

        fun setTextToFocusedInput(text: String): Boolean =
            FocusedInputEditor.setText(instance, text, allowBlank = false)

        fun clearFocusedInput(): Boolean = FocusedInputEditor.setText(instance, "", allowBlank = true)
    }
}
