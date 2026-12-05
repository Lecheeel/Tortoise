package io.github.lecheeel.tortoise.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.stringResource
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.ui.design.PageHeading
import io.github.lecheeel.tortoise.ui.design.Panel
import io.github.lecheeel.tortoise.ui.design.ScreenColumn

@Composable
internal fun VibrationSettingsScreen(viewModel: SettingsViewModel, prefs: UserPreferences) {
    val active = prefs.vibrationEnabled
    ScreenColumn {
        PageHeading(stringResource(R.string.settings_vibration_title), stringResource(R.string.settings_vibration_hint))
        Panel {
            SettingToggle(R.string.settings_vibration_master_title, R.string.settings_vibration_master_desc, active,
                onChange = viewModel::setVibrationEnabled)
        }
        Panel {
            SettingToggle(R.string.settings_vibration_capture_title, R.string.settings_vibration_capture_desc,
                prefs.vibrateOnCaptureStart, active, viewModel::setVibrateOnCaptureStart)
            val enabled = active && prefs.vibrateOnCaptureStart
            SettingSlider(R.string.settings_vibration_capture_amplitude_value, prefs.captureVibrationAmplitude, 1..255, enabled,
                viewModel::setCaptureVibrationAmplitude)
            SettingSlider(R.string.settings_vibration_capture_duration_value, prefs.captureVibrationDurationMs.toInt(), 10..1000, enabled) {
                viewModel.setCaptureVibrationDurationMs(it.toLong())
            }
            TextButton(onClick = viewModel::testCaptureVibration, enabled = enabled) {
                Text(stringResource(R.string.button_test_capture_vibration))
            }
        }
        Panel {
            SettingToggle(R.string.settings_vibration_success_title, R.string.settings_vibration_success_desc,
                prefs.vibrateOnAiSuccess, active, viewModel::setVibrateOnAiSuccess)
            val enabled = active && prefs.vibrateOnAiSuccess
            SettingSlider(R.string.settings_vibration_success_amplitude_value, prefs.successVibrationAmplitude, 1..255, enabled,
                viewModel::setSuccessVibrationAmplitude)
            SettingSlider(R.string.settings_vibration_success_duration_value, prefs.successVibrationDurationMs.toInt(), 10..1000, enabled) {
                viewModel.setSuccessVibrationDurationMs(it.toLong())
            }
            TextButton(onClick = viewModel::testSuccessVibration, enabled = enabled) {
                Text(stringResource(R.string.button_test_success_vibration))
            }
        }
        Panel {
            SettingToggle(R.string.settings_vibration_answer_title, R.string.settings_vibration_answer_desc,
                prefs.vibrateAnswerEnabled, active, viewModel::setVibrateAnswerEnabled)
            val enabled = active && prefs.vibrateAnswerEnabled
            SettingSlider(R.string.settings_vibration_answer_amplitude_value, prefs.answerVibrationAmplitude, 1..255, enabled,
                viewModel::setAnswerVibrationAmplitude)
            SettingSlider(R.string.settings_vibration_answer_pulse_duration_value, prefs.answerPulseDurationMs.toInt(), 10..1000, enabled) {
                viewModel.setAnswerPulseDurationMs(it.toLong())
            }
            SettingSlider(R.string.settings_vibration_answer_pulse_interval_value, prefs.answerPulseIntervalMs.toInt(), 0..2000, enabled) {
                viewModel.setAnswerPulseIntervalMs(it.toLong())
            }
            SettingSlider(R.string.settings_vibration_answer_option_interval_value, prefs.answerOptionIntervalMs.toInt(), 0..2000, enabled) {
                viewModel.setAnswerOptionIntervalMs(it.toLong())
            }
            SettingSlider(R.string.settings_vibration_answer_start_delay_value, prefs.answerStartDelayMs.toInt(), 0..2000, enabled) {
                viewModel.setAnswerStartDelayMs(it.toLong())
            }
            TextButton(onClick = viewModel::testAnswerVibration, enabled = enabled) {
                Text(stringResource(R.string.button_test_answer_vibration))
            }
        }
    }
}
