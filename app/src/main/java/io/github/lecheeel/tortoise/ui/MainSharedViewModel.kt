package io.github.lecheeel.tortoise.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import io.github.lecheeel.tortoise.data.results.LatestResultRepository
import io.github.lecheeel.tortoise.permission.PermissionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared ViewModel for MainActivity and its Fragments.
 *
 * Provides centralized state management for:
 * - Permission state
 * - Latest AI result
 * - Latest error
 * - Result history
 *
 * Fragments can access this ViewModel using activityViewModels() delegate
 * to share state with the parent Activity.
 */
class MainSharedViewModel(application: Application) : AndroidViewModel(application) {

    /** Repository for AI results */
    private val latestResultRepository = LatestResultRepository(application)

    /** Permission state managed by MainActivity */
    private val _permissionState = MutableStateFlow<PermissionState?>(null)
    val permissionState: StateFlow<PermissionState?> = _permissionState.asStateFlow()

    /** Latest AI result from repository */
    val latestResult = latestResultRepository.latestResult

    /** Latest error from repository */
    val latestError = latestResultRepository.latestError

    /** Result history from repository */
    val resultHistory = latestResultRepository.history

    /**
     * Updates the permission state.
     *
     * Called by MainActivity when permissions change.
     *
     * @param state The new permission state
     */
    fun updatePermissionState(state: PermissionState) {
        _permissionState.value = state
    }

    /**
     * Clears the latest result and error.
     *
     * Does NOT clear history.
     */
    fun clearLatestResult() {
        latestResultRepository.clear()
    }

    /**
     * Clears all stored history entries.
     */
    fun clearHistory() {
        latestResultRepository.clearHistory()
    }

    /**
     * Clean up resources when ViewModel is destroyed.
     */
    override fun onCleared() {
        super.onCleared()
        latestResultRepository.cleanup()
    }
}
