package io.github.lecheeel.tortoise.ai.model

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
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

    suspend fun generate(access: ModelAccess, system: String, prompt: String, image: File? = null): String {
        val isResponses = access.provider == ProviderId.OPENAI
        val imageUrl = image?.let(::imageDataUrl)
        val payload = generationPayload(access.modelId, system, prompt, imageUrl, isResponses)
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
    responses: Boolean
): JsonObject = buildJsonObject {
    put("model", model)
    if (responses) {
        put("store", false)
        put("instructions", system)
        putJsonArray("input") {
            add(buildJsonObject {
                put("role", "user")
                putJsonArray("content") {
                    add(textPart("input_text", prompt))
                    if (imageUrl != null) add(buildJsonObject {
                        put("type", "input_image")
                        put("image_url", imageUrl)
                    })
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
                if (imageUrl == null) {
                    put("content", prompt)
                } else {
                    putJsonArray("content") {
                        add(textPart("text", prompt))
                        add(buildJsonObject {
                            put("type", "image_url")
                            putJsonObject("image_url") { put("url", imageUrl) }
                        })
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

internal fun parseAnswer(payload: String, responses: Boolean): String {
    val root = parseObject(payload)
    val answer = if (responses) {
        root["output"].array().filterIsInstance<JsonObject>().filter { it.string("type") == "message" }
            .joinToString("\n") { visibleText(it["content"]) }
    } else {
        val message = (root["choices"].array().firstOrNull() as? JsonObject)?.get("message") as? JsonObject
            ?: ((root["output"] as? JsonObject)?.get("choices")?.array()?.firstOrNull() as? JsonObject)
                ?.get("message") as? JsonObject
        visibleText(message?.get("content") ?: message?.get("text") ?: root["output_text"])
    }
    return answer.takeIf { it.isNotBlank() } ?: throw ProviderException(ProviderFailure.RESPONSE)
}

/** Reads the visible text variants returned by OpenAI-compatible and Qwen responses. */
private fun visibleText(element: JsonElement?): String = when (element) {
    is JsonPrimitive -> element.contentOrNull.orEmpty()
    is JsonArray -> element.mapNotNull { item ->
        val objectItem = item as? JsonObject
        if (objectItem?.string("type") in setOf("reasoning", "reasoning_text", "thinking")) null
        else visibleText(objectItem?.get("text") ?: objectItem?.get("content") ?: item)
            .takeIf { it.isNotBlank() }
    }.joinToString("\n")
    is JsonObject -> {
        if (element.string("type") in setOf("reasoning", "reasoning_text", "thinking")) ""
        else listOf("text", "output_text", "content", "answer", "value")
            .asSequence().mapNotNull { element[it] }.map(::visibleText)
            .firstOrNull { it.isNotBlank() }.orEmpty()
    }
    else -> ""
}

internal fun parseCatalog(provider: ProviderId, payload: String): List<CatalogModel> {
    val models = parseObject(payload)["data"] as? JsonArray ?: throw ProviderException(ProviderFailure.RESPONSE)
    return models.filterIsInstance<JsonObject>().mapNotNull { item ->
        val id = item.string("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val output = item.modalities("output", "response_modality")
        if ((output != null && "text" !in output) || isNonChat(id.lowercase(), provider)) return@mapNotNull null
        val input = item.modalities("input", "request_modality")
        val vision = when {
            input != null -> if ("image" in input) VisionSupport.YES else VisionSupport.NO
            else -> inferredVision(id.lowercase(), provider)
        }
        CatalogModel(id, item.string("name") ?: id, vision)
    }.distinctBy(CatalogModel::id).sortedBy { it.id.lowercase() }
}

private fun JsonObject.modalities(direction: String, nativeKey: String): Set<String>? {
    val declared = this["${direction}_modalities"] ?: (this["modalities"] as? JsonObject)?.get(direction)
        ?: (this["modality"] as? JsonObject)?.get(nativeKey)
    return (declared as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.lowercase() }?.toSet()
        ?.takeIf { it.isNotEmpty() }
}

private fun inferredVision(id: String, provider: ProviderId): VisionSupport = when (provider) {
    ProviderId.DEEPSEEK -> when {
        id.startsWith("deepseek-flash") || id.contains("vision") || id.startsWith("deepseek-v4.1-flash") -> VisionSupport.YES
        id in listOf("deepseek-chat", "deepseek-reasoner", "deepseek-v4-pro") -> VisionSupport.NO
        else -> VisionSupport.UNKNOWN
    }
    ProviderId.OPENAI -> when {
        listOf("gpt-4o", "gpt-4.1", "gpt-4.5", "gpt-5", "o3", "o4-mini", "gpt-4-turbo").any(id::startsWith) -> VisionSupport.YES
        id == "gpt-4" || id.startsWith("gpt-3.5") || id.startsWith("o1-mini") -> VisionSupport.NO
        else -> VisionSupport.UNKNOWN
    }
    ProviderId.QWEN -> when {
        id.startsWith("qwen4") || id.contains("-vl") || id.contains("vision") || id.contains("-omni") -> VisionSupport.YES
        else -> VisionSupport.UNKNOWN
    }
    ProviderId.CUSTOM -> VisionSupport.UNKNOWN
}

private fun isNonChat(id: String, provider: ProviderId): Boolean {
    val nonChat = listOf("embedding", "rerank", "moderation", "text-to-speech", "transcribe", "whisper", "realtime")
    if (nonChat.any(id::contains)) return true
    return when (provider) {
        ProviderId.OPENAI -> listOf("gpt-image", "dall-e", "tts-", "sora", "babbage", "davinci", "gpt-3.5")
            .any(id::startsWith) || id.contains("-audio")
        ProviderId.QWEN -> listOf("qwen-image", "wan", "cosyvoice", "paraformer").any(id::startsWith) ||
            id.contains("-tts") || id.contains("-asr")
        else -> false
    }
}

private fun parseObject(payload: String): JsonObject = try {
    Json.parseToJsonElement(payload) as? JsonObject ?: throw ProviderException(ProviderFailure.RESPONSE)
} catch (_: IllegalArgumentException) {
    throw ProviderException(ProviderFailure.RESPONSE)
}

private fun JsonElement?.array(): List<JsonElement> = this as? JsonArray ?: emptyList()

private fun JsonObject.string(name: String): String? = (get(name) as? JsonPrimitive)?.contentOrNull
