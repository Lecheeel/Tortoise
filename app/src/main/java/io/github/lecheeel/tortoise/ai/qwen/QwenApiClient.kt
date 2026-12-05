@file:Suppress("DEPRECATION") // DashScope 3 ships the 2.x request and upload APIs here.

package io.github.lecheeel.tortoise.ai.qwen

import android.util.Log
import com.alibaba.dashscope.legacy_2x.aigc.generation.Generation
import com.alibaba.dashscope.legacy_2x.aigc.generation.GenerationParam
import com.alibaba.dashscope.legacy_2x.aigc.generation.GenerationResult
import com.alibaba.dashscope.legacy_2x.aigc.multimodalconversation.MultiModalConversation
import com.alibaba.dashscope.legacy_2x.aigc.multimodalconversation.MultiModalConversationParam
import com.alibaba.dashscope.legacy_2x.aigc.multimodalconversation.MultiModalConversationResult
import com.alibaba.dashscope.legacy_2x.common.Message
import com.alibaba.dashscope.legacy_2x.common.MultiModalMessage
import com.alibaba.dashscope.legacy_2x.common.Role
import com.alibaba.dashscope.legacy_2x.exception.ApiException
import com.alibaba.dashscope.legacy_2x.exception.InputRequiredException
import com.alibaba.dashscope.legacy_2x.exception.NoApiKeyException
import com.alibaba.dashscope.legacy_2x.exception.UploadFileException
import com.alibaba.dashscope.legacy_2x.utils.Constants
import io.github.lecheeel.tortoise.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Client for interacting with DashScope native SDK for Qwen models.
 *
 * Supports two modes:
 * - Single-stage: vision model reads the image and answers directly.
 * - Two-stage: vision model describes the question, then text-only Qwen3.7-Max reasons over
 *   that description for the final answer.
 */
class QwenApiClient {

    private val visionConversation = MultiModalConversation()
    private val textGeneration = Generation()

    /**
     * Single-stage mode: vision model reads the image and produces the final answer directly.
     */
    suspend fun analyzeImage(
        imageFile: File,
        knowledgeBase: String? = null,
        visionModel: String = QwenModels.DEFAULT_VISION_MODEL
    ): Result<String> = withContext(Dispatchers.IO) {
        Log.i(TAG, "Single-stage: analyzing image with $visionModel")
        validateApiKey()?.let { return@withContext Result.failure(it) }

        val messages = buildVisionMessages(
            imageFile = imageFile,
            systemPrompt = QwenPrompts.singleStageSystem(knowledgeBase),
            userPrompt = QwenPrompts.SINGLE_USER_PROMPT
        )

        executeVisionCall(
            stageName = visionModel,
            model = visionModel,
            messages = messages,
            temperature = SINGLE_STAGE_TEMPERATURE,
            thinkingBudget = SINGLE_STAGE_THINKING_BUDGET
        )
    }

    /**
     * Two-stage, step 1: vision model describes the question content for downstream reasoning.
     */
    suspend fun analyzeImageForVision(
        imageFile: File,
        visionModel: String = QwenModels.DEFAULT_VISION_MODEL
    ): Result<String> = withContext(Dispatchers.IO) {
        Log.i(TAG, "Two-stage step 1: vision analysis with $visionModel")
        validateApiKey()?.let { return@withContext Result.failure(it) }

        val messages = buildVisionMessages(
            imageFile = imageFile,
            systemPrompt = QwenPrompts.VISION_SYSTEM_PROMPT,
            userPrompt = QwenPrompts.VISION_USER_PROMPT
        )

        executeVisionCall(
            stageName = "$visionModel-vision",
            model = visionModel,
            messages = messages,
            temperature = VISION_TEMPERATURE,
            thinkingBudget = VISION_THINKING_BUDGET
        )
    }

    /**
     * Two-stage, step 2: text-only Qwen3.7-Max receives the vision description as reference
     * and produces the final answer with deep reasoning.
     */
    suspend fun analyzeWithMax(
        visionAnalysis: String,
        knowledgeBase: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        Log.i(TAG, "Two-stage step 2: text reasoning with ${QwenModels.MODEL_37_MAX} (kb=${knowledgeBase != null})")
        validateApiKey()?.let { return@withContext Result.failure(it) }

        val messages = listOf(
            Message.builder()
                .role(Role.SYSTEM.getValue())
                .content(QwenPrompts.solverSystem(knowledgeBase))
                .build(),
            Message.builder()
                .role(Role.USER.getValue())
                .content(QwenPrompts.solverUser(visionAnalysis))
                .build()
        )

        executeTextCall(
            stageName = QwenModels.MODEL_37_MAX,
            model = QwenModels.MODEL_37_MAX,
            messages = messages,
            temperature = SOLVER_TEMPERATURE,
            thinkingBudget = SOLVER_THINKING_BUDGET
        )
    }

