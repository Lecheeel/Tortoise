package io.github.lecheeel.tortoise.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import io.github.lecheeel.tortoise.permission.PermissionManager
import io.github.lecheeel.tortoise.permission.PermissionSetup
import io.github.lecheeel.tortoise.permission.PermissionSetupViewModel
import io.github.lecheeel.tortoise.service.MonitorServiceCommands
import io.github.lecheeel.tortoise.ui.design.TortoiseTheme
import io.github.lecheeel.tortoise.ui.models.ModelSettingsViewModel
import io.github.lecheeel.tortoise.ui.settings.SettingsViewModel
import io.github.lecheeel.tortoise.ui.startup.PermissionSetupScreen
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var permissionManager: PermissionManager
    private val shared: MainSharedViewModel by viewModels()
    private val settings: SettingsViewModel by viewModels()
    private val models: ModelSettingsViewModel by viewModels()
    private val setup: PermissionSetupViewModel by viewModels()
    private var startedForCurrentPermissions = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        permissionManager = PermissionManager(this, setup::refresh)

        setContent {
            TortoiseTheme {
                val state by setup.state.collectAsStateWithLifecycle()
                val preferences by settings.preferences.collectAsStateWithLifecycle()
                val required = requiredPermissions(preferences)
                if (state.canEnter(required)) {
                    TortoiseApp(shared, settings, models, permissionManager, setup)
                } else {
                    PermissionSetupScreen(
                        state = state,
                        required = required,
                        onConfigure = { setup.configureWithRoot(required) },
                        onCheckFramework = setup::checkFramework,
                        onRequest = permissionManager::request,
                        onRequestXiaomiSetting = permissionManager::requestXiaomiSetting,
                        onComplete = { setup.complete(required) }
                    )
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                launch {
                    while (isActive) {
                        setup.refreshFramework()
                        setup.checkRootForCompletedSetup(requiredPermissions(settings.preferences.value))
                        delay(2_000)
                    }
                }
                combine(setup.state, settings.preferences) { state, preferences ->
                    state.canEnter(requiredPermissions(preferences))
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
    }

    override fun onResume() {
        super.onResume()
        setup.refresh()
    }

    private fun requiredPermissions(preferences: UserPreferences) =
        PermissionSetup.requiredPermissions(preferences.structuredFillMode)
}
