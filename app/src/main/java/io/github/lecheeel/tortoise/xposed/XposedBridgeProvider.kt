package io.github.lecheeel.tortoise.xposed

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import io.github.lecheeel.tortoise.BuildConfig
import io.github.lecheeel.tortoise.core.question.QuestionProtocol
import io.github.lecheeel.tortoise.data.questions.QuestionBridgeStore
import io.github.lecheeel.tortoise.data.results.LatestResultRepository
import io.github.lecheeel.tortoise.data.settings.StructuredFillMode
import io.github.lecheeel.tortoise.data.settings.UserPreferencesRepository
import io.github.lecheeel.tortoise.data.settings.VolumeInputMode
import io.github.lecheeel.tortoise.service.MonitorServiceCommands
import io.github.lecheeel.tortoise.service.RootVolumeKeyMonitor
import io.github.lecheeel.tortoise.service.VolumeKeyMonitorService

/** IPC bridge for the system hook and explicitly supported learning app adapters. */
class XposedBridgeProvider : ContentProvider() {
    private val appContext: Context
        get() = requireNotNull(context).applicationContext
    private val store by lazy { QuestionBridgeStore.get(appContext) }
    private val preferences by lazy { UserPreferencesRepository(appContext) }

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        return when (method) {
            METHOD_REPORT_SYSTEM_HOOK -> if (isSystemCaller()) {
                val state = arg?.takeIf { it in SYSTEM_HOOK_STATES } ?: return rejected()
                val version = extras?.getInt(KEY_VERSION_CODE) ?: return rejected()
                if (version != BuildConfig.VERSION_CODE) return rejected()
                SystemHookReport.write(appContext, state, version)
                accepted()
            } else rejected()

            METHOD_DISPATCH_VOLUME_KEY -> if (isSystemCaller()) dispatchVolumeKey(extras)
            else rejected()

            METHOD_SUBMIT_QUESTION -> if (isSupportedHostCaller()) submitQuestion(extras)
            else rejected()

            "leave_question" -> if (isSupportedHostCaller() && arg != null) {
                val token = extras?.getBinder("host_token") ?: return rejected()
                store.leave(arg, token)
                accepted()
            } else rejected()

            METHOD_GET_ANSWER -> if (isSupportedHostCaller()) answerSnapshot(arg)
            else rejected()

            METHOD_REPORT_RECEIPT -> if (isSupportedHostCaller()) saveReceipt(arg, extras)
            else rejected()

            METHOD_REPORT_HOST_HOOK -> if (isSupportedHostCaller()) {
                appContext.getSharedPreferences(HOOK_STATUS_PREFERENCES, Context.MODE_PRIVATE)
                    .edit().putString(KEY_HOST_HOOK_STATE, arg?.takeIf { it in HOST_HOOK_STATES } ?: return rejected()).apply()
                accepted()
            } else rejected()

            else -> Bundle().apply { putString(KEY_ERROR, "unknown_method") }
        }
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    private fun submitQuestion(extras: Bundle?): Bundle {
        val raw = extras?.getString(KEY_QUESTION_JSON)
            ?: return Bundle().apply { putString(KEY_ERROR, "question_json_required") }
        if (raw.length > MAX_QUESTION_JSON_CHARS) return Bundle().apply { putString(KEY_ERROR, "question_payload_too_large") }
        val question = runCatching { QuestionProtocol.decodeQuestionSet(raw) }
            .getOrElse { return Bundle().apply { putString(KEY_ERROR, "invalid_question_payload") } }
        val token = extras.getBinder("host_token") ?: return rejected()
        if (!store.registerHost(question, token)) return rejected()
        return Bundle().apply {
            putBoolean(KEY_ACCEPTED, true)
            putString(KEY_REQUEST_ID, question.requestId)
        }
    }

    private fun answerSnapshot(requestId: String?): Bundle {
        val snapshot = store.snapshot()
        if (requestId.isNullOrBlank() || snapshot.requestId != requestId || !snapshot.hostActive) {
            return Bundle().apply { putString(KEY_ERROR, "request_not_found") }
        }
        return Bundle().apply {
            putString(KEY_STATUS, snapshot.status)
            putString(KEY_ANSWER_JSON, snapshot.answerJson)
            putBoolean(KEY_FILL_ENABLED, preferences.preferences.value.structuredFillMode == StructuredFillMode.XPOSED)
            putString(KEY_ERROR, snapshot.error)
        }
    }

