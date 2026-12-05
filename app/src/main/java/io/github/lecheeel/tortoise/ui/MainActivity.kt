package io.github.lecheeel.tortoise.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.lecheeel.tortoise.permission.PermissionManager
import io.github.lecheeel.tortoise.permission.PermissionState
import io.github.lecheeel.tortoise.service.MonitorServiceCommands
import io.github.lecheeel.tortoise.ui.design.TortoiseTheme
import io.github.lecheeel.tortoise.ui.models.ModelSettingsViewModel
import io.github.lecheeel.tortoise.ui.settings.SettingsViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine

class MainActivity : ComponentActivity() {
    private lateinit var permissionManager: PermissionManager
    private val shared: MainSharedViewModel by viewModels()
    private val settings: SettingsViewModel by viewModels()
    private val models: ModelSettingsViewModel by viewModels()
    private val autoGrantPrefs by lazy {
        getSharedPreferences("auto_grant_status", Context.MODE_PRIVATE)
    }
    private var startedForCurrentPermissions = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        permissionManager = PermissionManager(this)

        setContent {
            TortoiseTheme {
                TortoiseApp(shared, settings, models, permissionManager, ::updatePermissions)
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(shared.permissionState, settings.preferences) { state, preferences ->
                    state?.isReadyForMonitoring(preferences.volumeInputMode, preferences.structuredFillMode) == true
                }.collect { ready ->
                    if (ready && !startedForCurrentPermissions) {
                        MonitorServiceCommands.startAutomatically(this@MainActivity)
                        startedForCurrentPermissions = true
                    } else if (!ready) {
                        startedForCurrentPermissions = false
                    }
                }
            }
        }
        if (savedInstanceState == null) {
            if (!autoGrantPrefs.getBoolean(KEY_AUTO_GRANTED, false)) {
                permissionManager.autoGrantAllPermissionsWithRoot {
                    autoGrantPrefs.edit().putBoolean(KEY_AUTO_GRANTED, true).apply()
                    if (!isDestroyed) permissionManager.refreshState(::updatePermissions)
                }
            }
            permissionManager.ensureCriticalPermissions(::updatePermissions)
        }
    }

    override fun onResume() {
        super.onResume()
        permissionManager.refreshState(::updatePermissions)
    }

    private fun updatePermissions(state: PermissionState) = shared.updatePermissionState(state)

    private companion object {
        const val KEY_AUTO_GRANTED = "has_auto_granted"
    }
}
