package io.github.lecheeel.tortoise.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.data.knowledge.KnowledgeLibrary
import io.github.lecheeel.tortoise.ai.model.SolveModel
import io.github.lecheeel.tortoise.ai.model.ThinkingDepth
import io.github.lecheeel.tortoise.data.settings.UserPreferencesRepository
import io.github.lecheeel.tortoise.data.settings.StructuredFillMode
import io.github.lecheeel.tortoise.data.settings.VolumeInputMode
import io.github.lecheeel.tortoise.feedback.VibrationHelper
import io.github.lecheeel.tortoise.xposed.XposedConnection
import io.github.lecheeel.tortoise.xposed.XposedStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.net.Uri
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

    private val _xposedStatus = MutableStateFlow(XposedStatus.disconnected)
    internal val xposedStatus = _xposedStatus.asStateFlow()

    internal suspend fun refreshXposedStatus() {
        _xposedStatus.value = withContext(Dispatchers.IO) { XposedConnection.read(getApplication()) }
    }

    private val _uploadState = MutableStateFlow<UploadState>(UploadState.Idle)
    val uploadState: StateFlow<UploadState> = _uploadState.asStateFlow()
    private val library = KnowledgeLibrary.get(application)
    internal val knowledgeFiles = library.files

    internal fun loadKnowledgeFiles() {
        if (_uploadState.value != UploadState.Idle) return
        editKnowledge { library.load(); 0 }
    }

    fun setCopyToClipboardEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setCopyToClipboardEnabled(enabled) }
    }

    fun setThinkingDepth(depth: ThinkingDepth) = repository.setThinkingDepth(depth)

    fun setSolveModel(model: SolveModel) = repository.setSolveModel(model)

    fun setSecondaryModelEnabled(enabled: Boolean) = repository.setSecondaryModelEnabled(enabled)

    fun setRootInputEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setRootInputEnabled(enabled) }
    }

    fun setStructuredFillMode(mode: StructuredFillMode) {
        viewModelScope.launch {
            if (mode == StructuredFillMode.XPOSED) {
                refreshXposedStatus()
                if (xposedStatus.value.fill != XposedStatus.Availability.ACTIVE) return@launch
            }
            repository.setStructuredFillMode(mode)
        }
    }

    fun setVolumeInputMode(mode: VolumeInputMode) {
        viewModelScope.launch {
            if (mode == VolumeInputMode.XPOSED) {
                refreshXposedStatus()
                if (xposedStatus.value.volume != XposedStatus.Availability.ACTIVE) return@launch
            }
            repository.setVolumeInputMode(mode)
        }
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

    internal fun uploadFiles(uris: List<Uri>) {
        if (uris.isNotEmpty()) editKnowledge { library.import(uris) }
    }

    internal fun removeKnowledgeFile(id: String) = editKnowledge { library.remove(id); 0 }

    private fun editKnowledge(operation: suspend () -> Int) {
        if (_uploadState.value == UploadState.Uploading) return
        _uploadState.value = UploadState.Uploading
        viewModelScope.launch {
            _uploadState.value = try {
                val failed = withContext(Dispatchers.IO) { operation() }
                if (failed == 0) UploadState.Idle else UploadState.ImportFailed(failed)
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

    sealed interface UploadState {
        data object Idle : UploadState
        data object Uploading : UploadState
        data object Error : UploadState
        data class ImportFailed(val count: Int) : UploadState
    }
}
