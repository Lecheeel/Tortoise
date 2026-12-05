package io.github.lecheeel.tortoise.ui.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.ai.model.ProviderCatalog
import io.github.lecheeel.tortoise.ai.model.ProviderFailure
import io.github.lecheeel.tortoise.ai.model.ProviderId
import io.github.lecheeel.tortoise.ai.model.VisionSupport
import io.github.lecheeel.tortoise.ai.model.messageRes

private const val QWEN_INTERNATIONAL_URL = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1"

@Composable
internal fun ProviderConnectionDialog(
    provider: ProviderId,
    catalog: ProviderCatalog?,
    operation: ProviderOperation?,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean) -> Unit
) {
    var address by rememberSaveable(provider) { mutableStateOf(catalog?.url ?: provider.defaultUrl) }
    val key = remember(provider) { TextFieldState() }
    val busy = operation == ProviderOperation.Loading
    val addressChanged = catalog?.url != address.trim().trimEnd('/')
    val canSubmit = !busy && address.isNotBlank() && (key.text.isNotBlank() || !addressChanged)
    val canSaveManually = operation is ProviderOperation.Failed && operation.failure in listOf(
        ProviderFailure.UNSUPPORTED, ProviderFailure.NO_MODELS, ProviderFailure.RESPONSE
    )

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(
        dismissOnClickOutside = !busy, dismissOnBackPress = !busy, securePolicy = SecureFlagPolicy.SecureOn
    )) {
        Surface(shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(provider.labelRes()), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.models_key_storage), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (provider == ProviderId.QWEN) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(address == provider.defaultUrl, onClick = { address = provider.defaultUrl }, enabled = !busy,
                            label = { Text(stringResource(R.string.models_qwen_mainland)) })
                        FilterChip(address == QWEN_INTERNATIONAL_URL, onClick = { address = QWEN_INTERNATIONAL_URL }, enabled = !busy,
                            label = { Text(stringResource(R.string.models_qwen_international)) })
                    }
                }
                if (provider == ProviderId.CUSTOM || provider == ProviderId.QWEN) {
                    OutlinedTextField(address, { address = it }, modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
                        label = { Text(stringResource(R.string.models_endpoint)) },
                        supportingText = { Text(stringResource(R.string.models_endpoint_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                }
                OutlinedSecureTextField(
                    state = key, modifier = Modifier.fillMaxWidth(), enabled = !busy,
                    label = { Text(stringResource(R.string.models_api_key)) },
                    supportingText = if (catalog == null) null else {
                        { Text(stringResource(if (addressChanged) R.string.models_key_new_address else R.string.models_key_hint)) }
                    },
                    textObfuscationMode = TextObfuscationMode.Hidden
                )
                if (busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(stringResource(R.string.models_provider_loading))
                }
                if (operation is ProviderOperation.Failed) ModelError(stringResource(operation.failure.messageRes()))
                Button(onClick = { onSave(address, key.text.toString(), true) }, enabled = canSubmit, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.models_connect))
                }
                if (canSaveManually) TextButton(onClick = { onSave(address, key.text.toString(), false) }, enabled = canSubmit) {
                    Text(stringResource(R.string.models_save_without_catalog))
                }
                TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.app_cancel)) }
            }
        }
    }
}

@Composable
internal fun ManualModelDialog(
    operation: ProviderOperation?,
    onDismiss: () -> Unit,
    onSave: (String, VisionSupport) -> Unit
) {
    var id by rememberSaveable { mutableStateOf("") }
    var vision by rememberSaveable { mutableStateOf(VisionSupport.UNKNOWN) }
    val busy = operation == ProviderOperation.Loading
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.models_add_manual)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(id, { id = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy,
                    label = { Text(stringResource(R.string.models_model_id)) },
                    supportingText = { Text(stringResource(R.string.models_model_id_hint)) })
                Text(stringResource(R.string.models_input_capability), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    for (option in listOf(VisionSupport.UNKNOWN, VisionSupport.YES, VisionSupport.NO)) {
                        FilterChip(selected = vision == option, onClick = { vision = option }, enabled = !busy,
                            label = { Text(stringResource(option.labelRes())) })
                    }
                }
                if (operation is ProviderOperation.Failed) ModelError(stringResource(operation.failure.messageRes()))
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(id, vision) }, enabled = id.isNotBlank() && !busy) {
                Text(stringResource(R.string.models_add_model_action))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.app_cancel)) } }
    )
}
