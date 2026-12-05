package io.github.lecheeel.tortoise.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.data.settings.UserPreferencesRepository
import io.github.lecheeel.tortoise.data.settings.StructuredFillMode
import io.github.lecheeel.tortoise.data.settings.VolumeInputMode
import io.github.lecheeel.tortoise.feedback.VibrationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.net.Uri
import java.nio.ByteBuffer
import kotlinx.coroutines.CancellationException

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

    fun setStructuredFillMode(mode: StructuredFillMode) {
        viewModelScope.launch { repository.setStructuredFillMode(mode) }
    }

    fun setVolumeInputMode(mode: VolumeInputMode) {
        viewModelScope.launch { repository.setVolumeInputMode(mode) }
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

    fun uploadFile(uri: Uri) {
        if (_uploadState.value == UploadState.Uploading) return
        _uploadState.value = UploadState.Uploading
        viewModelScope.launch {
            _uploadState.value = try {
                withContext(Dispatchers.IO) {
                    val bytes = ByteArray(MAX_DOCUMENT_BYTES + 1)
                    val size = getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                        var count = 0
                        while (count < bytes.size) {
                            val read = stream.read(bytes, count, bytes.size - count)
                            if (read < 0) break
                            count += read
                        }
                        count
                    } ?: 0
                    check(size in 1..MAX_DOCUMENT_BYTES)
                    val content = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes, 0, size)).toString()
                        .removePrefix("\uFEFF")
                    check(content.isNotBlank())
                    repository.setKnowledgeBase(content)
                }
                UploadState.Idle
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                UploadState.Error
            }
        }
    }

    fun clearUploadedFile() {
        if (_uploadState.value == UploadState.Uploading) return
        repository.setKnowledgeBase(null)
        _uploadState.value = UploadState.Idle
    }

    override fun onCleared() {
        super.onCleared()
        repository.cleanup()
    }

    enum class UploadState { Idle, Uploading, Error }

    private companion object {
        const val MAX_DOCUMENT_BYTES = 100 * 1024
    }
}
