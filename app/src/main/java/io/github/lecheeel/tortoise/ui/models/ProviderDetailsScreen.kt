package io.github.lecheeel.tortoise.ui.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.ai.model.CatalogModel
import io.github.lecheeel.tortoise.ai.model.ModelConfiguration
import io.github.lecheeel.tortoise.ai.model.ModelReference
import io.github.lecheeel.tortoise.ai.model.ModelRole
import io.github.lecheeel.tortoise.ai.model.ProviderCatalog
import io.github.lecheeel.tortoise.ai.model.ProviderId
import io.github.lecheeel.tortoise.ai.model.VisionSupport
import io.github.lecheeel.tortoise.ai.model.canFill
import io.github.lecheeel.tortoise.ai.model.messageRes
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.ui.design.Panel
import io.github.lecheeel.tortoise.ui.design.SectionTitle

@Composable
internal fun ProviderDetailsScreen(
    provider: ProviderId,
    configuration: ModelConfiguration,
    operation: ProviderOperation?,
    preferences: UserPreferences,
    viewModel: ModelSettingsViewModel
) {
    val catalog = configuration.providers[provider]
    val busy = operation == ProviderOperation.Loading
    var editing by rememberSaveable(provider) { mutableStateOf(false) }
    var adding by rememberSaveable(provider) { mutableStateOf(false) }
    var confirmingDisconnect by rememberSaveable(provider) { mutableStateOf(false) }
    var selectedId by rememberSaveable(provider) { mutableStateOf<String?>(null) }
    var removeId by rememberSaveable(provider) { mutableStateOf<String?>(null) }
    var query by rememberSaveable(provider) { mutableStateOf("") }
    var visionOnly by rememberSaveable(provider) { mutableStateOf(true) }
    val filtered = remember(catalog, query, visionOnly) {
        catalog?.models.orEmpty()
            .filter { it.matches(query) && (!visionOnly || it.vision == VisionSupport.YES) }
            .sortedBy { it.name.lowercase() }
    }

    LaunchedEffect(operation) {
        if (operation is ProviderOperation.Success) when (operation.change) {
            ProviderChange.CONNECTION -> editing = false
            ProviderChange.MANUAL_MODEL -> adding = false
            else -> Unit
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 660.dp).fillMaxWidth(),
            contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ConnectionPanel(provider, catalog, operation, busy,
                    edit = {
                        viewModel.resetFeedback(provider)
                        editing = true
                    }, refresh = { viewModel.refresh(provider, preferences) })
            }
            if (catalog != null) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle(stringResource(R.string.models_catalog_title))
                        TextButton(onClick = {
                            viewModel.resetFeedback(provider)
                            adding = true
                        }, enabled = !busy) { Text(stringResource(R.string.models_add_manual)) }
                    }
                }
                if (catalog.models.isEmpty()) {
                    item { Text(stringResource(R.string.models_catalog_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                    item { ModelSearch(query, { query = it }) }
                    item {
                        FilterChip(selected = visionOnly, onClick = { visionOnly = !visionOnly },
                            label = { Text(stringResource(R.string.models_only_vision)) })
                    }
                    item {
                        Text(stringResource(R.string.models_matching_count, filtered.size), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge)
                    }
                    if (filtered.isEmpty()) item { Text(stringResource(R.string.models_filter_empty)) }
                    items(filtered, key = { it.id }) { model ->
                        val ref = ModelReference(provider, model.id)
                        val roles = ModelRole.entries.filter { configuration.selections[it] == ref }
                        ListItem(onClick = { selectedId = model.id }, enabled = !busy, supportingContent = {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ModelDetails(model, stringResource(model.vision.labelRes()))
                                if (roles.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        roles.forEach { role ->
                                            Text(
                                                stringResource(role.labelRes()),
                                                color = MaterialTheme.colorScheme.primary,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                }
                            }
                        }) { Text(model.name) }
                    }
                }
                item {
                    TextButton(onClick = { confirmingDisconnect = true }, enabled = !busy) {
                        Text(stringResource(R.string.models_disconnect), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (editing) ProviderConnectionDialog(provider, catalog, operation, onDismiss = { editing = false }) { address, key, fetch ->
        viewModel.connect(provider, address, key, preferences, fetch)
    }
    if (adding) ManualModelDialog(operation, onDismiss = { adding = false }) { id, vision ->
        viewModel.addModel(provider, id, vision)
    }
    if (confirmingDisconnect) ConfirmModelAction(
        title = stringResource(R.string.models_disconnect), caption = stringResource(R.string.models_disconnect_desc),
        onDismiss = { confirmingDisconnect = false }, onRemove = {
            confirmingDisconnect = false
            viewModel.disconnect(provider)
        }
    )
    selectedId?.let { id ->
        catalog?.models?.find { it.id == id }?.let { model ->
            val ref = ModelReference(provider, model.id)
            ModelAssignmentDialog(model, ref, configuration, onDismiss = { selectedId = null }, onSelect = { role ->
                viewModel.select(role, ref)
                selectedId = null
            }, onRemove = {
                selectedId = null
                removeId = model.id
            })
        }
    }
    removeId?.let { id ->
        ConfirmModelAction(stringResource(R.string.models_remove_model), stringResource(R.string.models_remove_model_desc, id),
            onDismiss = { removeId = null }, onRemove = {
                viewModel.removeModel(ModelReference(provider, id))
                removeId = null
            })
    }
}

@Composable
private fun ConnectionPanel(
    provider: ProviderId,
    catalog: ProviderCatalog?,
    operation: ProviderOperation?,
    busy: Boolean,
    edit: () -> Unit,
    refresh: () -> Unit
) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ProviderMark(provider)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.models_connection_title), style = MaterialTheme.typography.titleMedium)
                val status = when {
                    catalog == null -> R.string.models_provider_not_connected
                    !catalog.catalogVerified -> R.string.models_provider_unverified
                    else -> R.string.models_provider_connected
                }
                Text(stringResource(status), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            }
        }
        val endpoint = catalog?.url ?: provider.defaultUrl
        if (endpoint.isNotBlank()) Text(endpoint, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (catalog == null) Text(stringResource(R.string.models_key_new), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.models_working), style = MaterialTheme.typography.bodyMedium)
        }
        if (operation is ProviderOperation.Failed) ModelError(stringResource(operation.failure.messageRes()))
        if (operation == ProviderOperation.Success(ProviderChange.REFRESH)) {
            Text(stringResource(R.string.models_catalog_refreshed), color = MaterialTheme.colorScheme.primary)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Button(onClick = edit, enabled = !busy) {
                Text(stringResource(if (catalog == null) R.string.models_configure_connection else R.string.models_edit_connection))
            }
            if (catalog != null) {
                OutlinedButton(onClick = refresh, enabled = !busy) { Text(stringResource(R.string.models_refresh)) }
            }
        }
    }
}

@Composable
private fun ModelAssignmentDialog(
    model: CatalogModel,
    reference: ModelReference,
    configuration: ModelConfiguration,
    onDismiss: () -> Unit,
    onSelect: (ModelRole) -> Unit,
    onRemove: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(model.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ModelDetails(model, stringResource(model.vision.labelRes()))
                ModelRole.entries.forEach { role ->
                    val selected = configuration.selections[role] == reference
                    ListItem(onClick = { onSelect(role) }, enabled = model.canFill(role), leadingContent = { RoleIcon(role) },
                        supportingContent = if (selected) {
                            { Text(stringResource(R.string.models_current_role)) }
                        } else null) { Text(stringResource(role.labelRes())) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.button_close)) } },
        dismissButton = if (model.manual) {
            { TextButton(onClick = onRemove) { Text(stringResource(R.string.models_remove_model)) } }
        } else null
    )
}

@Composable
private fun ConfirmModelAction(title: String, caption: String, onDismiss: () -> Unit, onRemove: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(caption) },
        confirmButton = { TextButton(onClick = onRemove) { Text(stringResource(R.string.app_remove)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.app_cancel)) } }
    )
}
