package io.github.lecheeel.tortoise.data.settings

/** Selects where global volume key events are observed. */
enum class VolumeInputMode {
    ROOT,
    AUTO,
    ACCESSIBILITY,
    XPOSED;

    companion object {
        fun normalize(value: String?): VolumeInputMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: ROOT
    }
}
