package io.github.lecheeel.tortoise.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.data.settings.StructuredFillMode
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.ui.design.PageHeading
import io.github.lecheeel.tortoise.ui.design.Panel
import io.github.lecheeel.tortoise.ui.design.ScreenColumn

@Composable
internal fun OutputSettingsScreen(viewModel: SettingsViewModel, prefs: UserPreferences) {
    val unavailable = observeXposedStatus(viewModel).fill.reasonRes()
    ScreenColumn {
        PageHeading(stringResource(R.string.settings_category_output_title), stringResource(R.string.settings_category_output_desc))
        Panel {
            SettingToggle(R.string.settings_clipboard_title, R.string.settings_clipboard_desc,
                prefs.copyToClipboardEnabled, onChange = viewModel::setCopyToClipboardEnabled)
            SettingToggle(R.string.app_output_input_title, R.string.app_output_input_desc,
                prefs.rootInputEnabled, onChange = viewModel::setRootInputEnabled)
            SettingToggle(
                R.string.settings_xposed_fill_title,
                unavailable ?: R.string.settings_xposed_fill_desc,
                unavailable == null && prefs.structuredFillMode == StructuredFillMode.XPOSED,
                enabled = unavailable == null,
                onChange = { enabled ->
                    viewModel.setStructuredFillMode(if (enabled) StructuredFillMode.XPOSED else StructuredFillMode.OFF)
                }
            )
        }
    }
}