    private fun executeVisionCall(
        stageName: String,
        model: String,
        messages: List<MultiModalMessage>,
        temperature: Float,
        thinkingBudget: Int
    ): Result<String> {
        val startTime = System.currentTimeMillis()
        return try {
            val param = MultiModalConversationParam.builder()
                .apiKey(BuildConfig.DASHSCOPE_API_KEY)
                .model(model)
                .messages(messages)
                .temperature(temperature)
                .enableThinking(true)
                .thinkingBudget(thinkingBudget)
                .build()

            val result = visionConversation.call(param)
            val elapsed = System.currentTimeMillis() - startTime
            parseVisionResult(result, stageName, elapsed)
        } catch (e: NoApiKeyException) {
            Log.e(TAG, "$stageName API key missing", e)
            Result.failure(IOException("DashScope API Key 未配置"))
        } catch (e: UploadFileException) {
            Log.e(TAG, "$stageName image upload failed", e)
            Result.failure(IOException("图片上传失败: ${e.message}"))
        } catch (e: InputRequiredException) {
            Log.e(TAG, "$stageName input validation failed", e)
            Result.failure(IOException("请求参数无效: ${e.message}"))
        } catch (e: ApiException) {
            Log.e(TAG, "$stageName API error", e)
            Result.failure(IOException("$stageName API 调用失败: ${e.message}"))
        } catch (e: IOException) {
            Log.e(TAG, "$stageName network error", e)
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "$stageName unexpected error", e)
            Result.failure(e)
        }
    }

    private fun executeTextCall(
        stageName: String,
        model: String,
        messages: List<Message>,
        temperature: Float = SOLVER_TEMPERATURE,
        thinkingBudget: Int = SOLVER_THINKING_BUDGET
    ): Result<String> {
        val startTime = System.currentTimeMillis()
        return try {
            val param = GenerationParam.builder()
                .apiKey(BuildConfig.DASHSCOPE_API_KEY)
                .model(model)
                .messages(messages)
                .resultFormat(GenerationParam.ResultFormat.MESSAGE)
                .temperature(temperature)
                .enableThinking(true)
                .thinkingBudget(thinkingBudget)
                .build()

            val result = textGeneration.call(param)
            val elapsed = System.currentTimeMillis() - startTime
            parseTextResult(result, stageName, elapsed)
        } catch (e: NoApiKeyException) {
            Log.e(TAG, "$stageName API key missing", e)
            Result.failure(IOException("DashScope API Key 未配置"))
        } catch (e: InputRequiredException) {
            Log.e(TAG, "$stageName input validation failed", e)
            Result.failure(IOException("请求参数无效: ${e.message}"))
        } catch (e: ApiException) {
            Log.e(TAG, "$stageName API error", e)
            Result.failure(IOException("$stageName API 调用失败: ${e.message}"))
        } catch (e: IOException) {
            Log.e(TAG, "$stageName network error", e)
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "$stageName unexpected error", e)
            Result.failure(e)
        }
    }

    private fun parseTextResult(
        result: GenerationResult,
        stageName: String,
        elapsed: Long
    ): Result<String> {
        if (result.statusCode != null && result.statusCode != 200) {
            Log.e(TAG, "$stageName API failed (${result.statusCode}): ${result.message}")
            return Result.failure(
                IOException("$stageName API returned ${result.statusCode}: ${result.message}")
            )
        }

        val content = result.output?.choices
            ?.firstOrNull()
            ?.message
            ?.content
            ?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IOException("No content in $stageName response"))

        Log.i(TAG, "$stageName completed (${content.length} chars, ${elapsed}ms)")
        return Result.success(content)
    }

    private fun parseVisionResult(
        result: MultiModalConversationResult,
        stageName: String,
        elapsed: Long
    ): Result<String> {
        if (result.statusCode != null && result.statusCode != 200) {
            Log.e(TAG, "$stageName API failed (${result.statusCode}): ${result.message}")
            return Result.failure(
                IOException("$stageName API returned ${result.statusCode}: ${result.message}")
            )
        }

        val contentItems = result.output?.choices
            ?.firstOrNull()
            ?.message
            ?.content
            ?: return Result.failure(IOException("No content in $stageName response"))

        val content = contentItems.mapNotNull { item ->
            item["text"]?.toString()
        }.joinToString("\n").trim()

        if (content.isBlank()) {
            return Result.failure(IOException("No text content in $stageName response"))
        }

        Log.i(TAG, "$stageName completed (${content.length} chars, ${elapsed}ms)")
        return Result.success(content)
    }

    private fun buildVisionMessages(
        imageFile: File,
        systemPrompt: String,
        userPrompt: String
    ): List<MultiModalMessage> {
        val systemMessage = MultiModalMessage.builder()
            .role(Role.SYSTEM.getValue())
            .content(listOf(mapOf("text" to systemPrompt)))
            .build()

        val userMessage = MultiModalMessage.builder()
            .role(Role.USER.getValue())
            .content(
                listOf(
                    mapOf("image" to imageFile.absolutePath),
                    mapOf("text" to userPrompt)
                )
            )
            .build()

        return listOf(systemMessage, userMessage)
    }

    private fun validateApiKey(): IOException? {
        return if (BuildConfig.DASHSCOPE_API_KEY.isBlank()) {
            IOException("DashScope API Key 未配置，请在 local.properties 中设置 DASHSCOPE_API_KEY")
        } else {
            null
        }
    }

    companion object {
        private const val TAG = "QwenApiClient"

        init {
            // The SDK uses this URL for both generation and local image upload credentials.
            if (BuildConfig.DASHSCOPE_BASE_URL.isNotBlank()) {
                Constants.baseHttpApiUrl = BuildConfig.DASHSCOPE_BASE_URL
            }
        }

        private const val SINGLE_STAGE_TEMPERATURE = 0.1f
        private const val SINGLE_STAGE_THINKING_BUDGET = 32768
        private const val VISION_TEMPERATURE = 0.0f
        private const val VISION_THINKING_BUDGET = 8192
        private const val SOLVER_TEMPERATURE = 0.1f
        private const val SOLVER_THINKING_BUDGET = 81920
    }
}
