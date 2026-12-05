package io.github.lecheeel.tortoise.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lecheeel.tortoise.BuildConfig
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.data.settings.VolumeShortcutAction
import io.github.lecheeel.tortoise.ui.AppPage
import io.github.lecheeel.tortoise.ui.design.NavigationTile
import io.github.lecheeel.tortoise.ui.design.PageHeading
import io.github.lecheeel.tortoise.ui.design.Panel
import io.github.lecheeel.tortoise.ui.design.ScreenColumn
import io.github.lecheeel.tortoise.ui.design.SectionTitle
import kotlin.math.roundToInt

@Composable
internal fun SettingsScreen(navigate: (AppPage) -> Unit) {
    ScreenColumn {
        SectionTitle(stringResource(R.string.settings_section_ai_title))
        NavigationTile(stringResource(R.string.models_title), stringResource(R.string.app_settings_model_desc),
            { navigate(AppPage.MODELS) }, R.drawable.ic_ai)
        NavigationTile(stringResource(AppPage.KNOWLEDGE.title), stringResource(R.string.settings_category_knowledge_desc),
            { navigate(AppPage.KNOWLEDGE) }, mark = "≡")
        SectionTitle(stringResource(R.string.settings_section_common_title))
        NavigationTile(stringResource(AppPage.SHORTCUTS.title), stringResource(R.string.settings_category_volume_desc),
            { navigate(AppPage.SHORTCUTS) }, mark = "↯")
        NavigationTile(stringResource(AppPage.OUTPUT.title), stringResource(R.string.settings_category_output_desc),
            { navigate(AppPage.OUTPUT) }, mark = "↗")
        NavigationTile(stringResource(AppPage.VIBRATION.title), stringResource(R.string.settings_category_vibration_desc),
            { navigate(AppPage.VIBRATION) }, mark = "≈")
        SectionTitle(stringResource(R.string.settings_section_permissions_title))
        NavigationTile(stringResource(AppPage.PERMISSIONS.title), stringResource(R.string.app_settings_permissions_desc),
            { navigate(AppPage.PERMISSIONS) }, R.drawable.ic_settings)
        NavigationTile(stringResource(AppPage.ABOUT.title), stringResource(R.string.app_settings_version, BuildConfig.VERSION_NAME),
            { navigate(AppPage.ABOUT) }, mark = "i")
    }
}

@Composable
internal fun SettingsDetailScreen(page: AppPage, viewModel: SettingsViewModel, prefs: UserPreferences) {
    when (page) {
        AppPage.SHORTCUTS -> VolumeSettings(viewModel, prefs)
        AppPage.OUTPUT -> ScreenColumn {
            PageHeading(stringResource(R.string.settings_category_output_title), stringResource(R.string.settings_category_output_desc))
            Panel {
                Toggle(R.string.settings_clipboard_title, R.string.settings_clipboard_desc, prefs.copyToClipboardEnabled,
                    onChange = viewModel::setCopyToClipboardEnabled)
                Toggle(R.string.app_output_input_title, R.string.app_output_input_desc, prefs.rootInputEnabled,
                    onChange = viewModel::setRootInputEnabled)
            }
        }
        AppPage.VIBRATION -> VibrationSettings(viewModel, prefs)
        AppPage.KNOWLEDGE -> KnowledgeSettings(viewModel, prefs)
        AppPage.ABOUT -> ScreenColumn {
            PageHeading(stringResource(R.string.app_name), stringResource(R.string.app_settings_version, BuildConfig.VERSION_NAME))
        }
        else -> Unit
    }
}

@Composable
private fun VolumeSettings(viewModel: SettingsViewModel, prefs: UserPreferences) {
    ScreenColumn {
        PageHeading(stringResource(R.string.settings_volume_shortcuts_title), stringResource(R.string.settings_volume_shortcuts_desc))
        ShortcutChoice(R.string.settings_volume_down_click_title, prefs.volumeDownClickAction, viewModel::setVolumeDownClickAction)
        ShortcutChoice(R.string.settings_volume_up_click_title, prefs.volumeUpClickAction, viewModel::setVolumeUpClickAction)
        ShortcutChoice(R.string.settings_volume_down_long_press_title, prefs.volumeDownLongPressAction, viewModel::setVolumeDownLongPressAction)
        ShortcutChoice(R.string.settings_volume_up_long_press_title, prefs.volumeUpLongPressAction, viewModel::setVolumeUpLongPressAction)
        Panel {
            SettingSlider(R.string.settings_volume_long_press_threshold_value, prefs.volumeLongPressThresholdMs.toInt(), 300..1500) {
                viewModel.setVolumeLongPressThresholdMs(it.toLong())
            }
        }
    }
}

@Composable
private fun ShortcutChoice(title: Int, selected: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    NavigationTile(stringResource(title), stringResource(actionLabel(selected)), { open = true })
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(title)) },
        text = {
            Column {
                for (action in VolumeShortcutAction.ALL) {
                    ListItem(onClick = {
                        onSelect(action)
                        open = false
                    }, leadingContent = { RadioButton(selected == action, onClick = null) }) {
                        Text(stringResource(actionLabel(action)))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.app_cancel)) } }
    )
}

