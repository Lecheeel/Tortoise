package io.github.lecheeel.tortoise.ui.main

import android.content.ClipData
import android.content.ClipboardManager
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.data.results.AiResult
import io.github.lecheeel.tortoise.core.question.QuestionProtocol
import io.github.lecheeel.tortoise.ui.MainSharedViewModel
import io.github.lecheeel.tortoise.ui.design.NavigationTile
import io.github.lecheeel.tortoise.ui.design.PageHeading
import io.github.lecheeel.tortoise.ui.design.Panel
import io.github.lecheeel.tortoise.ui.design.ScreenColumn
import io.github.lecheeel.tortoise.ui.design.SectionTitle
import java.util.Date

@Composable
internal fun ResultsScreen(
    viewModel: MainSharedViewModel,
    notify: (Int) -> Unit,
    primaryModelReady: Boolean
) {
    val latest by viewModel.latestResult.collectAsStateWithLifecycle()
    val problem by viewModel.latestError.collectAsStateWithLifecycle()
    val history by viewModel.resultHistory.collectAsStateWithLifecycle()
    var selectedTimestamp by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedPath by rememberSaveable { mutableStateOf<String?>(null) }
    var showScreenshot by rememberSaveable { mutableStateOf(false) }
    val selected = history.firstOrNull { it.timestamp == selectedTimestamp && it.screenshotPath == selectedPath }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val copyLabel = stringResource(R.string.app_copy_answer)
    val copy: (String) -> Unit = { answer ->
        val ok = runCatching {
            val clipboard = requireNotNull(context.getSystemService(ClipboardManager::class.java))
            clipboard.setPrimaryClip(ClipData.newPlainText(copyLabel, answer))
        }.isSuccess
        notify(if (ok) R.string.toast_ai_copied else R.string.toast_ai_copy_failed)
    }
    ScreenColumn {
        PageHeading(stringResource(R.string.label_ai_latest))
        problem?.takeUnless { primaryModelReady && it == stringResource(R.string.model_error_primary_required) }
            ?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Panel {
            val result = latest
            if (result != null) {
                SelectionContainer { Text(result.answer.ifBlank { stringResource(R.string.notification_ai_empty_answer_text) },
                    style = MaterialTheme.typography.bodyLarge) }
                FillReceiptLine(result)
                Text(formatTime(result.timestamp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { copy(result.answer) }, enabled = result.answer.isNotBlank()) {
                        Text(stringResource(R.string.app_copy_answer))
                    }
                    TextButton(onClick = viewModel::clearLatestResult) { Text(stringResource(R.string.button_clear_latest)) }
                }
            } else {
                Text(stringResource(R.string.ai_results_placeholder), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.app_results_empty_desc), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SectionTitle(stringResource(R.string.label_ai_history))
            if (history.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) { Text(stringResource(R.string.button_clear_history)) }
            }
        }
        if (history.isEmpty()) Text(stringResource(R.string.text_history_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        for (entry in history) {
            NavigationTile(formatTime(entry.timestamp), entry.answer.ifBlank { stringResource(R.string.notification_ai_empty_answer_text) },
                onClick = {
                    selectedTimestamp = entry.timestamp
                    selectedPath = entry.screenshotPath
                    showScreenshot = false
                })
        }
    }
    selected?.let { entry ->
        if (showScreenshot) {
            HistoryScreenshot(entry.screenshotPath, onClose = { showScreenshot = false })
        } else {
            AlertDialog(
                onDismissRequest = { selectedTimestamp = null },
                title = { Text(formatTime(entry.timestamp)) },
                text = {
                    Column(
                        Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (entry.screenshotPath.isNotBlank()) {
                            HistoryScreenshotPreview(entry.screenshotPath) { showScreenshot = true }
                        } else {
                            Text(stringResource(R.string.history_screenshot_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        SelectionContainer { Text(entry.answer) }
                        FillReceiptLine(entry)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { copy(entry.answer) }, enabled = entry.answer.isNotBlank()) {
                        Text(stringResource(R.string.app_copy_answer))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { selectedTimestamp = null }) { Text(stringResource(R.string.button_close)) }
                }
            )
        }
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text(stringResource(R.string.button_clear_history)) },
        text = { Text(stringResource(R.string.app_history_clear_confirm)) },
        confirmButton = { TextButton(onClick = {
            viewModel.clearHistory()
            confirmClear = false
            notify(R.string.toast_history_cleared)
        }) { Text(stringResource(R.string.button_clear_history)) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.app_cancel)) } }
    )
}

@Composable
private fun FillReceiptLine(result: AiResult) {
    val receipt = remember(result.fillReceiptJson) {
        result.fillReceiptJson?.let { runCatching { QuestionProtocol.decodeReceipt(it) }.getOrNull() }
    } ?: return
    Text(
        stringResource(
            R.string.app_fill_receipt_summary,
            receipt.applied,
            receipt.attempted,
            receipt.verified
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (receipt.failures.isNotEmpty()) {
        Text(
            stringResource(R.string.app_fill_receipt_failures, receipt.failures.size),
            color = MaterialTheme.colorScheme.error
        )
    }
}

@Composable
private fun formatTime(timestamp: Long): String {
    val context = LocalContext.current
    return remember(context, timestamp) {
        val date = Date(timestamp)
        "${DateFormat.getMediumDateFormat(context).format(date)} · ${DateFormat.getTimeFormat(context).format(date)}"
    }
}
