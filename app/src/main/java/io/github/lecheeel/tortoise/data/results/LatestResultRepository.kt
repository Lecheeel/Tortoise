package io.github.lecheeel.tortoise.data.results

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Repository for storing and retrieving AI analysis results.
 *
 * Uses SharedPreferences for persistence and StateFlow for reactive UI updates.
 * Stores both the latest result and a history of recent results (up to MAX_HISTORY_ITEMS).
 */
class LatestResultRepository(context: Context) {

    /** SharedPreferences instance */
    private val prefs: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    /** JSON serializer */
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /** Mutable state flow for latest result */
    private val _latestResult = MutableStateFlow<AiResult?>(loadResult())

    /** Public read-only state flow for UI observation */
    val latestResult: StateFlow<AiResult?> = _latestResult.asStateFlow()

    /** Mutable state flow for latest error */
    private val _latestError = MutableStateFlow<String?>(loadError())

    /** Public read-only state flow for error observation */
    val latestError: StateFlow<String?> = _latestError.asStateFlow()

    /** Mutable state flow for result history */
    private val _history = MutableStateFlow<List<AiResult>>(loadHistory())

    /** Public read-only state flow for history observation */
    val history: StateFlow<List<AiResult>> = _history.asStateFlow()

    /**
     * SharedPreferences change listener to keep multiple instances in sync.
     *
     * When one instance writes to SharedPreferences, this listener ensures
     * all other instances reload and emit the updated values.
     */
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            KEY_LATEST_RESULT -> {
                val reloaded = loadResult()
                _latestResult.value = reloaded
                Log.d(TAG, "Latest result updated via prefs listener: ${reloaded != null}")
            }
            KEY_LATEST_ERROR -> {
                val error = loadError()
                _latestError.value = error
                Log.d(TAG, "Latest error updated via prefs listener: $error")
            }
            KEY_HISTORY -> {
                val list = loadHistory()
                _history.value = list
                Log.d(TAG, "History updated via prefs listener: size=${list.size}")
            }
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)
        Log.d(TAG, "Repository initialized with result: ${_latestResult.value != null}, error: ${_latestError.value != null}")
    }

    /**
     * Saves an AI analysis result.
     *
     * Persists to SharedPreferences and emits to StateFlow.
     * Clears any previous error when a successful result is saved.
     * Also appends the result to history.
     *
     * @param result The AI result to save
     */
    fun saveResult(result: AiResult) {
        Log.d(TAG, "Saving AI result: timestamp=${result.timestamp}, answer length=${result.answer.length}")

        try {
            // Serialize to JSON
            val jsonString = json.encodeToString(result)

            // Save to SharedPreferences
            prefs.edit().apply {
                putString(KEY_LATEST_RESULT, jsonString)
                remove(KEY_LATEST_ERROR)  // Clear error on success
                apply()
            }

            // Emit to state flows
            _latestResult.value = result
            _latestError.value = null

            // Add to history
            appendToHistory(result)

            Log.i(TAG, "AI result saved successfully")

        } catch (e: SerializationException) {
            Log.e(TAG, "Failed to serialize AI result", e)
        }
    }

    /**
     * Saves an error message.
     *
     * Persists to SharedPreferences and emits to StateFlow.
     * Does NOT clear the previous result (user can still see last successful answer).
     *
     * @param error The error message to save
     */
    fun saveError(error: String) {
        Log.d(TAG, "Saving error: $error")

        try {
            // Save to SharedPreferences
            prefs.edit().apply {
                putString(KEY_LATEST_ERROR, error)
                apply()
            }

            // Emit to state flow
            _latestError.value = error

            Log.w(TAG, "Error saved: $error")

        } catch (e: Exception) {
            Log.e(TAG, "Failed to save error", e)
        }
    }

    @Synchronized
    fun attachStructuredReceipt(requestId: String, receiptJson: String): Boolean {
        val latest = _latestResult.value?.takeIf { it.structuredRequestId == requestId } ?: return false
        val updated = latest.copy(fillReceiptJson = receiptJson)
        val history = _history.value.map { entry ->
            if (entry.structuredRequestId == requestId) entry.copy(fillReceiptJson = receiptJson) else entry
        }
        prefs.edit()
            .putString(KEY_LATEST_RESULT, json.encodeToString(updated))
            .putString(KEY_HISTORY, json.encodeToString(ListSerializer(AiResult.serializer()), history))
            .apply()
        _latestResult.value = updated
        _history.value = history
        return true
    }

    /** Clears a stale error after the state that caused it has been fixed. */
    fun clearErrorIf(error: String) {
        if (_latestError.value != error) return
        prefs.edit().remove(KEY_LATEST_ERROR).apply()
        _latestError.value = null
        Log.i(TAG, "Cleared stale error: $error")
    }

    /**
     * Clears both result and error.
     *
     * Removes from SharedPreferences and resets state flows.
     * Does NOT clear history.
     */
    fun clear() {
        Log.d(TAG, "Clearing latest result and error")

        prefs.edit().apply {
            remove(KEY_LATEST_RESULT)
            remove(KEY_LATEST_ERROR)
            apply()
        }

        _latestResult.value = null
        _latestError.value = null

        Log.i(TAG, "Latest data cleared")
    }

    /**
     * Clears all stored history entries.
     *
     * Removes history from SharedPreferences and resets history state flow.
     */
    fun clearHistory() {
        Log.d(TAG, "Clearing history")

        prefs.edit().apply {
            remove(KEY_HISTORY)
            apply()
        }

        _history.value = emptyList()

        Log.i(TAG, "History cleared")
    }

    /**
     * Cleans up resources and unregisters listeners.
     *
     * Call this method when the repository is no longer needed
     * to prevent memory leaks.
     */
    fun cleanup() {
        Log.d(TAG, "Cleaning up repository")
        prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        Log.i(TAG, "Repository cleanup completed")
    }

    /**
     * Loads the latest result from SharedPreferences.
     *
     * @return Deserialized AiResult or null if not found/invalid
     */
    private fun loadResult(): AiResult? {
        return try {
            val jsonString = prefs.getString(KEY_LATEST_RESULT, null)
            if (jsonString.isNullOrEmpty()) return null

            json.decodeFromString<AiResult>(jsonString).takeIf { it.answer.isNotBlank() }

        } catch (e: SerializationException) {
            Log.e(TAG, "Failed to deserialize stored result", e)
            null
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "Invalid stored result data", e)
            null
        }
    }

    /**
     * Loads the latest error from SharedPreferences.
     *
     * @return Error message or null if not found
     */
    private fun loadError(): String? {
        return prefs.getString(KEY_LATEST_ERROR, null)
    }

    /**
     * Appends a result to history.
     *
     * Maintains up to MAX_HISTORY_ITEMS, with most recent first.
     * Removes duplicates based on timestamp and screenshot path.
     *
     * @param result The result to append
     */
    private fun appendToHistory(result: AiResult) {
        try {
            // Create updated history: new result + existing history
            val updated = (listOf(result) + _history.value)
                .distinctBy { it.timestamp to it.screenshotPath }  // Remove duplicates
                .take(MAX_HISTORY_ITEMS)  // Limit to max items

            // Serialize to JSON
            val jsonString = json.encodeToString(ListSerializer(AiResult.serializer()), updated)

            // Save to SharedPreferences
            prefs.edit().apply {
                putString(KEY_HISTORY, jsonString)
                apply()
            }

            // Emit to state flow
            _history.value = updated

            Log.d(TAG, "History updated: ${updated.size} items")

        } catch (e: SerializationException) {
            Log.e(TAG, "Failed to serialize history", e)
        }
    }

    /**
     * Loads history from SharedPreferences.
     *
     * @return List of historical AI results (most recent first)
     */
    private fun loadHistory(): List<AiResult> {
        return try {
            val jsonString = prefs.getString(KEY_HISTORY, null)
            if (jsonString.isNullOrEmpty()) return emptyList()

            json.decodeFromString<List<AiResult>>(jsonString)
                .filter { it.answer.isNotBlank() }

        } catch (e: SerializationException) {
            Log.e(TAG, "Failed to deserialize history", e)
            emptyList()
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "Invalid stored history data", e)
            emptyList()
        }
    }

    companion object {
        private const val TAG = "LatestResultRepository"

        /** SharedPreferences file name */
        private const val PREFS_NAME = "ai_results"

        /** Key for latest AI result */
        private const val KEY_LATEST_RESULT = "latest_ai_result"

        /** Key for latest error message */
        private const val KEY_LATEST_ERROR = "latest_ai_error"

        /** Key for persisted history list */
        private const val KEY_HISTORY = "ai_result_history"

        /** Maximum number of history items to keep */
        private const val MAX_HISTORY_ITEMS = 20
    }
}
