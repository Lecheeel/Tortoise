package io.github.lecheeel.tortoise.ui.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.ai.model.ModelConfiguration
import io.github.lecheeel.tortoise.ai.model.ModelRole
import io.github.lecheeel.tortoise.ai.model.ProviderId
import io.github.lecheeel.tortoise.ai.model.SolveModel
import io.github.lecheeel.tortoise.ai.model.ThinkingDepth
import io.github.lecheeel.tortoise.ai.model.messageRes
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.ui.design.ScreenColumn
import io.github.lecheeel.tortoise.ui.design.NavigationTile
import io.github.lecheeel.tortoise.ui.design.SectionTitle
import io.github.lecheeel.tortoise.ui.settings.SettingToggle
import kotlinx.coroutines.launch

@Composable
internal fun ModelsScreen(
    viewModel: ModelSettingsViewModel,
    preferences: UserPreferences,
    provider: ProviderId?,
    setThinkingDepth: (ThinkingDepth) -> Unit,
    setSolveModel: (SolveModel) -> Unit,
    setSecondaryModelEnabled: (Boolean) -> Unit,
    openProvider: (ProviderId) -> Unit
) {
    val configuration by viewModel.configuration.collectAsStateWithLifecycle()
    val operations by viewModel.operations.collectAsStateWithLifecycle()
    val selectionError by viewModel.selectionError.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf<ModelRole?>(null) }
    var pickingDepth by rememberSaveable { mutableStateOf(false) }
    val overviewScroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    if (provider == null) {
        ScreenColumn(overviewScroll) {
            if (configuration.storageUnavailable) ModelError(stringResource(R.string.model_error_storage))
            selectionError?.let { ModelError(stringResource(it.messageRes())) }
            SectionTitle(stringResource(R.string.models_routes))
            if (configuration.providers.isEmpty()) {
                Text(stringResource(R.string.models_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RoleGroup(configuration) { picking = it }
            SolveOptions(configuration, preferences, setSolveModel, setSecondaryModelEnabled)
            NavigationTile(
                stringResource(R.string.thinking_depth_title),
                stringResource(preferences.thinkingDepth.labelRes()),
                { pickingDepth = true },
                R.drawable.ic_ai
            )
            SectionTitle(stringResource(R.string.models_providers))
            ModelGroup {
                ProviderId.entries.forEachIndexed { index, id ->
                    if (index != 0) ModelRowDivider()
                    val catalog = configuration.providers[id]
                    val caption = when {
                        operations[id] == ProviderOperation.Loading -> stringResource(R.string.models_working)
                        catalog == null -> stringResource(R.string.models_provider_not_connected)
                        !catalog.catalogVerified -> stringResource(R.string.models_provider_unverified)
                        else -> stringResource(R.string.models_provider_count, catalog.models.size)
                    }
                    ModelSettingsRow(
                        title = stringResource(id.labelRes()),
                        caption = caption,
                        leading = { ProviderMark(id) },
                        onClick = { openProvider(id) }
                    )
                }
            }
        }
    } else {
        ProviderDetailsScreen(provider, configuration, operations[provider], preferences, viewModel)
    }

    if (pickingDepth) {
        ThinkingDepthPicker(preferences.thinkingDepth, { pickingDepth = false }, setThinkingDepth)
    }

    picking?.let { role ->
        ModelPicker(
            role = role,
            configuration = configuration,
            onDismiss = { picking = null },
            showProviders = {
                picking = null
                scope.launch { overviewScroll.animateScrollTo(overviewScroll.maxValue) }
            },
            onSelect = { reference ->
                viewModel.select(role, reference)
                picking = null
            }
        )
    }
}

@Composable
private fun SolveOptions(
    configuration: ModelConfiguration,
    preferences: UserPreferences,
    setSolveModel: (SolveModel) -> Unit,
    setSecondaryModelEnabled: (Boolean) -> Unit
) {
    ModelGroup {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.models_solve_title), style = MaterialTheme.typography.titleMedium)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SolveModel.entries.forEachIndexed { index, choice ->
                    SegmentedButton(
                        selected = preferences.solveModel == choice,
                        onClick = { setSolveModel(choice) },
                        shape = SegmentedButtonDefaults.itemShape(index, SolveModel.entries.size)
                    ) {
                        Text(stringResource(when (choice) {
                            SolveModel.PRIMARY -> R.string.models_solve_with_primary
                            SolveModel.QUICK -> R.string.models_solve_with_quick
                        }))
                    }
                }
            }
            if (configuration.assignedModel(preferences.solveModel.role) == null) {
                Text(stringResource(R.string.models_solve_unassigned), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            SettingToggle(
                title = R.string.models_secondary_enabled,
                caption = if (preferences.secondaryModelEnabled && configuration.assignedModel(ModelRole.SECONDARY) == null) {
                    R.string.models_secondary_unassigned
                } else {
                    R.string.models_secondary_enabled_desc
                },
                checked = preferences.secondaryModelEnabled,
                onChange = setSecondaryModelEnabled
            )
        }
    }
}

@Composable
private fun RoleGroup(configuration: ModelConfiguration, onSelect: (ModelRole) -> Unit) {
    ModelGroup {
        ModelRole.entries.forEachIndexed { index, role ->
            if (index != 0) ModelRowDivider()
            val reference = configuration.selections[role]
            val model = reference?.let(configuration::find)
            val selection = if (model == null) {
                stringResource(R.string.models_unassigned)
            } else {
                stringResource(R.string.models_assignment_label, stringResource(reference.provider.labelRes()), model.name)
            }
            ModelSettingsRow(
                title = stringResource(role.labelRes()),
                caption = if (model == null) stringResource(role.descriptionRes()) else selection,
                note = if (model == null) selection else null,
                leading = { RoleIcon(role) },
                onClick = { onSelect(role) }
            )
        }
    }
}

@Composable
private fun ModelGroup(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) { Column { content() } }
}

@Composable
private fun ModelRowDivider() = HorizontalDivider(Modifier.padding(start = 72.dp, end = 16.dp),
    color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun ModelSettingsRow(
    title: String,
    caption: String,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
    note: String? = null
) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), color = Color.Transparent) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            leading()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(caption, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (note != null) Text(note, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
            }
            Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun ModelError(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer
    ) {
        Text(message, Modifier.padding(horizontal = 14.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium)
    }
}
