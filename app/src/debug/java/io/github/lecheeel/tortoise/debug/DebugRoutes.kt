package io.github.lecheeel.tortoise.debug

import android.content.Context
import android.os.Build
import io.github.lecheeel.tortoise.BuildConfig
import io.github.lecheeel.tortoise.ai.model.ModelGateway
import io.github.lecheeel.tortoise.ai.model.ModelReference
import io.github.lecheeel.tortoise.ai.model.ModelRole
import io.github.lecheeel.tortoise.ai.model.ModelSettingsRepository
import io.github.lecheeel.tortoise.ai.model.ProviderException
import io.github.lecheeel.tortoise.ai.model.ProviderFailure
import io.github.lecheeel.tortoise.ai.model.ProviderId
import io.github.lecheeel.tortoise.permission.PermissionChecker
import io.github.lecheeel.tortoise.permission.PermissionSetup
import io.github.lecheeel.tortoise.accessibility.VolumeKeyAccessibilityService
import io.github.lecheeel.tortoise.data.results.LatestResultRepository
import io.github.lecheeel.tortoise.data.questions.QuestionBridgeStore
import io.github.lecheeel.tortoise.data.results.AiResult
import io.github.lecheeel.tortoise.data.settings.UserPreferencesRepository
import io.github.lecheeel.tortoise.data.settings.VolumeInputMode
import io.github.lecheeel.tortoise.data.settings.StructuredFillMode
import io.github.lecheeel.tortoise.feedback.VibrationHelper
import io.github.lecheeel.tortoise.service.MonitorServiceCommands
import io.github.lecheeel.tortoise.service.VolumeKeyMonitorService
import io.github.lecheeel.tortoise.core.question.AnswerSet
import io.github.lecheeel.tortoise.core.question.FillReceipt
import io.github.lecheeel.tortoise.core.question.QuestionProtocol
import io.github.lecheeel.tortoise.ai.model.toDisplayText
import io.github.lecheeel.tortoise.xposed.SystemHookReport
import io.github.lecheeel.tortoise.xposed.XposedConnection
import io.github.lecheeel.tortoise.xposed.XposedStatus.Availability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

internal class DebugRoutes(private val context: Context) {
    private val models by lazy { ModelSettingsRepository.get(context) }
    private val results by lazy { LatestResultRepository(context) }
    private val questionBridge by lazy { QuestionBridgeStore.get(context) }
    private val preferences by lazy { UserPreferencesRepository(context) }
    private val vibration by lazy { VibrationHelper(context, preferences) }
    private val gateway = ModelGateway()
    private val monitorCommands = Mutex()

    suspend fun handle(request: DebugRequest): DebugResponse = try {
        when (request.method to request.path) {
            "GET" to "/v1/status" -> ok(status())
            "GET" to "/v1/results" -> ok(results())
            "DELETE" to "/v1/results/latest" -> clearLatestResult()
            "DELETE" to "/v1/results/history" -> clearResultHistory()
            "GET" to "/v1/diagnostics/volume" -> ok(volumeDiagnostics())
            "GET" to "/v1/diagnostics/xposed" -> ok(xposedDiagnostics())
            "POST" to "/v1/diagnostics/volume/trigger" -> triggerVolume(request.body)
            "PUT" to "/v1/preferences/volume-input-mode" -> setVolumeInputMode(request.body)
            "PUT" to "/v1/preferences/structured-fill-mode" -> setStructuredFillMode(request.body)
            "GET" to "/v1/fixture/status" -> ok(fixtureStatus())
            "POST" to "/v1/fixture/question" -> registerFixtureQuestion(request.body)
            "POST" to "/v1/fixture/solve" -> solveFixtureQuestion()
            "POST" to "/v1/fixture/answer" -> simulateFixtureAnswer(request.body)
            "POST" to "/v1/fixture/receipt" -> recordFixtureReceipt(request.body)
            "DELETE" to "/v1/fixture/state" -> clearFixtureState()
            "GET" to "/v1/models" -> ok(modelSettings())
            "PUT" to "/v1/models/selection" -> selectModel(Json.decodeFromString<Selection>(request.body))
            "POST" to "/v1/providers/check" -> checkProvider(Json.decodeFromString<ProviderCheck>(request.body).provider)
            "POST" to "/v1/monitor/start" -> setMonitorRunning(true)
            "POST" to "/v1/monitor/stop" -> setMonitorRunning(false)
            else -> DebugResponse.error(404, "unknown_endpoint")
        }
    } catch (_: SerializationException) {
        DebugResponse.error(400, "invalid_json")
    } catch (e: ProviderException) {
        val status = if (e.kind == ProviderFailure.STORAGE) 500 else 422
        DebugResponse.error(status, e.kind.name.lowercase())
    }

