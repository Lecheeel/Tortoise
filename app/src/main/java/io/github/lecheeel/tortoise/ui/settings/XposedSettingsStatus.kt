package io.github.lecheeel.tortoise.ui.settings

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.xposed.XposedStatus
import io.github.lecheeel.tortoise.xposed.XposedStatus.Availability
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun observeXposedStatus(viewModel: SettingsViewModel): XposedStatus {
    LifecycleResumeEffect(viewModel) {
        val scope = MainScope()
        scope.launch {
            while (true) {
                viewModel.refreshXposedStatus()
                delay(2_000)
            }
        }
        onPauseOrDispose { scope.cancel() }
    }
    return viewModel.xposedStatus.collectAsStateWithLifecycle().value
}

internal fun Availability.reasonRes(): Int? = when (this) {
    Availability.ACTIVE -> null
    Availability.NOT_CONNECTED -> R.string.xposed_status_not_connected
    Availability.API_TOO_OLD -> R.string.xposed_status_old_api
    Availability.MISSING_SYSTEM_SCOPE -> R.string.xposed_status_system_scope
    Availability.MISSING_FIXTURE_SCOPE -> R.string.xposed_status_fixture_scope
    Availability.SYSTEM_PENDING -> R.string.xposed_status_system_pending
    Availability.SYSTEM_UNSUPPORTED -> R.string.xposed_status_system_unsupported
    Availability.QUERY_FAILED -> R.string.xposed_status_query_failed
}
