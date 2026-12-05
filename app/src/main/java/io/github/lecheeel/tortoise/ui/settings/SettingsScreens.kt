package io.github.lecheeel.tortoise.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.lecheeel.tortoise.BuildConfig
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.ui.AppPage
import io.github.lecheeel.tortoise.ui.design.NavigationTile
import io.github.lecheeel.tortoise.ui.design.PageHeading
import io.github.lecheeel.tortoise.ui.design.ScreenColumn
import io.github.lecheeel.tortoise.ui.design.SectionTitle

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
        AppPage.SHORTCUTS -> VolumeSettingsScreen(viewModel, prefs)
        AppPage.OUTPUT -> OutputSettingsScreen(viewModel, prefs)
        AppPage.VIBRATION -> VibrationSettingsScreen(viewModel, prefs)
        AppPage.KNOWLEDGE -> KnowledgeSettingsScreen(viewModel, prefs)
        AppPage.ABOUT -> ScreenColumn {
            PageHeading(
                stringResource(R.string.app_name),
                stringResource(R.string.app_settings_version, BuildConfig.VERSION_NAME)
            )
        }
        else -> Unit
    }
}
