package io.github.lecheeel.tortoise.ai.qwen

internal object QwenModels {
    const val DEFAULT_VISION_MODEL = "qwen4-max"
    const val MODEL_36_FLASH = "qwen3.6-flash"
    const val MODEL_37_PLUS = "qwen3.7-plus"
    const val MODEL_37_MAX = "qwen3.7-max"

    val VISION_MODEL_OPTIONS = listOf(DEFAULT_VISION_MODEL, MODEL_36_FLASH, MODEL_37_PLUS)

    fun normalizeVisionModel(model: String): String = when (model) {
        "qwen3.5-flash", "qwen3-vl-flash" -> MODEL_36_FLASH
        "qwen3.5-plus", "qwen3-vl-plus", "qwen3.6-plus" -> MODEL_37_PLUS
        in VISION_MODEL_OPTIONS -> model
        else -> DEFAULT_VISION_MODEL
    }
}
