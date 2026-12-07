package io.github.lecheeel.tortoise.ui.startup

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.permission.PermissionSetupState
import io.github.lecheeel.tortoise.permission.SetupPermission
import io.github.lecheeel.tortoise.permission.SetupWork
import io.github.lecheeel.tortoise.permission.XiaomiBackgroundSetting
import io.github.lecheeel.tortoise.ui.settings.reasonRes
import io.github.lecheeel.tortoise.xposed.XposedStatus.Availability

@Composable
internal fun PermissionSetupScreen(
    state: PermissionSetupState,
    required: List<SetupPermission>,
    onConfigure: () -> Unit,
    onCheckFramework: () -> Unit,
    onRequest: (SetupPermission) -> Boolean,
    onRequestXiaomiSetting: (XiaomiBackgroundSetting) -> Boolean,
    onComplete: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val frameworkReady = state.framework == Availability.ACTIVE
    val grantedCount = required.count { it.isGranted(state.permissions) } + if (frameworkReady) 1 else 0
    val total = required.size + 1
    val pending = required.firstOrNull { frameworkReady && !it.isGranted(state.permissions) }
    val automatic = SetupPermission.ROOT in required && !state.attemptedAutomatic
    var settingsUnavailable by rememberSaveable(pending?.name) { mutableStateOf(false) }
    val actionLabel = when {
        state.framework == null -> R.string.permission_setup_checking_framework
        !frameworkReady -> R.string.permission_setup_check_framework
        state.work == SetupWork.CHECKING -> R.string.permission_setup_checking
        state.work == SetupWork.AUTOMATIC -> R.string.permission_setup_configuring
        pending == null -> R.string.permission_setup_enter
        pending == SetupPermission.ROOT -> if (state.rootDenied) R.string.permission_setup_retry_root
            else R.string.permission_setup_check_root
        automatic -> R.string.permission_setup_auto
        else -> pending.action
    }
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                SetupHero(ready = frameworkReady && pending == null)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = pluralStringResource(R.plurals.permission_setup_progress, total, grantedCount, total),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    LinearProgressIndicator(
                        progress = { grantedCount.toFloat() / total },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                        trackColor = colors.surfaceContainerHigh,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )
                }
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant)
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
                        SetupPermissionRow(
                            label = R.string.permission_setup_framework,
                            icon = R.drawable.ic_settings_shortcuts,
                            granted = frameworkReady,
                            instruction = if (frameworkReady) null else
                                state.framework?.reasonRes() ?: R.string.permission_setup_checking_framework
                        )
                        required.forEach { permission ->
                            HorizontalDivider(color = colors.outlineVariant)
                            val instruction = when {
                                permission != pending -> null
                                permission == SetupPermission.ROOT && state.rootDenied -> R.string.permission_setup_root_denied
                                permission != SetupPermission.ROOT && automatic -> R.string.permission_setup_auto_hint
                                else -> permission.instruction
                            }
                            SetupPermissionRow(permission.label, permission.icon, permission.isGranted(state.permissions), instruction)
                        }
                    }
                }
                XiaomiBackgroundActions(
                    onRequest = { setting ->
                        settingsUnavailable = false
                        onRequestXiaomiSetting(setting)
                    },
                    onUnavailable = { settingsUnavailable = true },
                    enabled = state.work == null
                )
            }
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (settingsUnavailable) {
                    Text(
                        text = stringResource(R.string.permission_setup_settings_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
                Button(
                    onClick = {
                        settingsUnavailable = false
                        when {
                            !frameworkReady -> onCheckFramework()
                            pending == null -> onComplete()
                            pending == SetupPermission.ROOT || automatic -> onConfigure()
                            else -> settingsUnavailable = !onRequest(pending)
                        }
                    },
                    enabled = state.work == null && state.framework != null,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                ) {
                    if (state.work != null) {
                        CircularProgressIndicator(Modifier.padding(end = 10.dp).size(16.dp),
                            color = colors.onSurfaceVariant, strokeWidth = 2.dp)
                    }
                    Text(stringResource(actionLabel), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun SetupHero(ready: Boolean) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF153F32), Color(0xFF295B48))))
            .padding(start = 20.dp, end = 10.dp, top = 20.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(if (ready) R.string.permission_setup_ready else R.string.permission_setup_title),
                style = MaterialTheme.typography.headlineMedium,
                color = Color(0xFFF4F7ED),
                modifier = Modifier.semantics { heading() }
            )
            Text(
                stringResource(if (ready) R.string.permission_setup_ready_hint else R.string.permission_setup_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFD9E8DB)
            )
        }
        Image(painterResource(R.drawable.ic_setup_hero), null, Modifier.size(96.dp))
    }
}

