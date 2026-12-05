package io.github.lecheeel.tortoise.feedback

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.data.settings.UserPreferencesRepository

/**
 * Centralized helper for scene-based vibration feedback.
 */
class VibrationHelper(
    context: Context,
    private val userPreferencesRepository: UserPreferencesRepository
) {

    private val appContext = context.applicationContext

    fun vibrateCaptureStart() {
        val prefs = userPreferencesRepository.preferences.value
        if (!prefs.vibrationEnabled || !prefs.vibrateOnCaptureStart) {
            return
        }
        vibrate(prefs.captureVibrationDurationMs, prefs.captureVibrationAmplitude)
    }

    fun vibrateAiSuccess() {
        val prefs = userPreferencesRepository.preferences.value
        if (!prefs.vibrationEnabled || !prefs.vibrateOnAiSuccess) {
            return
        }
        vibrate(prefs.successVibrationDurationMs, prefs.successVibrationAmplitude)
    }

    fun vibrateAiSuccessWithAnswer(answer: String) {
        val prefs = userPreferencesRepository.preferences.value
        if (!prefs.vibrationEnabled) {
            return
        }

        val answerOptions = extractAnswerOptions(answer)
        val segments = mutableListOf<VibrationSegment>()

        if (prefs.vibrateOnAiSuccess) {
            segments += VibrationSegment(
                durationMs = prefs.successVibrationDurationMs,
                amplitude = prefs.successVibrationAmplitude
            )
        }

        if (prefs.vibrateAnswerEnabled && answerOptions.isNotEmpty()) {
            if (segments.isNotEmpty() && prefs.answerStartDelayMs > 0L) {
                segments += VibrationSegment(durationMs = prefs.answerStartDelayMs, amplitude = 0)
            }
            segments += buildAnswerSegments(answerOptions, prefs)
        }

        vibrateWaveform(segments)
    }

    fun replayLatestAnswer(answer: String): Boolean {
        val prefs = userPreferencesRepository.preferences.value
        if (!prefs.vibrationEnabled || !prefs.vibrateAnswerEnabled) {
            return false
        }

        val answerOptions = extractAnswerOptions(answer)
        if (answerOptions.isEmpty()) {
            Log.w(TAG, "No A-F answer options available for haptic replay")
            return false
        }

        vibrateWaveform(buildAnswerSegments(answerOptions, prefs))
        return true
    }

    fun vibrateCustom(durationMs: Long, amplitude: Int) {
        val prefs = userPreferencesRepository.preferences.value
        if (!prefs.vibrationEnabled) {
            return
        }
        vibrate(durationMs, amplitude)
    }

    fun vibrateAnswerSample(answer: String) {
        val prefs = userPreferencesRepository.preferences.value
        val answerOptions = extractAnswerOptions(answer)
        if (!prefs.vibrationEnabled || answerOptions.isEmpty()) {
            return
        }
        vibrateWaveform(buildAnswerSegments(answerOptions, prefs))
    }

    private fun vibrate(durationMs: Long, amplitude: Int) {
        try {
            val normalizedDuration = durationMs.coerceIn(
                UserPreferencesRepository.MIN_DURATION_MS,
                UserPreferencesRepository.MAX_DURATION_MS
            )
            val normalizedAmplitude = amplitude.coerceIn(
                UserPreferencesRepository.MIN_AMPLITUDE,
                UserPreferencesRepository.MAX_AMPLITUDE
            )
            val vibrator = getVibrator()

            if (vibrator == null || !vibrator.hasVibrator()) {
                Log.w(TAG, "No vibrator available on device")
                return
            }

            val effect = VibrationEffect.createOneShot(normalizedDuration, normalizedAmplitude)
            vibrator.vibrate(effect)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to trigger vibration", e)
        }
    }

    private fun vibrateWaveform(segments: List<VibrationSegment>) {
        val normalized = segments
            .mapNotNull { segment ->
                val duration = segment.durationMs.coerceIn(
                    UserPreferencesRepository.MIN_INTERVAL_MS,
                    UserPreferencesRepository.MAX_INTERVAL_MS
                )
                if (duration <= 0L) {
                    null
                } else {
                    VibrationSegment(
                        durationMs = duration,
                        amplitude = segment.amplitude.coerceIn(0, UserPreferencesRepository.MAX_AMPLITUDE)
                    )
                }
            }

        if (normalized.isEmpty() || normalized.all { it.amplitude == 0 }) {
            return
        }

        try {
            val vibrator = getVibrator()
            if (vibrator == null || !vibrator.hasVibrator()) {
                Log.w(TAG, "No vibrator available on device")
                return
            }

            val timings = normalized.map { it.durationMs }.toLongArray()
            val amplitudes = normalized.map { it.amplitude }.toIntArray()
            vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to trigger waveform vibration", e)
        }
    }

    private fun buildAnswerSegments(
        options: List<Char>,
        prefs: UserPreferences
    ): List<VibrationSegment> {
        val pulseDuration = prefs.answerPulseDurationMs.coerceIn(
            UserPreferencesRepository.MIN_DURATION_MS,
            UserPreferencesRepository.MAX_DURATION_MS
        )
        val pulseInterval = prefs.answerPulseIntervalMs.coerceIn(
            UserPreferencesRepository.MIN_INTERVAL_MS,
            UserPreferencesRepository.MAX_INTERVAL_MS
        )
        val optionInterval = prefs.answerOptionIntervalMs.coerceIn(
            UserPreferencesRepository.MIN_INTERVAL_MS,
            UserPreferencesRepository.MAX_INTERVAL_MS
        )
        val amplitude = prefs.answerVibrationAmplitude.coerceIn(
            UserPreferencesRepository.MIN_AMPLITUDE,
            UserPreferencesRepository.MAX_AMPLITUDE
        )

        return buildList {
            options.forEachIndexed { optionIndex, option ->
                val pulseCount = option - 'A' + 1
                repeat(pulseCount) { pulseIndex ->
                    add(VibrationSegment(pulseDuration, amplitude))
                    val isLastPulse = pulseIndex == pulseCount - 1
                    if (!isLastPulse && pulseInterval > 0L) {
                        add(VibrationSegment(pulseInterval, 0))
                    }
                }
                val isLastOption = optionIndex == options.lastIndex
                if (!isLastOption && optionInterval > 0L) {
                    add(VibrationSegment(optionInterval, 0))
                }
            }
        }
    }

    private fun extractAnswerOptions(answer: String): List<Char> {
        val upper = answer.trim().uppercase()
        if (upper.isBlank()) return emptyList()

        val normalized = upper
            .replace(Regex("""(?i)(答案|选项|ANSWER|ANS)\s*[:：]"""), "")
            .replace(Regex("""[\s,，、;；|/]+"""), "")
            .replace(Regex("""[\[\]【】()（）{}]"""), "")

        if (normalized.isBlank() || normalized.any { it !in 'A'..'F' }) {
            return emptyList()
        }

        return normalized.toList().distinct().sorted()
    }

    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            appContext.getSystemService(Vibrator::class.java)
        }
    }

    companion object {
        private const val TAG = "VibrationHelper"
    }

    private data class VibrationSegment(
        val durationMs: Long,
        val amplitude: Int
    )
}
