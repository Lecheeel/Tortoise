package io.github.lecheeel.tortoise.ai.model

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class ModelGateway(private val client: Call.Factory = httpClient) {
    suspend fun discover(provider: ProviderId, address: String, apiKey: String): List<CatalogModel> {
        val request = request(address, "models", apiKey).get().build()
        val models = parseCatalog(provider, execute(request))
        if (models.isEmpty()) throw ProviderException(ProviderFailure.NO_MODELS)
        return models
    }

    suspend fun generate(
        access: ModelAccess,
        system: String,
        prompt: String,
        image: File? = null,
        depth: ThinkingDepth = ThinkingDepth.AUTO,
        referenceImages: List<String> = emptyList()
    ): String {
        val isResponses = access.provider == ProviderId.OPENAI
        val imageUrl = image?.let(::imageDataUrl)
        val payload = generationPayload(access.modelId, system, prompt, imageUrl, isResponses, access.provider, depth, referenceImages)
        val request = request(access.url, if (isResponses) "responses" else "chat/completions", access.key)
            .post(payload.toString().toRequestBody(JSON_TYPE)).build()
        return parseAnswer(execute(request), isResponses)
    }

    private fun request(address: String, route: String, key: String): Request.Builder {
        return Request.Builder().url("${normalizeAddress(address)}/$route")
            .header("Authorization", "Bearer ${validateApiKey(key)}")
            .header("Accept", "application/json")
    }

    private suspend fun execute(request: Request): String = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(ProviderException(ProviderFailure.NETWORK))
            }

            override fun onResponse(call: Call, response: Response) {
                val result = try {
                    response.use {
                        val failure = when (it.code) {
                            in 200..299 -> null
                            401, 403 -> ProviderFailure.AUTHENTICATION
                            429 -> ProviderFailure.RATE_LIMIT
                            400, 404, 405, 413, 422 -> ProviderFailure.UNSUPPORTED
                            else -> ProviderFailure.SERVICE
                        }
                        if (failure != null) throw ProviderException(failure)
                        it.body.string()
                    }
                } catch (e: IOException) {
                    continuation.resumeWithException(e as? ProviderException ?: ProviderException(ProviderFailure.NETWORK))
                    return
                }
                continuation.resume(result)
            }
        })
    }

    private fun imageDataUrl(image: File): String {
        val mime = when (image.extension.lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            else -> "image/png"
        }
        return "data:$mime;base64,${Base64.getEncoder().encodeToString(image.readBytes())}"
    }

    companion object {
        private val JSON_TYPE = "application/json".toMediaType()
        private val httpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .callTimeout(120, TimeUnit.SECONDS)
            .readTimeout(110, TimeUnit.SECONDS)
            .build()

        fun normalizeAddress(value: String): String {
            val url = value.trim().toHttpUrlOrNull()
            if (url == null || !url.isHttps || url.username.isNotEmpty() || url.password.isNotEmpty() ||
                url.query != null || url.fragment != null
            ) throw ProviderException(ProviderFailure.ADDRESS)
            return url.toString().trimEnd('/')
        }

        fun validateApiKey(value: String): String {
            if (value.isBlank() || value.any { it.code !in 33..126 }) {
                throw ProviderException(ProviderFailure.KEY_REQUIRED)
            }
            return value
        }
    }
}

internal fun generationPayload(
    model: String,
    system: String,
    prompt: String,
    imageUrl: String?,
    responses: Boolean,
    provider: ProviderId = if (responses) ProviderId.OPENAI else ProviderId.CUSTOM,
    depth: ThinkingDepth = ThinkingDepth.AUTO,
    referenceImages: List<String> = emptyList()
): JsonObject = buildJsonObject {
    val images = listOfNotNull(imageUrl) + referenceImages
    put("model", model)
    putThinkingDepth(provider, model, depth)
    if (responses) {
        put("store", false)
        put("instructions", system)
        putJsonArray("input") {
            add(buildJsonObject {
                put("role", "user")
                putJsonArray("content") {
                    add(textPart("input_text", prompt))
                    images.forEach { image -> add(buildJsonObject {
                        put("type", "input_image")
                        put("image_url", image)
                    }) }
                }
            })
        }
    } else {
        putJsonArray("messages") {
            add(buildJsonObject {
                put("role", "system")
                put("content", system)
            })
            add(buildJsonObject {
                put("role", "user")
                if (images.isEmpty()) {
                    put("content", prompt)
                } else {
                    putJsonArray("content") {
                        add(textPart("text", prompt))
                        images.forEach { image -> add(buildJsonObject {
                            put("type", "image_url")
                            putJsonObject("image_url") { put("url", image) }
                        }) }
                    }
                }
            })
        }
    }
}

private fun textPart(type: String, content: String): JsonObject = buildJsonObject {
    put("type", type)
    put("text", content)
}