@Composable
private fun SetupPermissionRow(
    @StringRes label: Int,
    @DrawableRes icon: Int,
    granted: Boolean,
    @StringRes instruction: Int?
) {
    val colors = MaterialTheme.colorScheme
    val status = stringResource(when {
        granted -> R.string.app_permissions_granted
        instruction != null -> R.string.permission_setup_current
        else -> R.string.permission_setup_pending
    })
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { stateDescription = status }
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val highlighted = granted || instruction != null
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp))
                .background(if (highlighted) colors.primaryContainer else colors.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(painterResource(icon), null, Modifier.size(19.dp),
                tint = if (highlighted) colors.onPrimaryContainer else colors.onSurfaceVariant)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            if (instruction != null) {
                Text(stringResource(instruction), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        if (granted) {
            Icon(painterResource(R.drawable.ic_setup_check), null, Modifier.size(20.dp), tint = colors.primary)
        } else if (instruction != null) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(colors.primary))
        }
    }
}

private val SetupPermission.label: Int
    @StringRes get() = when (this) {
        SetupPermission.ROOT -> R.string.app_permissions_root
        SetupPermission.NOTIFICATIONS -> R.string.app_permissions_runtime
        SetupPermission.ACCESSIBILITY -> R.string.app_permissions_accessibility
        SetupPermission.STORAGE -> R.string.app_permissions_storage
        SetupPermission.BATTERY_EXEMPTION -> R.string.app_permissions_battery
        SetupPermission.BACKGROUND -> R.string.app_permissions_background
    }

private val SetupPermission.instruction: Int
    @StringRes get() = when (this) {
        SetupPermission.ROOT -> R.string.permission_setup_root_hint
        SetupPermission.NOTIFICATIONS -> R.string.permission_setup_notifications_hint
        SetupPermission.ACCESSIBILITY -> R.string.permission_setup_accessibility_hint
        SetupPermission.STORAGE -> R.string.permission_setup_storage_hint
        SetupPermission.BATTERY_EXEMPTION -> R.string.permission_setup_battery_hint
        SetupPermission.BACKGROUND -> R.string.permission_setup_background_hint
    }

private val SetupPermission.action: Int
    @StringRes get() = when (this) {
        SetupPermission.ROOT -> R.string.permission_setup_check_root
        SetupPermission.NOTIFICATIONS -> R.string.permission_setup_allow_notifications
        SetupPermission.ACCESSIBILITY -> R.string.permission_setup_open_accessibility
        SetupPermission.STORAGE -> R.string.permission_setup_open_storage
        SetupPermission.BATTERY_EXEMPTION -> R.string.permission_setup_request_battery_exemption
        SetupPermission.BACKGROUND -> R.string.permission_setup_open_background
    }

private val SetupPermission.icon: Int
    @DrawableRes get() = when (this) {
        SetupPermission.ROOT -> R.drawable.ic_setup_root
        SetupPermission.NOTIFICATIONS -> R.drawable.ic_setup_notification
        SetupPermission.ACCESSIBILITY -> R.drawable.ic_setup_accessibility
        SetupPermission.STORAGE -> R.drawable.ic_setup_storage
        SetupPermission.BATTERY_EXEMPTION -> R.drawable.ic_setup_battery
        SetupPermission.BACKGROUND -> R.drawable.ic_setup_background
    }
