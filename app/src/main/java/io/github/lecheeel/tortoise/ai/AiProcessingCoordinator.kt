package io.github.lecheeel.tortoise.ai

import android.util.Log
import io.github.lecheeel.tortoise.core.answer.AnswerNormalizer
import io.github.lecheeel.tortoise.data.results.AiResult
import io.github.lecheeel.tortoise.data.results.LatestResultRepository
import io.github.lecheeel.tortoise.data.settings.UserPreferencesRepository
import io.github.lecheeel.tortoise.ai.qwen.QwenApiClient
import io.github.lecheeel.tortoise.root.RootClipboardHelper
import io.github.lecheeel.tortoise.root.RootInputHelper
import io.github.lecheeel.tortoise.feedback.VibrationHelper
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

/**
 * Coordinator for AI-based screenshot analysis workflow.
 *
 * Supports two modes depending on user preferences:
 * - Single-stage: vision model reads the image and answers directly.
 * - Two-stage: vision model describes the question, then text-only Qwen3.7-Max reasons over
 *   that description for the final answer.
 */
class AiProcessingCoordinator(
    private val qwenApiClient: QwenApiClient,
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
            resultRepository.saveError("处理异常: ${throwable.message}")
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
        try {
            val processedFile = compressIfNeeded(file) ?: return
            val prefs = userPreferences.preferences.value

            val content = if (prefs.useMaxStage) {
                runTwoStage(processedFile, prefs.visionModel, prefs.knowledgeBase)
            } else {
                runSingleStage(processedFile, prefs.visionModel, prefs.knowledgeBase)
            } ?: return

            val finalAnswer = normalizeAnswer(content)
            saveResult(finalAnswer, triggerSource, file)
            executeShortcuts(finalAnswer)
            vibrationHelper.vibrateAiSuccessWithAnswer(finalAnswer)

            Log.i(TAG, "AI processing pipeline completed successfully")
        } catch (e: IOException) {
            Log.e(TAG, "Network error during processing", e)
            resultRepository.saveError("网络错误: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to process screenshot", e)
            resultRepository.saveError("处理失败: ${e.message}")
        }
    }

    /**
     * Single-stage: vision model reads the image and produces the final answer directly.
     */
    private suspend fun runSingleStage(
        file: File,
        visionModel: String,
        knowledgeBase: String?
    ): String? {
        Log.i(TAG, "Single-stage mode with $visionModel")
        val result = qwenApiClient.analyzeImage(file, knowledgeBase, visionModel)
        if (result.isFailure) {
            Log.e(TAG, "Single-stage analysis failed", result.exceptionOrNull())
            resultRepository.saveError("分析失败: ${result.exceptionOrNull()?.message}")
            return null
        }
        return result.getOrThrow()
    }

    /**
     * Two-stage: vision model describes the question, then text-only Qwen3.7-Max reasons over
     * that description for the final answer.
     */
    private suspend fun runTwoStage(
        file: File,
        visionModel: String,
        knowledgeBase: String?
    ): String? {
        Log.i(TAG, "Two-stage mode: $visionModel vision -> Qwen3.7-Max text reasoning")

        val visionResult = qwenApiClient.analyzeImageForVision(file, visionModel)
        if (visionResult.isFailure) {
            Log.e(TAG, "Two-stage step 1 (vision) failed", visionResult.exceptionOrNull())
            resultRepository.saveError("视觉理解失败: ${visionResult.exceptionOrNull()?.message}")
            return null
        }

        val maxResult = qwenApiClient.analyzeWithMax(visionResult.getOrThrow(), knowledgeBase)
        if (maxResult.isFailure) {
            Log.e(TAG, "Two-stage step 2 (max) failed", maxResult.exceptionOrNull())
            resultRepository.saveError("深度分析失败: ${maxResult.exceptionOrNull()?.message}")
            return null
        }

        return maxResult.getOrThrow()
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
            resultRepository.saveError("图片压缩失败: ${e.message}")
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
        private const val TAG = "AiProcessingCoord"
    }
}