    private fun status() = buildJsonObject {
        put("version", BuildConfig.VERSION_NAME)
        put("androidApi", Build.VERSION.SDK_INT)
        put("monitor", monitorState())
        put("results", results())
        putJsonObject("permissions") {
            put("runtimeGranted", PermissionChecker.areNotificationsGranted(context))
            put("setupCompleted", PermissionSetup.isCompleted(context))
            put("accessibilityEnabled", PermissionChecker.isAccessibilityServiceEnabled(context))
            put("allFilesAccess", PermissionChecker.isManageExternalStorageGranted())
            put("batteryOptimizationIgnored", PermissionChecker.isBatteryOptimizationIgnored(context))
            put("backgroundRestricted", PermissionChecker.isBackgroundRestricted(context))
        }
    }

    private fun results() = buildJsonObject {
        put("latestAnswer", results.latestResult.value?.answer ?: "")
        put("latestTimestamp", results.latestResult.value?.timestamp ?: 0L)
        put("latestError", results.latestError.value ?: "")
        put("historyCount", results.history.value.size)
        put("structuredRequestId", results.latestResult.value?.structuredRequestId ?: "")
        put("fillReceipt", results.latestResult.value?.fillReceiptJson ?: "")
    }

    private fun volumeDiagnostics() = buildJsonObject {
        val key = VolumeKeyAccessibilityService.debugKeyEventSnapshot()
        val xposed = VolumeKeyMonitorService.debugXposedInputSnapshot()
        put("serviceConnected", key.serviceConnected)
        put("receivedKeyEvents", key.received)
        put("receivedVolumeEvents", key.volume)
        put("lastKeyEventAt", key.lastEventAt)
        put("lastVolumeKeyCode", key.lastVolumeKeyCode ?: 0)
        put("xposedReceivedKeyEvents", xposed.receivedEvents)
        put("xposedLastKeyCode", xposed.lastKeyCode)
        put("pausedByUser", MonitorServiceCommands.isPaused(context))
        putJsonObject("shortcuts") {
            val prefs = preferences.preferences.value
            put("inputMode", prefs.volumeInputMode.name)
            put("rootListenerRunning", io.github.lecheeel.tortoise.service.RootVolumeKeyMonitor.running)
            put("rootLastAction", io.github.lecheeel.tortoise.service.RootVolumeKeyMonitor.lastAction)
            put("volumeDownClick", prefs.volumeDownClickAction)
            put("volumeDownLongPress", prefs.volumeDownLongPressAction)
            put("volumeUpClick", prefs.volumeUpClickAction)
            put("volumeUpLongPress", prefs.volumeUpLongPressAction)
            put("vibrationEnabled", prefs.vibrationEnabled)
            put("vibrateOnCaptureStart", prefs.vibrateOnCaptureStart)
            put("vibrateOnAiSuccess", prefs.vibrateOnAiSuccess)
            put("vibrateAnswerEnabled", prefs.vibrateAnswerEnabled)
        }
    }

    private fun xposedDiagnostics() = buildJsonObject {
        val state = context.getSharedPreferences("xposed_hook_status", Context.MODE_PRIVATE)
        val activation = XposedConnection.read(context)
        put("inputMode", preferences.preferences.value.volumeInputMode.name)
        put("systemHookState", SystemHookReport.read(context) ?: "unknown")
        put("hostHookState", state.getString("host_hook_state", "unknown") ?: "unknown")
        put("volumeAvailability", activation.volume.name)
        put("fillAvailability", activation.fill.name)
        put("structuredFillMode", preferences.preferences.value.structuredFillMode.name)
        put("monitorRunning", VolumeKeyMonitorService.isRunning.value)
        put("pausedByUser", MonitorServiceCommands.isPaused(context))
    }

