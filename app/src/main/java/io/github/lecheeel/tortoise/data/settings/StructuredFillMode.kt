package io.github.lecheeel.tortoise.data.settings

/** Selects the adapter used to fill structured answers in a supported host app. */
enum class StructuredFillMode {
    OFF,
    XPOSED;

    companion object {
        fun normalize(value: String?): StructuredFillMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: OFF
    }
}
