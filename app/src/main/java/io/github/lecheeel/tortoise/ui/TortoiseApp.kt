package io.github.lecheeel.tortoise.ui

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.ai.model.ModelRole
import io.github.lecheeel.tortoise.ai.model.SolveModel
import io.github.lecheeel.tortoise.permission.PermissionManager
import io.github.lecheeel.tortoise.permission.PermissionSetup
import io.github.lecheeel.tortoise.permission.PermissionSetupViewModel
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

@Composable
internal fun TortoiseApp(
    shared: MainSharedViewModel,
    settings: SettingsViewModel,
    models: ModelSettingsViewModel,
    permissions: PermissionManager,
    setup: PermissionSetupViewModel
) {
    val permissionState by setup.state.collectAsStateWithLifecycle()
    val preferences by settings.preferences.collectAsStateWithLifecycle()
    val currentModels by models.configuration.collectAsStateWithLifecycle()
    val answer by shared.latestResult.collectAsStateWithLifecycle()
    val problem = shared.latestError.collectAsStateWithLifecycle().value
    val resources = LocalResources.current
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

    AppNavigation { route, open, back ->
        val go: (AppPage) -> Unit = { open(AppRoute(it)) }
        val snackbars = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        val notify: (Int) -> Unit = { message -> scope.launch { snackbars.showSnackbar(resources.getString(message)) } }
        AppScaffold(route, go, back, snackbars) {
            when (val page = route.page) {
                AppPage.HOME -> HomeScreen(permissionState.permissions, preferences, currentModels, answer, go)
                AppPage.RESULTS -> ResultsScreen(shared, notify, problem.takeUnless { resolvedModelError })
                AppPage.SETTINGS -> SettingsScreen(go)
                AppPage.MODELS -> ModelsScreen(
                    models, preferences, route.provider, settings::setThinkingDepth,
                    settings::setSolveModel, settings::setSecondaryModelEnabled
                ) { open(AppRoute(AppPage.MODELS, it)) }
                AppPage.PERMISSIONS -> PermissionsScreen(
                    state = permissionState,
                    required = PermissionSetup.requiredPermissions(preferences.volumeInputMode, preferences.structuredFillMode),
                    onRequest = permissions::request,
                    onRequestXiaomiSetting = permissions::requestXiaomiSetting,
                    onConfigure = setup::configureWithRoot,
                    onRefresh = setup::refresh,
                    notify = notify
                )
                else -> SettingsDetailScreen(page, settings, preferences)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppScaffold(
    route: AppRoute,
    navigate: (AppPage) -> Unit,
    back: () -> Unit,
    snackbars: SnackbarHostState,
    content: @Composable () -> Unit
) {
    val page = route.page
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbars) },
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(route.provider?.labelRes() ?: page.title), style = MaterialTheme.typography.titleLarge)
                },
                navigationIcon = {
                    if (page.tabIcon == null) IconButton(onClick = back) {
                        AppIcon(R.drawable.ic_arrow_back, stringResource(R.string.app_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            if (page.tabIcon != null) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    for (tab in AppPage.entries) {
                        val icon = tab.tabIcon ?: continue
                        NavigationBarItem(
                            selected = page == tab,
                            onClick = { navigate(tab) },
                            icon = { AppIcon(icon) },
                            label = { Text(stringResource(if (tab == AppPage.HOME) R.string.nav_home else tab.title)) }
                        )
                    }
                }
            }
        }
    ) { insets ->
        Box(Modifier.fillMaxSize().padding(insets)) { content() }
    }
}
