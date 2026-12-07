package io.github.lecheeel.tortoise.data.settings

import io.github.lecheeel.tortoise.ai.qwen.QwenModels
import android.view.KeyEvent
import io.github.lecheeel.tortoise.ai.model.SolveModel
import io.github.lecheeel.tortoise.ai.model.ThinkingDepth

/**
 * User preference settings for AI result shortcuts and model configuration.
 *
 * @property copyToClipboardEnabled Whether to automatically copy AI results to clipboard
 * @property rootInputEnabled Whether to use root to inject text input
 * @property knowledgeBase Text content from uploaded txt file, used as knowledge base
 * @property visionModel Vision model to use for image understanding
 * @property useMaxStage Whether to enable Qwen3.7-Max as a second-stage reasoning model
 */
data class UserPreferences(
    val copyToClipboardEnabled: Boolean = true,
    val rootInputEnabled: Boolean = false,
    val knowledgeBase: String? = null,
    val visionModel: String = QwenModels.DEFAULT_VISION_MODEL,
    val useMaxStage: Boolean = false,
    val volumeInputMode: VolumeInputMode = VolumeInputMode.ROOT,
    val structuredFillMode: StructuredFillMode = StructuredFillMode.OFF,
    val vibrationEnabled: Boolean = true,
    val vibrateOnCaptureStart: Boolean = true,
    val captureVibrationAmplitude: Int = 90,
    val captureVibrationDurationMs: Long = 35L,
    val vibrateOnAiSuccess: Boolean = true,
    val successVibrationAmplitude: Int = 180,
    val successVibrationDurationMs: Long = 80L,
    val vibrateAnswerEnabled: Boolean = true,
    val answerVibrationAmplitude: Int = 220,
    val answerPulseDurationMs: Long = 170L,
    val answerPulseIntervalMs: Long = 130L,
    val answerOptionIntervalMs: Long = 400L,
    val answerStartDelayMs: Long = 240L,
    val volumeDownClickAction: String = VolumeShortcutAction.SOLVE,
    val volumeUpClickAction: String = VolumeShortcutAction.REFILL_AND_REPLAY_HAPTIC,
    val volumeDownLongPressAction: String = VolumeShortcutAction.NONE,
    val volumeUpLongPressAction: String = VolumeShortcutAction.REFILL,
    val volumeLongPressThresholdMs: Long = 650L,
    val thinkingDepth: ThinkingDepth = ThinkingDepth.AUTO,
    val solveModel: SolveModel = SolveModel.PRIMARY,
    val secondaryModelEnabled: Boolean = false
) {
    internal fun hasVolumeShortcut(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_VOLUME_DOWN -> volumeDownClickAction != VolumeShortcutAction.NONE ||
            volumeDownLongPressAction != VolumeShortcutAction.NONE
        KeyEvent.KEYCODE_VOLUME_UP -> volumeUpClickAction != VolumeShortcutAction.NONE ||
            volumeUpLongPressAction != VolumeShortcutAction.NONE
        else -> false
    }
}
