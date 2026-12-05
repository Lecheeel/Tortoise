package io.github.lecheeel.tortoise.service

import android.view.KeyEvent
import java.util.regex.Pattern

internal data class RootVolumeEvent(val keyCode: Int, val action: Action) {
    enum class Action { DOWN, UP }
}

/** Parses one human-readable line from `getevent -lt`. */
internal object RootVolumeEventParser {
    private val pattern = Pattern.compile("KEY_VOLUME(UP|DOWN)\\s+(DOWN|UP)")

    fun parse(line: String): RootVolumeEvent? {
        val match = pattern.matcher(line)
        if (!match.find()) return null
        val keyCode = when (match.group(1)) {
            "DOWN" -> KeyEvent.KEYCODE_VOLUME_DOWN
            "UP" -> KeyEvent.KEYCODE_VOLUME_UP
            else -> return null
        }
        val action = when (match.group(2)) {
            "DOWN" -> RootVolumeEvent.Action.DOWN
            "UP" -> RootVolumeEvent.Action.UP
            else -> return null
        }
        return RootVolumeEvent(keyCode, action)
    }
}
