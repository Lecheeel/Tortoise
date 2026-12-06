package io.github.lecheeel.tortoise.ai.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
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

internal fun inferredVision(id: String, provider: ProviderId): VisionSupport = when (provider) {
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
        QWEN_VISION_FAMILIES.any { id == it || id.startsWith("$it-") } ||
            id.contains("-vl") || id.contains("vision") || id.contains("-omni") -> VisionSupport.YES
        else -> VisionSupport.UNKNOWN
    }
    ProviderId.CUSTOM -> VisionSupport.UNKNOWN
}

private val QWEN_VISION_FAMILIES = listOf(
    "qwen4-max", "qwen3.8-max", "qwen3.8-flash", "qwen3.7-plus", "qwen3.7-flash",
    "qwen3.6-plus", "qwen3.6-flash", "qwen3.5-plus", "qwen3.5-flash"
)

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
