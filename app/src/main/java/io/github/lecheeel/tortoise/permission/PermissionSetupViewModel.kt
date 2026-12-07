package io.github.lecheeel.tortoise.permission

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.lecheeel.tortoise.root.RootPermissionHelper
import io.github.lecheeel.tortoise.xposed.XposedConnection
import io.github.lecheeel.tortoise.xposed.XposedStatus.Availability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class SetupWork { CHECKING, AUTOMATIC }

internal data class PermissionSetupState(
    val permissions: PermissionState,
    val completed: Boolean,
    val framework: Availability? = null,
    val work: SetupWork? = null,
    val attemptedAutomatic: Boolean = false,
    val rootDenied: Boolean = false
) {
    fun canEnter(required: List<SetupPermission>): Boolean =
        completed && isReady(required)

    fun isReady(required: List<SetupPermission>): Boolean =
        framework == Availability.ACTIVE && required.all { it.isGranted(permissions) }
}

internal class PermissionSetupViewModel(private val app: Application) : AndroidViewModel(app) {
    private val root = RootPermissionHelper(app)
    private val rootGrants = RootPermissionGrantManager(app)
    private val frameworkCheck = Mutex()
    private var checkedRoot = false
    private val _state = MutableStateFlow(
        PermissionSetupState(PermissionChecker.readState(app, hasRoot = false), PermissionSetup.isCompleted(app))
    )
    val state = _state.asStateFlow()

    suspend fun refreshFramework() = frameworkCheck.withLock {
        val framework = withContext(Dispatchers.IO) { XposedConnection.read(app).volume }
        _state.update { it.copy(framework = framework) }
    }

    fun checkFramework() {
        if (!frameworkCheck.isLocked) viewModelScope.launch { refreshFramework() }
    }

    fun checkRootForCompletedSetup(required: List<SetupPermission>) {
        val current = _state.value
        if (current.framework == Availability.ACTIVE && current.completed &&
            SetupPermission.ROOT in required && !checkedRoot
        ) {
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
        if (_state.value.work != null || !_state.value.isReady(required)) return
        _state.update { it.copy(work = SetupWork.CHECKING, rootDenied = false) }
        viewModelScope.launch {
            try {
                refreshFramework()
                if (_state.value.framework != Availability.ACTIVE) return@launch

                val requiresRoot = SetupPermission.ROOT in required
                val hasRoot = if (requiresRoot) withContext(Dispatchers.IO) { root.checkRootAccess() }
                    else _state.value.permissions.hasRootAccess
                val checked = PermissionChecker.readState(app, hasRoot)
                _state.update { it.copy(permissions = checked, rootDenied = requiresRoot && !hasRoot) }
                if (_state.value.isReady(required)) {
                    PermissionSetup.markCompleted(app)
                    _state.update { it.copy(completed = true) }
                }
            } finally {
                _state.update { it.copy(work = null) }
            }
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
