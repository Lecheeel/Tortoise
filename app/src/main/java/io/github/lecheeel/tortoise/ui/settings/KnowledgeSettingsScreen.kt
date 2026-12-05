package io.github.lecheeel.tortoise.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.ui.design.PageHeading
import io.github.lecheeel.tortoise.ui.design.Panel
import io.github.lecheeel.tortoise.ui.design.ScreenColumn

@Composable
internal fun KnowledgeSettingsScreen(viewModel: SettingsViewModel, prefs: UserPreferences) {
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
