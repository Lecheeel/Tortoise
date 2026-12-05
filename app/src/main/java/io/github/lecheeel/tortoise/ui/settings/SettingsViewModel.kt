package io.github.lecheeel.tortoise.ui.settings

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.data.settings.UserPreferencesRepository
import io.github.lecheeel.tortoise.feedback.VibrationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * ViewModel for the Settings screen.
 *
 * Manages user preferences and exposes them as StateFlow for reactive UI updates.
 */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = UserPreferencesRepository(application)
    private val vibrationHelper = VibrationHelper(application, repository)

    val preferences: StateFlow<UserPreferences> = repository.preferences

    private val _uploadState = MutableStateFlow<UploadState>(UploadState.Idle)
    val uploadState: StateFlow<UploadState> = _uploadState.asStateFlow()

    fun setCopyToClipboardEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setCopyToClipboardEnabled(enabled) }
    }

    fun setRootInputEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setRootInputEnabled(enabled) }
    }

    fun setVisionModel(model: String) {
        viewModelScope.launch { repository.setVisionModel(model) }
    }

    fun setUseMaxStage(enabled: Boolean) {
        viewModelScope.launch { repository.setUseMaxStage(enabled) }
    }

    fun setVolumeDownClickAction(action: String) {
        viewModelScope.launch { repository.setVolumeDownClickAction(action) }
    }

    fun setVolumeUpClickAction(action: String) {
        viewModelScope.launch { repository.setVolumeUpClickAction(action) }
    }

    fun setVolumeDownLongPressAction(action: String) {
        viewModelScope.launch { repository.setVolumeDownLongPressAction(action) }
    }

    fun setVolumeUpLongPressAction(action: String) {
        viewModelScope.launch { repository.setVolumeUpLongPressAction(action) }
    }

    fun setVolumeLongPressThresholdMs(thresholdMs: Long) {
        viewModelScope.launch { repository.setVolumeLongPressThresholdMs(thresholdMs) }
    }

    fun setVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setVibrationEnabled(enabled) }
    }

    fun setVibrateOnCaptureStart(enabled: Boolean) {
        viewModelScope.launch { repository.setVibrateOnCaptureStart(enabled) }
    }

    fun setCaptureVibrationAmplitude(amplitude: Int) {
        viewModelScope.launch { repository.setCaptureVibrationAmplitude(amplitude) }
    }

    fun setCaptureVibrationDurationMs(durationMs: Long) {
        viewModelScope.launch { repository.setCaptureVibrationDurationMs(durationMs) }
    }

    fun setVibrateOnAiSuccess(enabled: Boolean) {
        viewModelScope.launch { repository.setVibrateOnAiSuccess(enabled) }
    }

    fun setSuccessVibrationAmplitude(amplitude: Int) {
        viewModelScope.launch { repository.setSuccessVibrationAmplitude(amplitude) }
    }

    fun setSuccessVibrationDurationMs(durationMs: Long) {
        viewModelScope.launch { repository.setSuccessVibrationDurationMs(durationMs) }
    }

    fun setVibrateAnswerEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setVibrateAnswerEnabled(enabled) }
    }

    fun setAnswerVibrationAmplitude(amplitude: Int) {
        viewModelScope.launch { repository.setAnswerVibrationAmplitude(amplitude) }
    }

    fun setAnswerPulseDurationMs(durationMs: Long) {
        viewModelScope.launch { repository.setAnswerPulseDurationMs(durationMs) }
    }

    fun setAnswerPulseIntervalMs(intervalMs: Long) {
        viewModelScope.launch { repository.setAnswerPulseIntervalMs(intervalMs) }
    }

    fun setAnswerOptionIntervalMs(intervalMs: Long) {
        viewModelScope.launch { repository.setAnswerOptionIntervalMs(intervalMs) }
    }

    fun setAnswerStartDelayMs(delayMs: Long) {
        viewModelScope.launch { repository.setAnswerStartDelayMs(delayMs) }
    }

    fun testCaptureVibration() {
        val prefs = preferences.value
        vibrationHelper.vibrateCustom(
            durationMs = prefs.captureVibrationDurationMs,
            amplitude = prefs.captureVibrationAmplitude
        )
    }

    fun testSuccessVibration() {
        val prefs = preferences.value
        vibrationHelper.vibrateCustom(
            durationMs = prefs.successVibrationDurationMs,
            amplitude = prefs.successVibrationAmplitude
        )
    }

    fun testAnswerVibration() {
        vibrationHelper.vibrateAnswerSample("ACD")
    }

    fun uploadFile(file: File) {
        viewModelScope.launch {
            _uploadState.value = UploadState.Uploading
            try {
                val content = withContext(Dispatchers.IO) { file.readText(Charsets.UTF_8) }

                if (content.isBlank()) {
                    _uploadState.value = UploadState.Error("文件内容为空")
                    return@launch
                }

                repository.setKnowledgeBase(content)
                _uploadState.value = UploadState.Success("已加载 ${content.length} 字符")
            } catch (e: Exception) {
                Log.e(TAG, "File read failed", e)
                _uploadState.value = UploadState.Error("读取文件失败: ${e.message ?: "未知错误"}")
            }
        }
    }

    fun clearUploadedFile() {
        viewModelScope.launch { repository.setKnowledgeBase(null) }
    }

    fun resetUploadState() {
        _uploadState.value = UploadState.Idle
    }

    override fun onCleared() {
        super.onCleared()
        repository.cleanup()
    }

    sealed class UploadState {
        object Idle : UploadState()
        object Uploading : UploadState()
        data class Success(val message: String) : UploadState()
        data class Error(val message: String) : UploadState()
    }

    companion object {
        private const val TAG = "SettingsViewModel"
    }
}
