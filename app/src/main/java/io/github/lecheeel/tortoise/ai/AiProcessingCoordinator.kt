package io.github.lecheeel.tortoise.ai

import android.content.Context
import android.util.Log
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.ai.model.ModelSettingsRepository
import io.github.lecheeel.tortoise.ai.model.ProviderException
import io.github.lecheeel.tortoise.ai.model.ProviderFailure
import io.github.lecheeel.tortoise.ai.model.ScreenshotSolver
import io.github.lecheeel.tortoise.ai.model.messageRes
import io.github.lecheeel.tortoise.core.answer.AnswerNormalizer
import io.github.lecheeel.tortoise.data.results.AiResult
import io.github.lecheeel.tortoise.data.results.LatestResultRepository
import io.github.lecheeel.tortoise.data.settings.UserPreferencesRepository
import io.github.lecheeel.tortoise.root.RootClipboardHelper
import io.github.lecheeel.tortoise.root.RootInputHelper
import io.github.lecheeel.tortoise.feedback.VibrationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

internal class AiProcessingCoordinator(
    private val context: Context,
    private val models: ModelSettingsRepository,
    private val solver: ScreenshotSolver,
    private val resultRepository: LatestResultRepository,
    private val clipboardHelper: RootClipboardHelper,
    private val rootInputHelper: RootInputHelper,
    private val userPreferences: UserPreferencesRepository,
    private val vibrationHelper: VibrationHelper
) {

    private val scope = CoroutineScope(
        SupervisorJob() +
        Dispatchers.IO +
        CoroutineExceptionHandler { _, throwable ->
            Log.e(TAG, "Unhandled exception in AI processing coroutine", throwable)
            resultRepository.saveError(context.getString(R.string.model_error_processing))
        }
    )

    fun submitForAnalysis(file: File, triggerSource: String) {
        Log.i(TAG, "Submitting screenshot for analysis: ${file.name}")
        scope.launch { processScreenshot(file, triggerSource) }
    }

    fun refillLatestAnswer() {
        scope.launch {
            val answer = resultRepository.latestResult.value?.answer?.takeIf { it.isNotBlank() }
            if (answer == null) {
                Log.w(TAG, "No latest answer available for manual refill")
                resultRepository.saveError("暂无可重复填充的答案")
                return@launch
            }

            Log.i(TAG, "Manually refilling latest answer (length=${answer.length} chars)")
            executeShortcuts(answer)
        }
    }

    fun refillLatestAnswerAndReplayHaptic() {
        scope.launch {
            val answer = resultRepository.latestResult.value?.answer?.takeIf { it.isNotBlank() }
            if (answer == null) {
                Log.w(TAG, "No latest answer available for refill and haptic replay")
                resultRepository.saveError("暂无可重复填充的答案")
                return@launch
            }

            Log.i(TAG, "Refilling latest answer and replaying haptic if supported")
            executeShortcuts(answer)
            vibrationHelper.replayLatestAnswer(answer)
        }
    }

    fun replayLatestAnswerHaptic() {
        scope.launch {
            val answer = resultRepository.latestResult.value?.answer?.takeIf { it.isNotBlank() }
            if (answer == null) {
                Log.w(TAG, "No latest answer available for haptic replay")
                resultRepository.saveError("暂无可回放震感的答案")
                return@launch
            }

            Log.i(TAG, "Replaying latest answer haptic (length=${answer.length} chars)")
            val ok = vibrationHelper.replayLatestAnswer(answer)
            if (!ok) {
                resultRepository.saveError("当前答案不支持震感回放")
            }
        }
    }

    // ── Pipeline ────────────────────────────────────────────────────────

    private suspend fun processScreenshot(file: File, triggerSource: String) {
        val quick = triggerSource == QUICK_TRIGGER
        val plan = models.plan(quick) ?: run {
            resultRepository.saveError(context.getString(
                if (quick) R.string.model_error_quick_required else R.string.model_error_primary_required
            ))
            return
        }
        val processedFile = compressIfNeeded(file) ?: return
        try {
            val knowledgeBase = userPreferences.preferences.value.knowledgeBase
            val content = solver.solve(plan, processedFile, knowledgeBase)
            val finalAnswer = normalizeAnswer(content)
            if (finalAnswer.isBlank()) {
                throw ProviderException(ProviderFailure.RESPONSE)
            }
            saveResult(finalAnswer, triggerSource, file)
            executeShortcuts(finalAnswer)
            vibrationHelper.vibrateAiSuccessWithAnswer(finalAnswer)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProviderException) {
            Log.e(TAG, "Model processing failed: ${e.kind}", e)
            resultRepository.saveError(context.getString(e.kind.messageRes()))
        } catch (e: Exception) {
            Log.e(TAG, "Model processing failed", e)
            resultRepository.saveError(context.getString(R.string.model_error_processing))
        } finally {
            if (processedFile != file) processedFile.delete()
        }
    }

    /**
     * Compresses image if it exceeds the API size limit.
     * Returns null (and saves error) on failure.
     */
    private fun compressIfNeeded(file: File): File? {
        return try {
            ImageCompressor.ensureFileSizeLimit(file)
        } catch (e: Exception) {
            Log.e(TAG, "Image compression failed", e)
            resultRepository.saveError(context.getString(R.string.model_error_image))
            null
        }
    }

    /**
     * Normalizes model output into the final answer content.
     * The model protocol wrapper is used only for parsing and validation; UI, clipboard, and
     * input injection receive the content inside the final-answer tags.
     */
    private fun normalizeAnswer(content: String): String {
        val normalized = AnswerNormalizer.normalize(content)
        if (normalized.wasRepaired) {
            Log.w(TAG, "Model output required normalization; issues=${normalized.validation.issues}")
        }
        return normalized.answer
    }

    private fun saveResult(answer: String, triggerSource: String, file: File) {
        resultRepository.saveResult(
            AiResult(
                answer = answer,
                timestamp = System.currentTimeMillis(),
                triggerSource = triggerSource,
                screenshotPath = file.absolutePath
            )
        )
    }

    /**
     * Executes clipboard copy and/or root input injection based on preferences.
     */
    private fun executeShortcuts(answer: String) {
        val prefs = userPreferences.preferences.value

        if (prefs.copyToClipboardEnabled) {
            val ok = clipboardHelper.copyToClipboard(answer)
            if (!ok) Log.w(TAG, "Failed to copy to clipboard")
        }

        if (prefs.rootInputEnabled) {
            val ok = rootInputHelper.injectTextAsInput(answer)
            if (!ok) Log.w(TAG, "Failed to inject input")
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────

    fun cleanup() {
        scope.cancel()
        Log.d(TAG, "AiProcessingCoordinator cleaned up")
    }

    companion object {
        const val QUICK_TRIGGER = "volume_key_quick"
        private const val TAG = "AiProcessingCoord"
    }
}
