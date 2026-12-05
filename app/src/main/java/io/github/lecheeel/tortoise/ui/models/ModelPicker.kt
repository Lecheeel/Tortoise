package io.github.lecheeel.tortoise.ui.models

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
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
import io.github.lecheeel.tortoise.ai.model.ProviderId
import io.github.lecheeel.tortoise.ai.model.VisionSupport
import io.github.lecheeel.tortoise.ai.model.canFill
import io.github.lecheeel.tortoise.ui.design.AppIcon

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModelPicker(
    role: ModelRole,
    configuration: ModelConfiguration,
    onDismiss: () -> Unit,
    showProviders: () -> Unit,
    onSelect: (ModelReference?) -> Unit
) {
    var query by rememberSaveable(role) { mutableStateOf("") }
    var filter by rememberSaveable(role) { mutableStateOf<ProviderId?>(null) }
    var verifiedOnly by rememberSaveable(role) { mutableStateOf(false) }
    val selected = configuration.selections[role]
    val screenshotRole = role != ModelRole.SECONDARY
    val entries = remember(configuration, role, query, filter, verifiedOnly) {
        configuration.providers.asSequence()
            .filter { (provider, _) -> filter == null || provider == filter }
            .flatMap { (provider, catalog) -> catalog.models.asSequence()
                .filter { it.canFill(role) && it.matches(query) && (!verifiedOnly || it.vision == VisionSupport.YES) }
                .map { ModelReference(provider, it.id) to it }
            }.sortedWith(compareBy<Pair<ModelReference, CatalogModel>>(
                { it.first != selected },
                { screenshotRole && it.second.vision != VisionSupport.YES },
                { it.first.provider.ordinal },
                { it.second.name.lowercase() }
            )).toList()
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 680.dp).imePadding().padding(horizontal = 20.dp).padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RoleIcon(role)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(role.labelRes()), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(role.descriptionRes()), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (configuration.providers.values.none { it.models.isNotEmpty() }) {
                Text(stringResource(R.string.models_connect_first), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = showProviders) { Text(stringResource(R.string.models_manage_providers)) }
            } else {
                ModelSearch(query, { query = it })
                if (configuration.providers.size > 1) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = filter == null, onClick = { filter = null },
                            label = { Text(stringResource(R.string.models_all_providers)) })
                        ProviderId.entries.filter(configuration.providers::containsKey).forEach { provider ->
                            FilterChip(selected = filter == provider, onClick = { filter = provider },
                                label = { Text(stringResource(provider.labelRes())) })
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.models_matching_count, entries.size),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (screenshotRole) FilterChip(selected = verifiedOnly, onClick = { verifiedOnly = !verifiedOnly },
                        label = { Text(stringResource(R.string.models_only_vision)) })
                }
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    if (role != ModelRole.PRIMARY) item {
                        ListItem(onClick = { onSelect(null) }, leadingContent = {
                            RadioButton(selected = selected == null, onClick = null)
                        }) { Text(stringResource(R.string.models_disabled)) }
                    }
                    if (entries.isEmpty()) item {
                        Text(stringResource(R.string.models_filter_empty), Modifier.padding(vertical = 14.dp))
                    }
                    items(entries, key = { (ref, _) -> "${ref.provider}:${ref.modelId}" }) { (ref, model) ->
                        val details = stringResource(R.string.models_assignment_label,
                            stringResource(ref.provider.labelRes()), stringResource(model.vision.labelRes()))
                        ListItem(onClick = { onSelect(ref) }, supportingContent = {
                            ModelDetails(model, details)
                        }, leadingContent = { RadioButton(selected = ref == selected, onClick = null) }) {
                            Text(model.name)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ModelSearch(query: String, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query, onValueChange = onQueryChange, modifier = Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(stringResource(R.string.models_search)) },
        leadingIcon = { AppIcon(R.drawable.ic_model_search) },
        trailingIcon = if (query.isBlank()) null else {
            { TextButton(onClick = { onQueryChange("") }) { Text(stringResource(R.string.models_clear_search)) } }
        }
    )
}

internal fun CatalogModel.matches(query: String): Boolean = query.trim().let {
    id.contains(it, ignoreCase = true) || name.contains(it, ignoreCase = true)
}

@Composable
internal fun ModelDetails(model: CatalogModel, description: String) {
    Column {
        Text(description)
        if (model.name != model.id) Text(model.id)
        if (model.manual) Text(stringResource(R.string.models_manual_badge), color = MaterialTheme.colorScheme.primary)
    }
}