    private fun fixtureStatus() = buildJsonObject {
        val state = questionBridge.snapshot()
        put("requestId", state.requestId)
        put("status", state.status)
        put("question", state.questionJson)
        put("answer", state.answerJson)
        put("receipt", state.receiptJson)
        put("error", state.error)
        put("hostActive", state.hostActive)
    }

    private fun registerFixtureQuestion(body: String): DebugResponse {
        val question = runCatching { QuestionProtocol.decodeQuestionSet(body) }
            .getOrElse { return DebugResponse.error(400, "invalid_question_payload") }
        val registered = questionBridge.register(question)
        return ok(buildJsonObject {
            put("requestId", question.requestId)
            put("registered", registered)
            put("status", questionBridge.snapshot().status)
        })
    }

    private fun solveFixtureQuestion(): DebugResponse {
        val questionJson = questionBridge.snapshot().questionJson
        if (questionJson.isBlank()) return DebugResponse.error(409, "fixture_question_not_registered")
        val accepted = MonitorServiceCommands.requestStructuredQuestion(context, questionJson)
        return if (accepted) ok(buildJsonObject { put("accepted", true) })
        else DebugResponse.error(409, "monitor_service_paused")
    }

    private fun simulateFixtureAnswer(body: String): DebugResponse {
        val answer = runCatching { QuestionProtocol.decodeAnswerSet(body) }
            .getOrElse { return DebugResponse.error(400, "invalid_answer_payload") }
        val state = questionBridge.snapshot()
        if (state.requestId != answer.requestId || state.questionJson.isBlank()) {
            return DebugResponse.error(409, "fixture_question_not_registered")
        }
        val question = runCatching { QuestionProtocol.decodeQuestionSet(state.questionJson) }
            .getOrElse { return DebugResponse.error(409, "fixture_question_state_invalid") }
        if (runCatching { QuestionProtocol.validateAnswerSet(answer, question) }.isFailure) {
            return DebugResponse.error(422, "fixture_answer_does_not_match_question")
        }
        if (!questionBridge.complete(answer.requestId, answer)) return DebugResponse.error(409, "fixture_question_changed")
        val receiptJson = questionBridge.snapshot().receiptJson.takeIf(String::isNotBlank)
        results.saveResult(
            AiResult(
                answer = answer.toDisplayText(question),
                timestamp = System.currentTimeMillis(),
                triggerSource = "debug_fixture_simulation",
                screenshotPath = "",
                structuredAnswerJson = QuestionProtocol.encode(answer),
                structuredRequestId = answer.requestId,
                fillReceiptJson = receiptJson
            )
        )
        return ok(buildJsonObject { put("requestId", answer.requestId); put("status", questionBridge.snapshot().status) })
    }

    private fun recordFixtureReceipt(body: String): DebugResponse {
        val receipt = runCatching { QuestionProtocol.decodeReceipt(body) }
            .getOrElse { return DebugResponse.error(400, "invalid_fill_receipt") }
        val saved = questionBridge.saveReceipt(receipt.requestId, receipt)
        if (!saved) return DebugResponse.error(409, "receipt_request_mismatch")
        results.attachStructuredReceipt(receipt.requestId, QuestionProtocol.encode(receipt))
        return ok(buildJsonObject {
            put("requestId", receipt.requestId)
            put("status", questionBridge.snapshot().status)
            put("applied", receipt.applied)
            put("verified", receipt.verified)
        })
    }

    private fun clearLatestResult(): DebugResponse {
        results.clear()
        return ok(buildJsonObject { put("cleared", "latest") })
    }

    private fun clearResultHistory(): DebugResponse {
        results.clearHistory()
        return ok(buildJsonObject { put("cleared", "history") })
    }

    private fun clearFixtureState(): DebugResponse {
        questionBridge.clear()
        return ok(buildJsonObject { put("cleared", "fixture") })
    }

    private fun triggerVolume(body: String): DebugResponse {
        val action = runCatching { Json.decodeFromString<VolumeTrigger>(body).action }
            .getOrElse { return DebugResponse.error(400, "invalid_action") }
        if (action !in io.github.lecheeel.tortoise.data.settings.VolumeShortcutAction.ALL) {
            return DebugResponse.error(422, "unsupported_action")
        }
        if (!VolumeKeyMonitorService.isRunning.value) return DebugResponse.error(409, "monitor_not_running")
        if (action == io.github.lecheeel.tortoise.data.settings.VolumeShortcutAction.SOLVE ||
            action == io.github.lecheeel.tortoise.data.settings.VolumeShortcutAction.QUICK_SOLVE
        ) {
            vibration.vibrateCaptureStart()
        }
        MonitorServiceCommands.requestVolumeShortcutAction(context, action)
        return ok(buildJsonObject { put("accepted", true); put("action", action) })
    }

