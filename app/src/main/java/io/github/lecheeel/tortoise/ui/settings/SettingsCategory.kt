package io.github.lecheeel.tortoise.ui.settings

import androidx.annotation.StringRes
import io.github.lecheeel.tortoise.R

enum class SettingsCategory(
    val key: String,
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int
) {
    OUTPUT(
        key = "output",
        titleRes = R.string.settings_category_output_title,
        descriptionRes = R.string.settings_category_output_desc
    ),
    VOLUME_SHORTCUTS(
        key = "volume_shortcuts",
        titleRes = R.string.settings_category_volume_title,
        descriptionRes = R.string.settings_category_volume_desc
    ),
    VIBRATION(
        key = "vibration",
        titleRes = R.string.settings_category_vibration_title,
        descriptionRes = R.string.settings_category_vibration_desc
    ),
    AI_MODEL(
        key = "ai_model",
        titleRes = R.string.settings_category_ai_model_title,
        descriptionRes = R.string.settings_category_ai_model_desc
    ),
    KNOWLEDGE_BASE(
        key = "knowledge_base",
        titleRes = R.string.settings_category_knowledge_title,
        descriptionRes = R.string.settings_category_knowledge_desc
    ),
    ABOUT(
        key = "about",
        titleRes = R.string.settings_category_about_title,
        descriptionRes = R.string.settings_category_about_desc
    );

    companion object {
        fun fromKey(key: String?): SettingsCategory {
            return entries.firstOrNull { it.key == key } ?: OUTPUT
        }
    }
}
