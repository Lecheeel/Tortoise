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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.permission.PermissionSetupState
import io.github.lecheeel.tortoise.permission.SetupPermission
import io.github.lecheeel.tortoise.permission.XiaomiBackgroundSetting
import io.github.lecheeel.tortoise.permission.isXiaomiDevice
import io.github.lecheeel.tortoise.service.MonitorServiceCommands
import io.github.lecheeel.tortoise.ui.design.PageHeading
import io.github.lecheeel.tortoise.ui.design.Panel
import io.github.lecheeel.tortoise.ui.design.ScreenColumn
import io.github.lecheeel.tortoise.ui.design.SectionTitle
import io.github.lecheeel.tortoise.ui.startup.XiaomiBackgroundActions

@Composable
internal fun PermissionsScreen(
    state: PermissionSetupState,
    required: List<SetupPermission>,
    onRequest: (SetupPermission) -> Boolean,
    onRequestXiaomiSetting: (XiaomiBackgroundSetting) -> Boolean,
    onConfigure: (List<SetupPermission>, (Boolean) -> Unit) -> Unit,
    onRefresh: () -> Unit,
    notify: (Int) -> Unit
) {
    val context = LocalContext.current
    val permissions = state.permissions
    val structuredMode = SetupPermission.ROOT !in required
    fun request(permission: SetupPermission) {
        if (!onRequest(permission)) notify(R.string.permission_setup_settings_unavailable)
    }
    ScreenColumn {
        PageHeading(
            stringResource(R.string.settings_permissions_title),
            stringResource(
                if (structuredMode) R.string.app_home_xposed_setup_caption else R.string.app_home_setup_caption
            )
        )
        Panel {
            PermissionRow(R.string.app_permissions_root, permissions.hasRootAccess, required = !structuredMode)
            PermissionRow(
                R.string.app_permissions_runtime,
                permissions.notificationsGranted,
                action = { request(SetupPermission.NOTIFICATIONS) }
            )
            PermissionRow(
                R.string.app_permissions_accessibility,
                permissions.accessibilityConnected,
                { request(SetupPermission.ACCESSIBILITY) },
                required = !structuredMode,
                explanation = R.string.app_permissions_accessibility_unbound.takeIf {
                    permissions.accessibilityEnabled && !permissions.accessibilityConnected
                }
            )
            PermissionRow(R.string.app_permissions_battery, permissions.ignoringBatteryOptimizations,
                { request(SetupPermission.BATTERY_EXEMPTION) })
            PermissionRow(R.string.app_permissions_background, !permissions.backgroundRestricted,
                { request(SetupPermission.BACKGROUND) })
            PermissionRow(
                R.string.app_permissions_storage,
                permissions.manageExternalStorageGranted,
                { request(SetupPermission.STORAGE) },
                required = !structuredMode
            )
            if (!structuredMode) {
                Button(onClick = {
                    onConfigure(required) { ok ->
                        notify(if (ok) R.string.toast_auto_grant_success else R.string.toast_auto_grant_failed)
                    }
                }, enabled = state.work == null) { Text(stringResource(R.string.button_auto_grant_root)) }
            }
            TextButton(onClick = onRefresh) { Text(stringResource(R.string.button_refresh_status)) }
        }
        if (isXiaomiDevice) {
            Panel {
                XiaomiBackgroundActions(
                    onRequest = onRequestXiaomiSetting,
                    onUnavailable = { notify(R.string.permission_setup_settings_unavailable) },
                    enabled = state.work == null
                )
            }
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
