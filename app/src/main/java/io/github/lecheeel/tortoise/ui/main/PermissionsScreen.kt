package io.github.lecheeel.tortoise.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.permission.PermissionManager
import io.github.lecheeel.tortoise.permission.PermissionState
import io.github.lecheeel.tortoise.data.settings.StructuredFillMode
import io.github.lecheeel.tortoise.data.settings.VolumeInputMode
import io.github.lecheeel.tortoise.service.MonitorServiceCommands
import io.github.lecheeel.tortoise.ui.design.PageHeading
import io.github.lecheeel.tortoise.ui.design.Panel
import io.github.lecheeel.tortoise.ui.design.ScreenColumn
import io.github.lecheeel.tortoise.ui.design.SectionTitle

@Composable
internal fun PermissionsScreen(
    state: PermissionState?,
    inputMode: VolumeInputMode,
    fillMode: StructuredFillMode,
    manager: PermissionManager,
    onUpdate: (PermissionState) -> Unit,
    notify: (Int) -> Unit
) {
    var granting by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val structuredMode = inputMode == VolumeInputMode.XPOSED && fillMode == StructuredFillMode.XPOSED
    ScreenColumn {
        PageHeading(
            stringResource(R.string.settings_permissions_title),
            stringResource(
                if (structuredMode) R.string.app_home_xposed_setup_caption else R.string.app_home_setup_caption
            )
        )
        Panel {
            PermissionRow(R.string.app_permissions_root, state?.hasRootAccess, required = !structuredMode)
            PermissionRow(
                R.string.app_permissions_runtime,
                state?.runtimePermissionsGranted,
                action = { manager.ensureCriticalPermissions(onUpdate) }
            )
            PermissionRow(
                R.string.app_permissions_accessibility,
                state?.accessibilityConnected,
                manager::openAccessibilitySettings,
                required = !structuredMode,
                explanation = R.string.app_permissions_accessibility_unbound.takeIf {
                    state?.accessibilityEnabled == true && !state.accessibilityConnected
                }
            )
            PermissionRow(R.string.app_permissions_battery, state?.ignoringBatteryOptimizations, manager::requestBatteryOptimizationExemption)
            PermissionRow(
                R.string.app_permissions_storage,
                state?.manageExternalStorageGranted,
                manager::requestAllFilesAccess,
                required = !structuredMode
            )
            Button(onClick = {
                granting = true
                manager.autoGrantAllPermissionsWithRoot { ok ->
                    granting = false
                    manager.refreshState(onUpdate)
                    notify(if (ok) R.string.toast_auto_grant_success else R.string.toast_auto_grant_failed)
                }
            }, enabled = !granting) { Text(stringResource(R.string.button_auto_grant_root)) }
            TextButton(onClick = { manager.refreshState(onUpdate) }) { Text(stringResource(R.string.button_refresh_status)) }
        }
        SectionTitle(stringResource(R.string.app_home_monitoring))
        Panel {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { MonitorServiceCommands.startService(context) }) {
                    Text(stringResource(R.string.button_start_service))
                }
                OutlinedButton(onClick = { MonitorServiceCommands.stopService(context) }) {
                    Text(stringResource(R.string.button_stop_service))
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    label: Int,
    granted: Boolean?,
    action: (() -> Unit)? = null,
    required: Boolean = true,
    explanation: Int? = null
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(explanation ?: when {
                granted == true -> R.string.app_permissions_granted
                !required -> R.string.app_permissions_optional
                granted == false -> R.string.app_permissions_required
                else -> R.string.app_permissions_checking
            }), color = if (granted == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (action != null) TextButton(onClick = action) {
            Text(stringResource(R.string.app_permissions_action))
        }
    }
}
