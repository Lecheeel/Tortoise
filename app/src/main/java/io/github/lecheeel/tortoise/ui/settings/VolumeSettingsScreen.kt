package io.github.lecheeel.tortoise.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.lecheeel.tortoise.accessibility.VolumeKeyAccessibilityService
import androidx.compose.ui.res.stringResource
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.data.settings.VolumeInputMode
import io.github.lecheeel.tortoise.data.settings.VolumeShortcutAction
import io.github.lecheeel.tortoise.ui.design.NavigationTile
import io.github.lecheeel.tortoise.ui.design.PageHeading
import io.github.lecheeel.tortoise.ui.design.Panel
import io.github.lecheeel.tortoise.ui.design.ScreenColumn

@Composable
internal fun VolumeSettingsScreen(viewModel: SettingsViewModel, prefs: UserPreferences) {
    val unavailable = observeXposedStatus(viewModel).volume.reasonRes()
    val rootFilterMissing = unavailable != null && !VolumeKeyAccessibilityService.isConnected
    ScreenColumn {
        PageHeading(stringResource(R.string.settings_volume_shortcuts_title), stringResource(R.string.settings_volume_shortcuts_desc))
        InputModeChoice(prefs.volumeInputMode, unavailable, rootFilterMissing, viewModel::setVolumeInputMode)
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
private fun InputModeChoice(
    selected: VolumeInputMode,
    unavailable: Int?,
    rootFilterMissing: Boolean,
    onSelect: (VolumeInputMode) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val caption = when {
        selected == VolumeInputMode.XPOSED && unavailable != null -> unavailable
        selected in listOf(VolumeInputMode.ROOT, VolumeInputMode.AUTO) && rootFilterMissing -> R.string.volume_filter_missing
        else -> inputModeDescription(selected)
    }
    NavigationTile(
        stringResource(R.string.settings_volume_input_mode_title),
        stringResource(inputModeLabel(selected)) + "\n" + stringResource(caption),
        { open = true }
    )
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.settings_volume_input_mode_title)) },
        text = {
            Column {
                for (mode in VolumeInputMode.entries) {
                    val reason = unavailable?.takeIf { mode == VolumeInputMode.XPOSED }
                    if (reason == null) {
                        ListItem(onClick = { onSelect(mode); open = false },
                            leadingContent = { RadioButton(selected == mode, onClick = null) }) {
                            Text(stringResource(inputModeLabel(mode)))
                        }
                    } else {
                        ListItem(
                            leadingContent = { RadioButton(false, onClick = null, enabled = false) },
                            supportingContent = { Text(stringResource(reason)) }
                        ) { Text(stringResource(inputModeLabel(mode))) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.app_cancel)) } }
    )
}

private fun inputModeDescription(mode: VolumeInputMode): Int = when (mode) {
    VolumeInputMode.ROOT -> R.string.settings_volume_input_mode_root_desc
    VolumeInputMode.AUTO -> R.string.settings_volume_input_mode_auto_desc
    VolumeInputMode.ACCESSIBILITY -> R.string.settings_volume_input_mode_accessibility_desc
    VolumeInputMode.XPOSED -> R.string.settings_volume_input_mode_xposed_desc
}

private fun inputModeLabel(mode: VolumeInputMode): Int = when (mode) {
    VolumeInputMode.ROOT -> R.string.settings_volume_input_mode_root
    VolumeInputMode.AUTO -> R.string.settings_volume_input_mode_auto
    VolumeInputMode.ACCESSIBILITY -> R.string.settings_volume_input_mode_accessibility
    VolumeInputMode.XPOSED -> R.string.settings_volume_input_mode_xposed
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
                    ListItem(onClick = { onSelect(action); open = false },
                        leadingContent = { RadioButton(selected == action, onClick = null) }) {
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