    private fun dispatchVolumeKey(extras: Bundle?): Bundle {
        val event = extras ?: return Bundle().apply { putString(KEY_ERROR, "key_event_required") }
        if (event.getInt(KEY_VERSION_CODE) != BuildConfig.VERSION_CODE ||
            !VolumeKeyMonitorService.isRunning.value || MonitorServiceCommands.isPaused(appContext)
        ) return rejected()
        val keyCode = event.getInt(KEY_KEY_CODE, 0)
        val action = event.getInt(KEY_KEY_ACTION, -1)
        if (keyCode !in SUPPORTED_VOLUME_KEYS || action !in SUPPORTED_KEY_ACTIONS) {
            return Bundle().apply { putString(KEY_ERROR, "invalid_key_event") }
        }
        val mode = preferences.preferences.value.volumeInputMode
        val accepted = when (mode) {
            VolumeInputMode.XPOSED -> VolumeKeyMonitorService.dispatchXposedKey(keyCode, action, event.getInt(KEY_REPEAT_COUNT))
            VolumeInputMode.ROOT, VolumeInputMode.AUTO -> RootVolumeKeyMonitor.running &&
                !event.getBoolean("injected")
            VolumeInputMode.ACCESSIBILITY -> false
        }
        return Bundle().apply { putBoolean(KEY_ACCEPTED, accepted) }
    }

    private fun saveReceipt(requestId: String?, extras: Bundle?): Bundle {
        val raw = extras?.getString(KEY_RECEIPT_JSON)
            ?: return Bundle().apply { putString(KEY_ERROR, "receipt_json_required") }
        val receipt = runCatching { QuestionProtocol.decodeReceipt(raw) }
            .getOrElse { return Bundle().apply { putString(KEY_ERROR, "invalid_receipt") } }
        val saved = !requestId.isNullOrBlank() && store.saveReceipt(requestId, receipt)
        if (saved) LatestResultRepository(appContext).run {
            attachStructuredReceipt(requestId, QuestionProtocol.encode(receipt))
            cleanup()
        }
        return Bundle().apply {
            putBoolean(KEY_ACCEPTED, saved)
            if (!saved) putString(KEY_ERROR, "receipt_request_mismatch")
        }
    }

    private fun isSystemCaller() = Binder.getCallingUid() == Process.SYSTEM_UID

    private fun isSupportedHostCaller(): Boolean {
        val packages = appContext.packageManager.getPackagesForUid(Binder.getCallingUid()).orEmpty().toSet()
        return packages.any { it in SUPPORTED_HOST_PACKAGES }
    }

    private fun accepted() = Bundle().apply { putBoolean(KEY_ACCEPTED, true) }
    private fun rejected() = Bundle().apply { putString(KEY_ERROR, "caller_not_allowed") }

    override fun shutdown() {
        super.shutdown()
        preferences.cleanup()
    }

    companion object {
        const val AUTHORITY = "io.github.lecheeel.tortoise.xposed"
        const val BRIDGE_URI = "content://$AUTHORITY/bridge"

        const val METHOD_REPORT_SYSTEM_HOOK = "report_system_hook"
        const val METHOD_DISPATCH_VOLUME_KEY = "dispatch_volume_key"
        const val METHOD_SUBMIT_QUESTION = "submit_question"
        const val METHOD_GET_ANSWER = "get_answer"
        const val METHOD_REPORT_RECEIPT = "report_receipt"
        const val METHOD_REPORT_HOST_HOOK = "report_host_hook"

        const val KEY_QUESTION_JSON = "question_json"
        const val KEY_REQUEST_ID = "request_id"
        const val KEY_ACCEPTED = "accepted"
        const val KEY_FILL_ENABLED = "fill_enabled"
        const val KEY_STATUS = "status"
        const val KEY_ANSWER_JSON = "answer_json"
        const val KEY_RECEIPT_JSON = "receipt_json"
        const val KEY_ERROR = "error"
        const val KEY_KEY_CODE = "key_code"
        const val KEY_KEY_ACTION = "key_action"
        const val KEY_REPEAT_COUNT = "repeat_count"
        const val KEY_VERSION_CODE = "version_code"

        private const val HOOK_STATUS_PREFERENCES = "xposed_hook_status"
        private const val KEY_HOST_HOOK_STATE = "host_hook_state"
        private const val MAX_QUESTION_JSON_CHARS = 100_000
        private val SYSTEM_HOOK_STATES = setOf("installed", "unsupported")
        private val HOST_HOOK_STATES = setOf("fixture")
        private val SUPPORTED_HOST_PACKAGES = setOf(
            "io.github.lecheeel.tortoise",
            FIXTURE_PACKAGE
        )
        private val SUPPORTED_VOLUME_KEYS = setOf(android.view.KeyEvent.KEYCODE_VOLUME_DOWN, android.view.KeyEvent.KEYCODE_VOLUME_UP)
        private val SUPPORTED_KEY_ACTIONS = setOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP)
    }
}
