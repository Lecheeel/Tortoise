package io.github.lecheeel.tortoise.ui.main

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.ai.model.ModelConfiguration
import io.github.lecheeel.tortoise.data.results.AiResult
import io.github.lecheeel.tortoise.data.settings.StructuredFillMode
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.data.settings.VolumeInputMode
import io.github.lecheeel.tortoise.permission.PermissionState
import io.github.lecheeel.tortoise.service.MonitorServiceCommands
import io.github.lecheeel.tortoise.service.VolumeKeyMonitorService
import io.github.lecheeel.tortoise.ui.AppPage
import io.github.lecheeel.tortoise.ui.design.NavigationTile
import io.github.lecheeel.tortoise.ui.design.Panel
import io.github.lecheeel.tortoise.ui.design.ScreenColumn
import io.github.lecheeel.tortoise.ui.design.SectionTitle
import io.github.lecheeel.tortoise.ui.models.iconRes
import io.github.lecheeel.tortoise.ui.models.labelRes

@Composable
internal fun HomeScreen(
    permissions: PermissionState?,
    preferences: UserPreferences,
    models: ModelConfiguration,
    answer: AiResult?,
    navigate: (AppPage) -> Unit
) {
    val xposedStructuredMode = preferences.volumeInputMode == VolumeInputMode.XPOSED &&
        preferences.structuredFillMode == StructuredFillMode.XPOSED
    val ready = permissions?.isReadyForMonitoring(preferences.volumeInputMode, preferences.structuredFillMode) == true
    val role = preferences.solveModel.role
    val ref = models.selections[role]
    val model = ref?.let(models::find)
    val needsModel = ready && model == null
    ScreenColumn {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF153F32), Color(0xFF295B48))))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Text(stringResource(when {
                !ready -> R.string.app_home_setup
                needsModel -> R.string.models_unassigned
                else -> R.string.app_home_ready
            }),
                style = MaterialTheme.typography.headlineMedium, color = Color(0xFFF4F7ED))
            Text(stringResource(when {
                !ready -> if (xposedStructuredMode) R.string.app_home_xposed_setup_caption else R.string.app_home_setup_caption
                needsModel -> preferences.solveModel.requiredMessageRes
                else -> if (xposedStructuredMode) R.string.app_home_xposed_ready_caption else R.string.app_home_ready_caption
            }),
                style = MaterialTheme.typography.bodyLarge, color = Color(0xFFD9E8DB))
            Button(
                onClick = { navigate(if (needsModel) AppPage.MODELS else AppPage.PERMISSIONS) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFECE3C7), contentColor = Color(0xFF183C2D))
            ) {
                Text(stringResource(if (needsModel) R.string.app_home_models else R.string.button_manage_permissions))
            }
        }

        ServiceShortcuts()

        SectionTitle(stringResource(R.string.app_home_models))
        val modelDescription = if (ref != null && model != null) {
            "${stringResource(ref.provider.labelRes())} · ${model.name}"
        } else stringResource(preferences.solveModel.requiredMessageRes)
        NavigationTile(stringResource(role.labelRes()), modelDescription, { navigate(AppPage.MODELS) }, role.iconRes())
        NavigationTile(stringResource(R.string.app_home_shortcuts), stringResource(R.string.settings_volume_shortcuts_desc),
            { navigate(AppPage.SHORTCUTS) }, R.drawable.ic_settings_shortcuts)

        SectionTitle(stringResource(R.string.app_home_recent))
        NavigationTile(stringResource(R.string.app_home_history), answer?.answer?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.app_results_empty_desc), { navigate(AppPage.RESULTS) }, mark = "↗")
    }
}

@Composable
private fun ServiceShortcuts() {
    val running by VolumeKeyMonitorService.isRunning.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val palette = MaterialTheme.colorScheme
    val statusBackground by animateColorAsState(if (running) palette.primaryContainer else palette.surfaceContainerHigh)
    val statusForeground by animateColorAsState(if (running) palette.onPrimaryContainer else palette.onSurfaceVariant)
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.app_home_monitoring), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Surface(shape = RoundedCornerShape(50), color = statusBackground, contentColor = statusForeground) {
                Crossfade(running, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)) { active ->
                    Text(stringResource(if (active) R.string.app_service_running else R.string.app_service_stopped),
                        style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { MonitorServiceCommands.startService(context) }, enabled = !running, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.button_start_service))
            }
            OutlinedButton(onClick = { MonitorServiceCommands.stopService(context) }, enabled = running, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.button_stop_service))
            }
        }
    }
}
