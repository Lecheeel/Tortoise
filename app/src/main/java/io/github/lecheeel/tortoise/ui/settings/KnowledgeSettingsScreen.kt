package io.github.lecheeel.tortoise.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ListItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.data.knowledge.KnowledgeType
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.ui.design.PageHeading
import io.github.lecheeel.tortoise.ui.design.Panel
import io.github.lecheeel.tortoise.ui.design.ScreenColumn

@Composable
internal fun KnowledgeSettingsScreen(viewModel: SettingsViewModel, prefs: UserPreferences) {
    val state by viewModel.uploadState.collectAsStateWithLifecycle()
    val files by viewModel.knowledgeFiles.collectAsStateWithLifecycle()
    val loading = state == SettingsViewModel.UploadState.Uploading
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), viewModel::uploadFiles)
    LaunchedEffect(viewModel) { viewModel.loadKnowledgeFiles() }
    ScreenColumn {
        PageHeading(stringResource(R.string.settings_category_knowledge_title), stringResource(R.string.knowledge_files_description))
        Panel {
            Button(onClick = { picker.launch(arrayOf("text/plain", "image/*", "application/pdf")) }, enabled = !loading) {
                Text(stringResource(R.string.knowledge_files_add))
            }
            when (val current = state) {
                SettingsViewModel.UploadState.Uploading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                SettingsViewModel.UploadState.Error -> Text(
                    stringResource(R.string.knowledge_files_unavailable), color = MaterialTheme.colorScheme.error
                )
                is SettingsViewModel.UploadState.ImportFailed -> Text(
                    stringResource(R.string.knowledge_files_failed, current.count), color = MaterialTheme.colorScheme.error
                )
                SettingsViewModel.UploadState.Idle -> Unit
            }
            if (files.isEmpty() && prefs.knowledgeBase == null && !loading) {
                Text(stringResource(R.string.no_file_uploaded), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            prefs.knowledgeBase?.let { text ->
                KnowledgeFileRow(
                    stringResource(R.string.knowledge_files_previous_text),
                    stringResource(R.string.app_settings_imported, text.length), loading, viewModel::clearUploadedFile
                )
            }
            files.forEach { file ->
                val kind = when (file.type) {
                    KnowledgeType.TEXT -> R.string.knowledge_files_text
                    KnowledgeType.IMAGE -> R.string.knowledge_files_image
                    KnowledgeType.PDF -> R.string.knowledge_files_pdf
                }
                KnowledgeFileRow(file.name, stringResource(kind), loading) { viewModel.removeKnowledgeFile(file.id) }
            }
        }
    }
}

@Composable
private fun KnowledgeFileRow(name: String, kind: String, loading: Boolean, onRemove: () -> Unit) {
    ListItem(
        supportingContent = { Text(kind) },
        trailingContent = { TextButton(onClick = onRemove, enabled = !loading) { Text(stringResource(R.string.app_remove)) } }
    ) { Text(name) }
}
