package io.github.lecheeel.tortoise.service

import android.content.Context
import android.util.Log
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.ai.AiProcessingCoordinator
import io.github.lecheeel.tortoise.ai.model.ModelGateway
import io.github.lecheeel.tortoise.ai.model.ModelSettingsRepository
import io.github.lecheeel.tortoise.ai.model.ScreenshotSolver
import io.github.lecheeel.tortoise.ai.model.StructuredQuestionSolver
import io.github.lecheeel.tortoise.data.questions.QuestionBridgeStore
import io.github.lecheeel.tortoise.data.results.LatestResultRepository
import io.github.lecheeel.tortoise.data.screenshots.FileRepository
import io.github.lecheeel.tortoise.data.settings.UserPreferencesRepository
import io.github.lecheeel.tortoise.data.settings.VolumeInputMode
import io.github.lecheeel.tortoise.data.settings.VolumeShortcutAction
import io.github.lecheeel.tortoise.feedback.VibrationHelper
import io.github.lecheeel.tortoise.root.RootClipboardHelper
import io.github.lecheeel.tortoise.root.RootInputHelper
import io.github.lecheeel.tortoise.root.ScreenshotHelper
import java.io.File

/** Owns the capture and answer workflow for the lifetime of the monitoring service. */
internal class MonitorActions(context: Context) {

    private lateinit var screenshotHelper: ScreenshotHelper
    private lateinit var aiProcessingCoordinator: AiProcessingCoordinator
    private lateinit var latestResultRepository: LatestResultRepository
    private lateinit var appContext: Context
    private lateinit var userPreferencesRepository: UserPreferencesRepository
    private lateinit var vibrationHelper: VibrationHelper
    private val rootInputHelper = RootInputHelper()

    init {
        try {
            initialize(context)
        } catch (e: Exception) {
            cleanup()
            throw e
        }
    }

    private fun initialize(context: Context) {
        appContext = context.applicationContext
        latestResultRepository = LatestResultRepository(context)
        userPreferencesRepository = UserPreferencesRepository(context)
        vibrationHelper = VibrationHelper(context, userPreferencesRepository)
        aiProcessingCoordinator = AiProcessingCoordinator(
            context = context.applicationContext,
            models = ModelSettingsRepository.get(context),
            solver = ScreenshotSolver(ModelGateway()),
            resultRepository = latestResultRepository,
            clipboardHelper = RootClipboardHelper(context),
            rootInputHelper = rootInputHelper,
            userPreferences = userPreferencesRepository,
            vibrationHelper = vibrationHelper,
            questionSolver = StructuredQuestionSolver(ModelGateway()),
            questionBridgeStore = QuestionBridgeStore(context)
        )
        screenshotHelper = ScreenshotHelper(FileRepository(context)).apply {
            setCallback(object : ScreenshotHelper.ScreenshotCallback {
                override fun onScreenshotSuccess(file: File, triggerSource: String) {
                    Log.i(TAG, "Screenshot success, submitting for AI analysis: ${file.name}")
                    aiProcessingCoordinator.submitForAnalysis(file, triggerSource)
                }

                override fun onScreenshotFailure(error: String) {
                    Log.e(TAG, "Screenshot failed: $error")
                    latestResultRepository.saveError(appContext.getString(R.string.model_error_capture))
                }
            })
        }
    }

    fun capture(triggerSource: String) {
        Log.d(TAG, "Screenshot capture requested from: $triggerSource")

        try {
            screenshotHelper.enqueueCapture(triggerSource)

            // Log statistics
            val stats = screenshotHelper.getStatistics()
            Log.d(TAG, "Capture statistics: $stats")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enqueue screenshot capture", e)
            latestResultRepository.saveError(appContext.getString(R.string.model_error_capture))
        }
    }

    /**
     * Replays the configured output shortcuts with the latest saved answer.
     */
    fun refillLatestAnswer() {
        Log.d(TAG, "Manual latest-answer refill requested")

        try {
            aiProcessingCoordinator.refillLatestAnswer()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to refill latest answer", e)
        }
    }

    /**
     * Executes a configured volume-key shortcut action.
     */
    fun executeVolumeShortcut(shortcutAction: String) {
        val normalized = VolumeShortcutAction.normalize(shortcutAction)
        val useStructuredQuestion = userPreferencesRepository.preferences.value.volumeInputMode == VolumeInputMode.XPOSED
        if (normalized == VolumeShortcutAction.SOLVE || normalized == VolumeShortcutAction.QUICK_SOLVE) {
            vibrationHelper.vibrateCaptureStart()
        }
        when (normalized) {
            VolumeShortcutAction.SOLVE -> if (useStructuredQuestion) {
                aiProcessingCoordinator.solveStructuredQuestion()
            } else capture(TRIGGER_SOURCE_VOLUME_KEY)
            VolumeShortcutAction.QUICK_SOLVE -> if (useStructuredQuestion) {
                aiProcessingCoordinator.solveStructuredQuestion(quick = true)
            } else capture(AiProcessingCoordinator.QUICK_TRIGGER)
            VolumeShortcutAction.REFILL -> refillLatestAnswer()
            VolumeShortcutAction.REPLAY_HAPTIC -> handleReplayLatestAnswerHapticRequest()
            VolumeShortcutAction.REFILL_AND_REPLAY_HAPTIC -> handleRefillLatestAnswerAndReplayHapticRequest()
            VolumeShortcutAction.CLEAR_INPUT -> handleClearFocusedInputRequest()
            VolumeShortcutAction.NONE -> Log.d(TAG, "Volume shortcut action is none")
        }
    }

    fun processStructuredQuestion(questionJson: String) {
        aiProcessingCoordinator.submitStructuredQuestion(questionJson)
    }

    /**
     * Replays the latest saved answer as answer-pattern haptics.
     */
    private fun handleReplayLatestAnswerHapticRequest() {
        Log.d(TAG, "Latest-answer haptic replay requested")

        try {
            aiProcessingCoordinator.replayLatestAnswerHaptic()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to replay latest answer haptic", e)
        }
    }

    /**
     * Refills the latest saved answer, then replays answer-pattern haptics when the answer is A-F.
     */
    private fun handleRefillLatestAnswerAndReplayHapticRequest() {
        Log.d(TAG, "Latest-answer refill and haptic replay requested")

        try {
            aiProcessingCoordinator.refillLatestAnswerAndReplayHaptic()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to refill latest answer and replay haptic", e)
        }
    }

    /**
     * Clears the currently focused input field through the accessibility service.
     */
    private fun handleClearFocusedInputRequest() {
        Log.d(TAG, "Focused-input clear requested")

        try {
            val ok = rootInputHelper.clearFocusedInput()
            if (!ok) Log.w(TAG, "Failed to clear focused input")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear focused input", e)
        }
    }

    fun cleanup() {
        if (::screenshotHelper.isInitialized) screenshotHelper.cleanup()
        if (::aiProcessingCoordinator.isInitialized) aiProcessingCoordinator.cleanup()
        if (::latestResultRepository.isInitialized) latestResultRepository.cleanup()
        if (::userPreferencesRepository.isInitialized) userPreferencesRepository.cleanup()
    }

    private companion object {
        const val TAG = "VolumeKeyMonitorSvc"
        const val TRIGGER_SOURCE_VOLUME_KEY = "volume_key"
    }
}
