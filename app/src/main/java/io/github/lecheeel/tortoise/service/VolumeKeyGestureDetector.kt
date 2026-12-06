package io.github.lecheeel.tortoise.service

/** Platform-independent volume-key press state used by the Root event reader. */
internal class VolumeKeyGestureDetector {
    private data class Press(val keyCode: Int, val downAtMs: Long, var longPressSent: Boolean = false)

    private var press: Press? = null

    fun isTracking(keyCode: Int): Boolean = press?.keyCode == keyCode

    fun onDown(keyCode: Int, nowMs: Long): Boolean {
        if (press != null) return false
        press = Press(keyCode, nowMs)
        return true
    }

    fun onLongPressTimeout(nowMs: Long, thresholdMs: Long): Int? {
        val current = press ?: return null
        if (current.longPressSent || nowMs - current.downAtMs < thresholdMs) return null
        current.longPressSent = true
        return current.keyCode
    }

    fun onUp(keyCode: Int): Int? {
        val current = press ?: return null
        if (current.keyCode != keyCode) return null
        press = null
        return keyCode.takeUnless { current.longPressSent }
    }

    fun reset() {
        press = null
    }
}
