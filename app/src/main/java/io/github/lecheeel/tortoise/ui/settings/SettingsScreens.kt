package io.github.lecheeel.tortoise.ui.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.lecheeel.tortoise.BuildConfig
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.ui.AppPage
import io.github.lecheeel.tortoise.ui.design.AppIcon
import io.github.lecheeel.tortoise.ui.design.PageHeading
import io.github.lecheeel.tortoise.ui.design.ScreenColumn
import io.github.lecheeel.tortoise.ui.design.SectionTitle

@Composable
internal fun SettingsScreen(navigate: (AppPage) -> Unit) {
    ScreenColumn {
        SettingsGroup(R.string.settings_section_ai_title) {
            SettingsLink(AppPage.MODELS, stringResource(R.string.app_settings_model_desc),
                R.drawable.ic_settings_models, navigate)
            SettingsLink(AppPage.KNOWLEDGE, stringResource(R.string.settings_category_knowledge_desc),
                R.drawable.ic_settings_knowledge, navigate)
        }
        SettingsGroup(R.string.settings_section_common_title) {
            SettingsLink(AppPage.SHORTCUTS, stringResource(R.string.settings_category_volume_desc),
                R.drawable.ic_settings_shortcuts, navigate)
            SettingsLink(AppPage.OUTPUT, stringResource(R.string.settings_category_output_desc),
                R.drawable.ic_settings_output, navigate)
            SettingsLink(AppPage.VIBRATION, stringResource(R.string.settings_category_vibration_desc),
                R.drawable.ic_settings_vibration, navigate)
        }
        SettingsGroup(R.string.settings_section_permissions_title) {
            SettingsLink(AppPage.PERMISSIONS, stringResource(R.string.app_settings_permissions_desc),
                R.drawable.ic_settings_permissions, navigate)
            SettingsLink(AppPage.ABOUT, stringResource(R.string.app_settings_version, BuildConfig.VERSION_NAME),
                R.drawable.ic_settings_about, navigate)
        }
    }
}

@Composable
private fun SettingsGroup(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(stringResource(title))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
        }
    }
}

@Composable
private fun SettingsLink(page: AppPage, caption: String, @DrawableRes icon: Int, navigate: (AppPage) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = { navigate(page) }, color = colors.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = RoundedCornerShape(13.dp), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { AppIcon(icon) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(page.title), style = MaterialTheme.typography.titleMedium)
                Text(caption, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            AppIcon(R.drawable.ic_chevron_end, tint = colors.onSurfaceVariant, size = 18.dp)
        }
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