    private fun setVolumeInputMode(body: String): DebugResponse {
        val name = runCatching { Json.decodeFromString<InputModeUpdate>(body).mode }
            .getOrElse { return DebugResponse.error(400, "invalid_input_mode") }
        val mode = VolumeInputMode.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: return DebugResponse.error(422, "unsupported_input_mode")
        if (mode == VolumeInputMode.XPOSED) {
            val status = XposedConnection.read(context).volume
            if (status != Availability.ACTIVE) return DebugResponse.error(409, status.name.lowercase())
        }
        preferences.setVolumeInputMode(mode)
        return ok(buildJsonObject { put("inputMode", mode.name) })
    }

    private fun setStructuredFillMode(body: String): DebugResponse {
        val name = runCatching { Json.decodeFromString<FillModeUpdate>(body).mode }
            .getOrElse { return DebugResponse.error(400, "invalid_fill_mode") }
        val mode = StructuredFillMode.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: return DebugResponse.error(422, "unsupported_fill_mode")
        if (mode == StructuredFillMode.XPOSED) {
            val status = XposedConnection.read(context).fill
            if (status != Availability.ACTIVE) return DebugResponse.error(409, status.name.lowercase())
        }
        preferences.setStructuredFillMode(mode)
        return ok(buildJsonObject { put("structuredFillMode", mode.name) })
    }

    private fun monitorState() = buildJsonObject {
        put("running", VolumeKeyMonitorService.isRunning.value)
        put("pausedByUser", MonitorServiceCommands.isPaused(context))
    }

    private suspend fun setMonitorRunning(running: Boolean): DebugResponse = monitorCommands.withLock {
        val accepted = withContext(Dispatchers.Main.immediate) {
            if (running) MonitorServiceCommands.startService(context) else MonitorServiceCommands.stopService(context)
        }
        val reached = accepted && withTimeoutOrNull(4_000) {
            VolumeKeyMonitorService.isRunning.first { it == running }
            true
        } == true
        DebugResponse(if (reached) 200 else 409, buildJsonObject {
            put("monitor", monitorState())
            if (!reached) put("error", if (accepted) "service_state_not_reached" else "service_command_rejected")
        })
    }

    private fun modelSettings() = buildJsonObject {
        val state = models.state.value
        put("storageUnavailable", state.storageUnavailable)
        putJsonArray("providers") {
            state.providers.forEach { (provider, catalog) ->
                add(buildJsonObject {
                    put("provider", provider.name)
                    put("catalogVerified", catalog.catalogVerified)
                    put("models", Json.encodeToJsonElement(catalog.models))
                })
            }
        }
        put("selections", Json.encodeToJsonElement(state.selections))
    }

    private fun selectModel(selection: Selection): DebugResponse {
        val (role, provider, modelId) = selection
        val reference = when {
            provider == null && modelId == null -> null
            provider != null && !modelId.isNullOrBlank() -> ModelReference(provider, modelId)
            else -> return DebugResponse.error(400, "provider_and_model_id_required")
        }
        models.select(role, reference)
        return ok(modelSettings())
    }

    private suspend fun checkProvider(provider: ProviderId): DebugResponse {
        val access = models.accessForRefresh(provider) ?: return DebugResponse.error(409, "provider_not_configured")
        val catalog = withTimeoutOrNull(20_000) { gateway.discover(provider, access.url, access.key) }
            ?: return DebugResponse.error(504, "provider_timeout")
        return ok(buildJsonObject {
            put("provider", provider.name)
            put("modelCount", catalog.size)
        })
    }

    private fun ok(body: JsonObject) = DebugResponse(200, body)

    @Serializable
    private data class Selection(val role: ModelRole, val provider: ProviderId? = null, val modelId: String? = null)

    @Serializable
    private data class ProviderCheck(val provider: ProviderId)

    @Serializable
    private data class VolumeTrigger(val action: String)

    @Serializable
    private data class InputModeUpdate(val mode: String)

    @Serializable
    private data class FillModeUpdate(val mode: String)
}
