package io.github.lecheeel.tortoise.ai

import android.content.Context
import android.util.Log
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.ai.model.ModelSettingsRepository
import io.github.lecheeel.tortoise.ai.model.ProviderException
import io.github.lecheeel.tortoise.ai.model.ProviderFailure
import io.github.lecheeel.tortoise.ai.model.ScreenshotSolver
import io.github.lecheeel.tortoise.ai.model.StructuredQuestionSolver
import io.github.lecheeel.tortoise.ai.model.toDisplayText
import io.github.lecheeel.tortoise.core.question.QuestionProtocol
import io.github.lecheeel.tortoise.data.questions.QuestionBridgeStore
import io.github.lecheeel.tortoise.data.knowledge.KnowledgeLibrary
import io.github.lecheeel.tortoise.data.settings.StructuredFillMode
import io.github.lecheeel.tortoise.ai.model.messageRes
import io.github.lecheeel.tortoise.core.answer.AnswerNormalizer
import io.github.lecheeel.tortoise.data.results.AiResult
import io.github.lecheeel.tortoise.data.results.LatestResultRepository
import io.github.lecheeel.tortoise.data.settings.UserPreferences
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
    private val vibrationHelper: VibrationHelper,
    private val questionSolver: StructuredQuestionSolver,
    private val questionBridgeStore: QuestionBridgeStore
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

    fun solveStructuredQuestion(quick: Boolean = false) {
        val page = questionBridgeStore.snapshot()
        if (!page.hostActive || page.questionJson.isBlank()) {
            resultRepository.saveError(context.getString(R.string.model_error_no_active_question))
            return
        }
        scope.launch { processStructuredQuestion(page.questionJson, quick) }
    }

    fun submitStructuredQuestion(questionJson: String, quick: Boolean = false) {
        scope.launch { processStructuredQuestion(questionJson, quick) }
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
        val prefs = userPreferences.preferences.value
        val plan = models.plan(prefs, quick) ?: run {
            resultRepository.saveError(missingModelMessage(prefs, quick))
            return
        }
        val processedFile = compressIfNeeded(file) ?: return
        try {
            val content = solver.solve(
                plan, processedFile, prefs.knowledgeBase, prefs.thinkingDepth, KnowledgeLibrary.get(context).batches()
            )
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

    private suspend fun processStructuredQuestion(questionJson: String, quick: Boolean) {
        val questions = runCatching { QuestionProtocol.decodeQuestionSet(questionJson) }.getOrElse {
            resultRepository.saveError("页面题目结构无效")
            return
        }
        if (!questionBridgeStore.markProcessing(questions.requestId)) return
        val prefs = userPreferences.preferences.value
        val plan = models.plan(prefs, quick) ?: run {
            val message = missingModelMessage(prefs, quick)
            questionBridgeStore.fail(questions.requestId, message)
            resultRepository.saveError(message)
            return
        }
        try {
            val answer = questionSolver.solve(
                plan, questions, prefs.knowledgeBase, prefs.thinkingDepth, KnowledgeLibrary.get(context).batches()
            )
            val answerText = answer.toDisplayText(questions)
            if (!questionBridgeStore.complete(questions.requestId, answer)) {
                throw ProviderException(ProviderFailure.RESPONSE)
            }
            val receiptJson = questionBridgeStore.snapshot().receiptJson.takeIf(String::isNotBlank)
            resultRepository.saveResult(
                AiResult(
                    answer = answerText,
                    timestamp = System.currentTimeMillis(),
                    triggerSource = if (quick) "xposed_structured_quick" else "xposed_structured",
                    screenshotPath = "",
                    structuredAnswerJson = QuestionProtocol.encode(answer),
                    structuredRequestId = questions.requestId,
                    fillReceiptJson = receiptJson
                )
            )
            questionBridgeStore.snapshot().receiptJson.takeIf(String::isNotBlank)?.let { receipt ->
                resultRepository.attachStructuredReceipt(questions.requestId, receipt)
            }
            executeStructuredShortcuts(answerText)
            vibrationHelper.vibrateAiSuccessWithAnswer(answerText)
        } catch (e: CancellationException) {
            questionBridgeStore.fail(questions.requestId, "")
            throw e
        } catch (e: ProviderException) {
            if (questionBridgeStore.snapshot().requestId != questions.requestId) return
            val message = context.getString(e.kind.messageRes())
            questionBridgeStore.fail(questions.requestId, message)
            resultRepository.saveError(message)
        } catch (e: Exception) {
            if (questionBridgeStore.snapshot().requestId != questions.requestId) return
            Log.e(TAG, "Structured question processing failed", e)
            val message = context.getString(R.string.model_error_processing)
            questionBridgeStore.fail(questions.requestId, message)
            resultRepository.saveError(message)
        }
    }

    private fun missingModelMessage(preferences: UserPreferences, quickShortcut: Boolean): String =
        context.getString(if (quickShortcut) R.string.model_error_quick_required else preferences.solveModel.requiredMessageRes)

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

    private fun executeStructuredShortcuts(answer: String) {
        val prefs = userPreferences.preferences.value
        if (prefs.copyToClipboardEnabled) clipboardHelper.copyToClipboard(answer)
        if (prefs.rootInputEnabled && prefs.structuredFillMode != StructuredFillMode.XPOSED) {
            rootInputHelper.injectTextAsInput(answer)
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
