package io.github.lecheeel.tortoise.data.settings

import android.content.Context
import android.content.SharedPreferences
import io.github.lecheeel.tortoise.data.questions.QuestionBridgeStore
import io.github.lecheeel.tortoise.ai.qwen.QwenModels
import io.github.lecheeel.tortoise.ai.model.SolveModel
import io.github.lecheeel.tortoise.ai.model.ThinkingDepth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Persists user settings and keeps active repository instances in sync. */
class UserPreferencesRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _preferences = MutableStateFlow(defaults)
    val preferences: StateFlow<UserPreferences> = _preferences.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        refreshPreferences()
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
        refreshPreferences()
    }

    fun setCopyToClipboardEnabled(enabled: Boolean) = updatePreferences {
        putBoolean(KEY_CLIPBOARD, enabled)
    }

    fun setRootInputEnabled(enabled: Boolean) = updatePreferences {
        putBoolean(KEY_ROOT_INPUT, enabled)
    }

    fun setVisionModel(model: String) = updatePreferences {
        putString(KEY_VISION_MODEL, QwenModels.normalizeVisionModel(model))
    }

    fun setUseMaxStage(enabled: Boolean) = updatePreferences {
        putBoolean(KEY_USE_MAX_STAGE, enabled)
    }

    fun setVolumeInputMode(mode: VolumeInputMode) = updatePreferences {
        putString(KEY_VOLUME_INPUT_MODE, mode.name)
    }

    fun setStructuredFillMode(mode: StructuredFillMode) {
        updatePreferences { putString(KEY_STRUCTURED_FILL_MODE, mode.name) }
        QuestionBridgeStore.get(appContext).notifyAnswerChanged()
    }

    fun setThinkingDepth(depth: ThinkingDepth) = updatePreferences {
        putString(KEY_THINKING_DEPTH, depth.name)
    }

    fun setSolveModel(model: SolveModel) = updatePreferences {
        putString(KEY_SOLVE_MODEL, model.name)
    }

    fun setSecondaryModelEnabled(enabled: Boolean) = updatePreferences {
        putBoolean(KEY_SECONDARY_MODEL_ENABLED, enabled)
    }

    fun setVolumeDownClickAction(action: String) = updatePreferences {
        putString(KEY_VOLUME_DOWN_CLICK_ACTION, VolumeShortcutAction.normalize(action))
    }

    fun setVolumeUpClickAction(action: String) = updatePreferences {
        putString(KEY_VOLUME_UP_CLICK_ACTION, VolumeShortcutAction.normalize(action))
    }

    fun setVolumeDownLongPressAction(action: String) = updatePreferences {
        putString(KEY_VOLUME_DOWN_LONG_PRESS_ACTION, VolumeShortcutAction.normalize(action))
    }

    fun setVolumeUpLongPressAction(action: String) = updatePreferences {
        putString(KEY_VOLUME_UP_LONG_PRESS_ACTION, VolumeShortcutAction.normalize(action))
    }

    fun setVolumeLongPressThresholdMs(thresholdMs: Long) = updatePreferences {
        putLong(KEY_VOLUME_LONG_PRESS_THRESHOLD_MS, thresholdMs.coerceIn(MIN_LONG_PRESS_THRESHOLD_MS, MAX_LONG_PRESS_THRESHOLD_MS))
    }

    fun setVibrationEnabled(enabled: Boolean) = updatePreferences {
        putBoolean(KEY_VIBRATION_ENABLED, enabled)
    }

    fun setVibrateOnCaptureStart(enabled: Boolean) = updatePreferences {
        putBoolean(KEY_VIBRATE_ON_CAPTURE_START, enabled)
    }

    fun setCaptureVibrationAmplitude(amplitude: Int) = updatePreferences {
        putInt(KEY_CAPTURE_VIBRATION_AMPLITUDE, amplitude.coerceIn(MIN_AMPLITUDE, MAX_AMPLITUDE))
    }

    fun setCaptureVibrationDurationMs(durationMs: Long) = updatePreferences {
        putLong(KEY_CAPTURE_VIBRATION_DURATION_MS, durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS))
    }

    fun setVibrateOnAiSuccess(enabled: Boolean) = updatePreferences {
        putBoolean(KEY_VIBRATE_ON_AI_SUCCESS, enabled)
    }

    fun setSuccessVibrationAmplitude(amplitude: Int) = updatePreferences {
        putInt(KEY_SUCCESS_VIBRATION_AMPLITUDE, amplitude.coerceIn(MIN_AMPLITUDE, MAX_AMPLITUDE))
    }

    fun setSuccessVibrationDurationMs(durationMs: Long) = updatePreferences {
        putLong(KEY_SUCCESS_VIBRATION_DURATION_MS, durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS))
    }

    fun setVibrateAnswerEnabled(enabled: Boolean) = updatePreferences {
        putBoolean(KEY_VIBRATE_ANSWER_ENABLED, enabled)
    }

    fun setAnswerVibrationAmplitude(amplitude: Int) = updatePreferences {
        putInt(KEY_ANSWER_VIBRATION_AMPLITUDE, amplitude.coerceIn(MIN_AMPLITUDE, MAX_AMPLITUDE))
    }

    fun setAnswerPulseDurationMs(durationMs: Long) = updatePreferences {
        putLong(KEY_ANSWER_PULSE_DURATION_MS, durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS))
    }

    fun setAnswerPulseIntervalMs(intervalMs: Long) = updatePreferences {
        putLong(KEY_ANSWER_PULSE_INTERVAL_MS, intervalMs.coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS))
    }

    fun setAnswerOptionIntervalMs(intervalMs: Long) = updatePreferences {
        putLong(KEY_ANSWER_OPTION_INTERVAL_MS, intervalMs.coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS))
    }

    fun setAnswerStartDelayMs(delayMs: Long) = updatePreferences {
        putLong(KEY_ANSWER_START_DELAY_MS, delayMs.coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS))
    }

    fun setKnowledgeBase(content: String?) = updatePreferences {
        if (content.isNullOrBlank()) {
            remove(KEY_KNOWLEDGE_BASE)
        } else {
            putString(KEY_KNOWLEDGE_BASE, content)
        }
    }

    fun cleanup() {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    private fun updatePreferences(edit: SharedPreferences.Editor.() -> Unit) {
        synchronized(preferencesLock) {
            prefs.edit().apply(edit).apply()
            _preferences.value = loadPreferences()
        }
    }

    private fun refreshPreferences() {
        synchronized(preferencesLock) {
            _preferences.value = loadPreferences()
        }
    }

    private fun loadPreferences(): UserPreferences = UserPreferences(
        thinkingDepth = ThinkingDepth.fromPreference(prefs.getString(KEY_THINKING_DEPTH, null)),
        solveModel = SolveModel.fromPreference(prefs.getString(KEY_SOLVE_MODEL, null)),
        secondaryModelEnabled = prefs.getBoolean(KEY_SECONDARY_MODEL_ENABLED, defaults.secondaryModelEnabled),
        copyToClipboardEnabled = prefs.getBoolean(KEY_CLIPBOARD, defaults.copyToClipboardEnabled),
        rootInputEnabled = prefs.getBoolean(KEY_ROOT_INPUT, defaults.rootInputEnabled),
        knowledgeBase = prefs.getString(KEY_KNOWLEDGE_BASE, defaults.knowledgeBase),
        visionModel = QwenModels.normalizeVisionModel(
            prefs.getString(KEY_VISION_MODEL, defaults.visionModel) ?: defaults.visionModel
        ),
        useMaxStage = prefs.getBoolean(KEY_USE_MAX_STAGE, defaults.useMaxStage),
        volumeInputMode = VolumeInputMode.normalize(prefs.getString(KEY_VOLUME_INPUT_MODE, defaults.volumeInputMode.name)),
        structuredFillMode = StructuredFillMode.normalize(
            prefs.getString(KEY_STRUCTURED_FILL_MODE, defaults.structuredFillMode.name)
        ),
        vibrationEnabled = prefs.getBoolean(KEY_VIBRATION_ENABLED, defaults.vibrationEnabled),
        vibrateOnCaptureStart = prefs.getBoolean(KEY_VIBRATE_ON_CAPTURE_START, defaults.vibrateOnCaptureStart),
        captureVibrationAmplitude = readAmplitude(KEY_CAPTURE_VIBRATION_AMPLITUDE, defaults.captureVibrationAmplitude),
        captureVibrationDurationMs = readDuration(KEY_CAPTURE_VIBRATION_DURATION_MS, defaults.captureVibrationDurationMs),
        vibrateOnAiSuccess = prefs.getBoolean(KEY_VIBRATE_ON_AI_SUCCESS, defaults.vibrateOnAiSuccess),
        successVibrationAmplitude = readAmplitude(KEY_SUCCESS_VIBRATION_AMPLITUDE, defaults.successVibrationAmplitude),
        successVibrationDurationMs = readDuration(KEY_SUCCESS_VIBRATION_DURATION_MS, defaults.successVibrationDurationMs),
        vibrateAnswerEnabled = prefs.getBoolean(KEY_VIBRATE_ANSWER_ENABLED, defaults.vibrateAnswerEnabled),
        answerVibrationAmplitude = readAmplitude(KEY_ANSWER_VIBRATION_AMPLITUDE, defaults.answerVibrationAmplitude),
        answerPulseDurationMs = readDuration(KEY_ANSWER_PULSE_DURATION_MS, defaults.answerPulseDurationMs),
        answerPulseIntervalMs = readInterval(KEY_ANSWER_PULSE_INTERVAL_MS, defaults.answerPulseIntervalMs),
        answerOptionIntervalMs = readInterval(KEY_ANSWER_OPTION_INTERVAL_MS, defaults.answerOptionIntervalMs),
        answerStartDelayMs = readInterval(KEY_ANSWER_START_DELAY_MS, defaults.answerStartDelayMs),
        volumeDownClickAction = readShortcut(KEY_VOLUME_DOWN_CLICK_ACTION, defaults.volumeDownClickAction),
        volumeUpClickAction = readShortcut(KEY_VOLUME_UP_CLICK_ACTION, defaults.volumeUpClickAction),
        volumeDownLongPressAction = readShortcut(KEY_VOLUME_DOWN_LONG_PRESS_ACTION, defaults.volumeDownLongPressAction),
        volumeUpLongPressAction = readShortcut(KEY_VOLUME_UP_LONG_PRESS_ACTION, defaults.volumeUpLongPressAction),
        volumeLongPressThresholdMs = prefs.getLong(KEY_VOLUME_LONG_PRESS_THRESHOLD_MS, defaults.volumeLongPressThresholdMs)
            .coerceIn(MIN_LONG_PRESS_THRESHOLD_MS, MAX_LONG_PRESS_THRESHOLD_MS)
    )

    private fun readAmplitude(key: String, default: Int): Int =
        prefs.getInt(key, default).coerceIn(MIN_AMPLITUDE, MAX_AMPLITUDE)

    private fun readDuration(key: String, default: Long): Long =
        prefs.getLong(key, default).coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)

    private fun readInterval(key: String, default: Long): Long =
        prefs.getLong(key, default).coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)

    private fun readShortcut(key: String, default: String): String =
        VolumeShortcutAction.normalize(prefs.getString(key, default) ?: default)

    companion object {
        private val defaults = UserPreferences()
        // Active services and settings screens share the same preferences file.
        private val preferencesLock = Any()

        private const val PREFS_NAME = "user_preferences"
        private const val KEY_CLIPBOARD = "copy_to_clipboard_enabled"
        private const val KEY_ROOT_INPUT = "root_input_enabled"
        private const val KEY_KNOWLEDGE_BASE = "knowledge_base"
        private const val KEY_VISION_MODEL = "vision_model"
        private const val KEY_USE_MAX_STAGE = "use_max_stage"
        private const val KEY_VOLUME_INPUT_MODE = "volume_input_mode"
        private const val KEY_STRUCTURED_FILL_MODE = "structured_fill_mode"
        private const val KEY_THINKING_DEPTH = "thinking_depth"
        private const val KEY_SOLVE_MODEL = "solve_model"
        private const val KEY_SECONDARY_MODEL_ENABLED = "secondary_model_enabled"
        private const val KEY_VIBRATION_ENABLED = "vibration_enabled"
        private const val KEY_VIBRATE_ON_CAPTURE_START = "vibrate_on_capture_start"
        private const val KEY_CAPTURE_VIBRATION_AMPLITUDE = "capture_vibration_amplitude"
        private const val KEY_CAPTURE_VIBRATION_DURATION_MS = "capture_vibration_duration_ms"
        private const val KEY_VIBRATE_ON_AI_SUCCESS = "vibrate_on_ai_success"
        private const val KEY_SUCCESS_VIBRATION_AMPLITUDE = "success_vibration_amplitude"
        private const val KEY_SUCCESS_VIBRATION_DURATION_MS = "success_vibration_duration_ms"
        private const val KEY_VIBRATE_ANSWER_ENABLED = "vibrate_answer_enabled"
        private const val KEY_ANSWER_VIBRATION_AMPLITUDE = "answer_vibration_amplitude"
        private const val KEY_ANSWER_PULSE_DURATION_MS = "answer_pulse_duration_ms"
        private const val KEY_ANSWER_PULSE_INTERVAL_MS = "answer_pulse_interval_ms"
        private const val KEY_ANSWER_OPTION_INTERVAL_MS = "answer_option_interval_ms"
        private const val KEY_ANSWER_START_DELAY_MS = "answer_start_delay_ms"
        private const val KEY_VOLUME_DOWN_CLICK_ACTION = "volume_down_click_action"
        private const val KEY_VOLUME_UP_CLICK_ACTION = "volume_up_click_action"
        private const val KEY_VOLUME_DOWN_LONG_PRESS_ACTION = "volume_down_long_press_action"
        private const val KEY_VOLUME_UP_LONG_PRESS_ACTION = "volume_up_long_press_action"
        private const val KEY_VOLUME_LONG_PRESS_THRESHOLD_MS = "volume_long_press_threshold_ms"

        const val MIN_AMPLITUDE = 1
        const val MAX_AMPLITUDE = 255
        const val MIN_DURATION_MS = 10L
        const val MAX_DURATION_MS = 1000L
        const val MIN_INTERVAL_MS = 0L
        const val MAX_INTERVAL_MS = 2000L
        const val MIN_LONG_PRESS_THRESHOLD_MS = 300L
        const val MAX_LONG_PRESS_THRESHOLD_MS = 1500L
    }
}
