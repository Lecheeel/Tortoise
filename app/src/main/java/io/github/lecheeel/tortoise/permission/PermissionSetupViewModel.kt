package io.github.lecheeel.tortoise.permission

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.lecheeel.tortoise.root.RootPermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class SetupWork { CHECKING, AUTOMATIC }

internal data class PermissionSetupState(
    val permissions: PermissionState,
    val completed: Boolean,
    val work: SetupWork? = null,
    val attemptedAutomatic: Boolean = false,
    val rootDenied: Boolean = false
) {
    fun canEnter(required: List<SetupPermission>): Boolean =
        completed && required.all { it.isGranted(permissions) }
}

internal class PermissionSetupViewModel(private val app: Application) : AndroidViewModel(app) {
    private val root = RootPermissionHelper(app)
    private val rootGrants = RootPermissionGrantManager(app)
    private var checkedRoot = false
    private val _state = MutableStateFlow(
        PermissionSetupState(PermissionChecker.readState(app, hasRoot = false), PermissionSetup.isCompleted(app))
    )
    val state = _state.asStateFlow()

    fun onResume(required: List<SetupPermission>) {
        refresh()
        if (_state.value.completed && SetupPermission.ROOT in required && !checkedRoot) {
            runRootWork(SetupWork.CHECKING, required)
        }
    }

    fun refresh() {
        _state.update { it.copy(permissions = PermissionChecker.readState(app, it.permissions.hasRootAccess)) }
    }

    fun configureWithRoot(required: List<SetupPermission>, onResult: (Boolean) -> Unit = {}) {
        runRootWork(SetupWork.AUTOMATIC, required) { checked ->
            onResult(checked.hasRootAccess && required.all { it.isGranted(checked) })
        }
    }

    fun complete(required: List<SetupPermission>) {
        if (_state.value.work != null) return
        refresh()
        if (!required.all { it.isGranted(_state.value.permissions) }) return
        if (SetupPermission.ROOT in required) {
            runRootWork(SetupWork.CHECKING, required) { checked -> completeIfReady(required, checked) }
        } else {
            completeIfReady(required, _state.value.permissions)
        }
    }

    private fun completeIfReady(required: List<SetupPermission>, checked: PermissionState) {
        if (required.all { it.isGranted(checked) }) {
            PermissionSetup.markCompleted(app)
            _state.update { it.copy(completed = true) }
        }
    }

    private fun runRootWork(
        work: SetupWork,
        required: List<SetupPermission>,
        onResult: (PermissionState) -> Unit = {}
    ) {
        if (_state.value.work != null) return
        checkedRoot = true
        _state.update { it.copy(work = work, rootDenied = false) }
        viewModelScope.launch {
            val hasRoot = withContext(Dispatchers.IO) {
                root.checkRootAccess().also { granted ->
                    if (granted && work == SetupWork.AUTOMATIC) rootGrants.grantMissingPermissions(required)
                }
            }
            val checked = PermissionChecker.readState(app, hasRoot)
            _state.update {
                it.copy(
                    permissions = checked,
                    work = null,
                    attemptedAutomatic = it.attemptedAutomatic || work == SetupWork.AUTOMATIC,
                    rootDenied = !hasRoot
                )
            }
            onResult(checked)
        }
    }
}
