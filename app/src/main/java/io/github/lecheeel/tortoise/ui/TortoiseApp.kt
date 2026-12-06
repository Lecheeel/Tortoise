package io.github.lecheeel.tortoise.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.ai.model.ProviderId
import io.github.lecheeel.tortoise.ai.model.ModelRole
import io.github.lecheeel.tortoise.ai.model.SolveModel
import io.github.lecheeel.tortoise.permission.PermissionManager
import io.github.lecheeel.tortoise.permission.PermissionState
import io.github.lecheeel.tortoise.ui.design.AppIcon
import io.github.lecheeel.tortoise.ui.main.HomeScreen
import io.github.lecheeel.tortoise.ui.main.PermissionsScreen
import io.github.lecheeel.tortoise.ui.main.ResultsScreen
import io.github.lecheeel.tortoise.ui.models.ModelSettingsViewModel
import io.github.lecheeel.tortoise.ui.models.ModelsScreen
import io.github.lecheeel.tortoise.ui.models.labelRes
import io.github.lecheeel.tortoise.ui.settings.SettingsDetailScreen
import io.github.lecheeel.tortoise.ui.settings.SettingsScreen
import io.github.lecheeel.tortoise.ui.settings.SettingsViewModel
import kotlinx.coroutines.launch

internal enum class AppPage(val title: Int, val drawable: Int? = null) {
    HOME(R.string.app_name, R.drawable.ic_home),
    RESULTS(R.string.app_nav_results, R.drawable.ic_ai),
    SETTINGS(R.string.settings_title, R.drawable.ic_settings),
    MODELS(R.string.models_title), PERMISSIONS(R.string.settings_permissions_title),
    SHORTCUTS(R.string.settings_category_volume_title), OUTPUT(R.string.settings_category_output_title),
    VIBRATION(R.string.settings_category_vibration_title), KNOWLEDGE(R.string.settings_category_knowledge_title),
    ABOUT(R.string.settings_category_about_title)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TortoiseApp(
    shared: MainSharedViewModel,
    settings: SettingsViewModel,
    models: ModelSettingsViewModel,
    permissions: PermissionManager,
    updatePermissions: (PermissionState) -> Unit
) {
    var page by rememberSaveable { mutableStateOf(AppPage.HOME) }
    var parent by rememberSaveable { mutableStateOf(AppPage.HOME) }
    var modelProvider by rememberSaveable { mutableStateOf<ProviderId?>(null) }
    val go: (AppPage) -> Unit = { destination ->
        if (destination.drawable == null && page.drawable != null) parent = page
        if (destination != AppPage.MODELS) modelProvider = null
        page = destination
    }
    val back = {
        if (page == AppPage.MODELS && modelProvider != null) modelProvider = null
        else page = if (page.drawable == null) parent else AppPage.HOME
    }
    BackHandler(enabled = page != AppPage.HOME, onBack = back)

    val status by shared.permissionState.collectAsStateWithLifecycle()
    val preferences by settings.preferences.collectAsStateWithLifecycle()
    val currentModels by models.configuration.collectAsStateWithLifecycle()
    val answer by shared.latestResult.collectAsStateWithLifecycle()
    val problem = shared.latestError.collectAsStateWithLifecycle().value
    val resources = LocalResources.current
    val snackbars = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notify: (Int) -> Unit = { message -> scope.launch { snackbars.showSnackbar(resources.getString(message)) } }
    val primaryReady = currentModels.assignedModel(ModelRole.PRIMARY) != null
    val quickReady = currentModels.assignedModel(ModelRole.QUICK) != null
    val resolvedModelError = when (problem) {
        stringResource(R.string.model_error_primary_required) -> primaryReady || preferences.solveModel != SolveModel.PRIMARY
        stringResource(R.string.model_error_solve_quick_required) -> quickReady || preferences.solveModel != SolveModel.QUICK
        stringResource(R.string.model_error_quick_required) -> quickReady
        else -> false
    }

    LaunchedEffect(problem, resolvedModelError) {
        if (resolvedModelError && problem != null) shared.clearLatestErrorIf(problem)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbars) },
        topBar = {
            TopAppBar(
                title = {
                    val title = if (page == AppPage.MODELS) modelProvider?.labelRes() ?: page.title else page.title
                    Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
                },
                navigationIcon = {
                    if (page.drawable == null) IconButton(onClick = back) {
                        AppIcon(R.drawable.ic_arrow_back, stringResource(R.string.app_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            if (page.drawable != null) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    for (tab in listOf(AppPage.HOME, AppPage.RESULTS, AppPage.SETTINGS)) {
                        NavigationBarItem(
                            selected = page == tab, onClick = { go(tab) },
                            icon = { AppIcon(requireNotNull(tab.drawable)) },
                            label = { Text(stringResource(if (tab == AppPage.HOME) R.string.nav_home else tab.title)) }
                        )
                    }
                }
            }
        }
    ) { insets ->
        Box(Modifier.fillMaxSize().padding(insets)) {
            when (page) {
                AppPage.HOME -> HomeScreen(status, preferences, currentModels, answer, go)
                AppPage.RESULTS -> ResultsScreen(shared, notify, problem.takeUnless { resolvedModelError })
                AppPage.SETTINGS -> SettingsScreen(go)
                AppPage.MODELS -> ModelsScreen(
                    models, preferences, modelProvider, settings::setThinkingDepth,
                    settings::setSolveModel, settings::setSecondaryModelEnabled
                ) { modelProvider = it }
                AppPage.PERMISSIONS -> PermissionsScreen(
                    status, preferences.volumeInputMode, preferences.structuredFillMode,
                    permissions, updatePermissions, notify
                )
                else -> SettingsDetailScreen(page, settings, preferences)
            }
        }
    }
}
