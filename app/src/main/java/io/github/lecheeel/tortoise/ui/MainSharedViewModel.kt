package io.github.lecheeel.tortoise.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import io.github.lecheeel.tortoise.data.results.LatestResultRepository

/**
 * Owns result state shared by the Compose screens.
 *
 * Provides centralized state management for:
 * - Latest AI result
 * - Latest error
 * - Result history
 *
 */
class MainSharedViewModel(application: Application) : AndroidViewModel(application) {

    /** Repository for AI results */
    private val latestResultRepository = LatestResultRepository(application)

    /** Latest AI result from repository */
    val latestResult = latestResultRepository.latestResult

    /** Latest error from repository */
    val latestError = latestResultRepository.latestError

    /** Result history from repository */
    val resultHistory = latestResultRepository.history

    /**
     * Clears the latest result and error.
     *
     * Does NOT clear history.
     */
    fun clearLatestResult() {
        latestResultRepository.clear()
    }

    fun clearLatestErrorIf(error: String) {
        latestResultRepository.clearErrorIf(error)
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
