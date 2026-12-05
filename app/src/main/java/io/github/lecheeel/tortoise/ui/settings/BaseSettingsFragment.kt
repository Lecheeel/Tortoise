package io.github.lecheeel.tortoise.ui.settings

import com.google.android.material.slider.Slider
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import io.github.lecheeel.tortoise.ai.qwen.QwenModels
import io.github.lecheeel.tortoise.data.settings.VolumeShortcutAction

abstract class BaseSettingsFragment : androidx.fragment.app.Fragment() {

    protected var suppressCallbacks = false

    protected val visionModelOptions = QwenModels.VISION_MODEL_OPTIONS.map { modelId ->
        VisionModelOption(modelId, modelId)
    }

    protected val volumeActionOptions = listOf(
        VolumeActionOption(VolumeShortcutAction.SOLVE, "识别解题"),
        VolumeActionOption(VolumeShortcutAction.CLEAR_INPUT, "清空输入框"),
        VolumeActionOption(VolumeShortcutAction.REFILL, "回填答案"),
        VolumeActionOption(VolumeShortcutAction.REPLAY_HAPTIC, "回放答案震感"),
        VolumeActionOption(VolumeShortcutAction.REFILL_AND_REPLAY_HAPTIC, "回填并回放震感"),
        VolumeActionOption(VolumeShortcutAction.NONE, "无操作")
    )

    protected fun setupSlider(
        slider: Slider,
        onValueChanged: (Int) -> Unit,
        onValueCommitted: (Int) -> Unit
    ) {
        slider.addOnChangeListener { _, value, _ ->
            onValueChanged(value.toInt())
        }
        slider.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) = Unit

            override fun onStopTrackingTouch(slider: Slider) {
                if (suppressCallbacks) return
                onValueCommitted(slider.value.toInt())
            }
        })
    }

    protected fun setSliderValue(slider: Slider, rawValue: Float) {
        val coerced = rawValue.coerceIn(slider.valueFrom, slider.valueTo)
        val step = slider.stepSize
        slider.value = if (step > 0f) {
            val steps = kotlin.math.round((coerced - slider.valueFrom) / step)
            (slider.valueFrom + steps * step).coerceIn(slider.valueFrom, slider.valueTo)
        } else {
            coerced
        }
    }

    protected fun findVisionModelLabel(modelId: String): String {
        return visionModelOptions.firstOrNull { it.modelId == modelId }?.label
            ?: visionModelOptions.first { it.modelId == QwenModels.DEFAULT_VISION_MODEL }.label
    }

    protected fun findVolumeActionLabel(action: String): String {
        val normalized = VolumeShortcutAction.normalize(action)
        return volumeActionOptions.firstOrNull { it.action == normalized }?.label
            ?: volumeActionOptions.first { it.action == VolumeShortcutAction.NONE }.label
    }

    protected fun configureDropdown(dropdown: MaterialAutoCompleteTextView) {
        dropdown.keyListener = null
        dropdown.setOnClickListener {
            dropdown.showDropDown()
        }
    }

    protected data class VisionModelOption(
        val modelId: String,
        val label: String
    )

    protected data class VolumeActionOption(
        val action: String,
        val label: String
    )
}