private fun actionLabel(action: String): Int = when (action) {
    VolumeShortcutAction.SOLVE -> R.string.app_action_solve
    VolumeShortcutAction.QUICK_SOLVE -> R.string.app_action_quick
    VolumeShortcutAction.CLEAR_INPUT -> R.string.app_action_clear
    VolumeShortcutAction.REFILL -> R.string.app_action_refill
    VolumeShortcutAction.REPLAY_HAPTIC -> R.string.app_action_haptic
    VolumeShortcutAction.REFILL_AND_REPLAY_HAPTIC -> R.string.app_action_refill_haptic
    else -> R.string.app_action_none
}

@Composable
private fun VibrationSettings(viewModel: SettingsViewModel, prefs: UserPreferences) {
    val active = prefs.vibrationEnabled
    ScreenColumn {
        PageHeading(stringResource(R.string.settings_vibration_title), stringResource(R.string.settings_vibration_hint))
        Panel {
            Toggle(R.string.settings_vibration_master_title, R.string.settings_vibration_master_desc, active,
                onChange = viewModel::setVibrationEnabled)
        }
        Panel {
            Toggle(R.string.settings_vibration_capture_title, R.string.settings_vibration_capture_desc,
                prefs.vibrateOnCaptureStart, active, viewModel::setVibrateOnCaptureStart)
            val enabled = active && prefs.vibrateOnCaptureStart
            SettingSlider(R.string.settings_vibration_capture_amplitude_value, prefs.captureVibrationAmplitude, 1..255, enabled,
                viewModel::setCaptureVibrationAmplitude)
            SettingSlider(R.string.settings_vibration_capture_duration_value, prefs.captureVibrationDurationMs.toInt(), 10..1000, enabled) {
                viewModel.setCaptureVibrationDurationMs(it.toLong())
            }
            TextButton(onClick = viewModel::testCaptureVibration, enabled = enabled) { Text(stringResource(R.string.button_test_capture_vibration)) }
        }
        Panel {
            Toggle(R.string.settings_vibration_success_title, R.string.settings_vibration_success_desc,
                prefs.vibrateOnAiSuccess, active, viewModel::setVibrateOnAiSuccess)
            val enabled = active && prefs.vibrateOnAiSuccess
            SettingSlider(R.string.settings_vibration_success_amplitude_value, prefs.successVibrationAmplitude, 1..255, enabled,
                viewModel::setSuccessVibrationAmplitude)
            SettingSlider(R.string.settings_vibration_success_duration_value, prefs.successVibrationDurationMs.toInt(), 10..1000, enabled) {
                viewModel.setSuccessVibrationDurationMs(it.toLong())
            }
            TextButton(onClick = viewModel::testSuccessVibration, enabled = enabled) { Text(stringResource(R.string.button_test_success_vibration)) }
        }
        Panel {
            Toggle(R.string.settings_vibration_answer_title, R.string.settings_vibration_answer_desc,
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
            TextButton(onClick = viewModel::testAnswerVibration, enabled = enabled) { Text(stringResource(R.string.button_test_answer_vibration)) }
        }
    }
}

@Composable
private fun KnowledgeSettings(viewModel: SettingsViewModel, prefs: UserPreferences) {
    val state by viewModel.uploadState.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.uploadFile(uri)
    }
    ScreenColumn {
        PageHeading(stringResource(R.string.settings_category_knowledge_title), stringResource(R.string.app_settings_no_document))
        Panel {
            val document = prefs.knowledgeBase
            val loading = state == SettingsViewModel.UploadState.Uploading
            if (loading) Text(stringResource(R.string.app_settings_document_loading))
            if (state == SettingsViewModel.UploadState.Error) {
                Text(stringResource(R.string.app_settings_document_failed), color = MaterialTheme.colorScheme.error)
            }
            Text(if (document == null) stringResource(R.string.no_file_uploaded)
                else stringResource(R.string.app_settings_imported, document.length))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { picker.launch(arrayOf("text/plain", "text/*")) }, enabled = !loading) {
                    Text(stringResource(R.string.button_upload_file))
                }
                if (document != null) OutlinedButton(onClick = viewModel::clearUploadedFile, enabled = !loading) {
                    Text(stringResource(R.string.button_clear_file))
                }
            }
        }
    }
}

@Composable
private fun Toggle(title: Int, caption: Int, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(caption), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange, enabled = enabled)
    }
}

@Composable
private fun SettingSlider(label: Int, value: Int, range: IntRange, enabled: Boolean = true, onChange: (Int) -> Unit) {
    val slider = remember(value, range) {
        SliderState(value = value.coerceIn(range).toFloat(), trackRange = range.first.toFloat()..range.last.toFloat())
    }
    Column {
        Text(stringResource(label, slider.value.roundToInt()), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(state = slider, onValueChange = { slider.value = it }, enabled = enabled,
            onValueChangeFinished = { onChange(slider.value.roundToInt()) })
    }
}
