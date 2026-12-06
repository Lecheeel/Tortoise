package io.github.lecheeel.tortoise.ai.model

import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

enum class ThinkingDepth(val effort: String, val budget: Int) {
    OFF("none", 0), AUTO("auto", -1), LOW("low", 1_000), MEDIUM("medium", 2_000), HIGH("high", 8_000);

    companion object {
        fun fromPreference(value: String?): ThinkingDepth = entries.firstOrNull { it.name == value } ?: AUTO
    }
}

internal fun JsonObjectBuilder.putThinkingDepth(provider: ProviderId, model: String, depth: ThinkingDepth) {
    if (depth == ThinkingDepth.AUTO) return
    val id = model.lowercase()
    when (provider) {
        ProviderId.QWEN -> when {
            id.startsWith("qwen4-max") -> put("reasoning_effort", if (depth == ThinkingDepth.HIGH) "xhigh" else depth.effort)
            id.startsWith("qwen3.8-max") || id.startsWith("qwen3.8-flash") -> {
                if (depth == ThinkingDepth.OFF) put("enable_thinking", false) else put("reasoning_effort", depth.effort)
            }
            id.startsWith("qwen3.7-plus") && depth == ThinkingDepth.OFF -> put("thinking_budget", ThinkingDepth.LOW.budget)
            QWEN_HYBRID_PREFIXES.any(id::startsWith) -> {
                put("enable_thinking", depth != ThinkingDepth.OFF)
                if (depth != ThinkingDepth.OFF) put("thinking_budget", depth.budget)
            }
        }
        ProviderId.DEEPSEEK -> if (id.startsWith("deepseek-v4") || id.startsWith("deepseek-flash")) {
            putJsonObject("thinking") { put("type", if (depth == ThinkingDepth.OFF) "disabled" else "enabled") }
            if (depth != ThinkingDepth.OFF) {
                put("reasoning_effort", if (depth == ThinkingDepth.LOW) "low" else "high")
            }
        }
        ProviderId.OPENAI -> {
            val effort = openAiEffort(id, depth) ?: return
            putJsonObject("reasoning") { put("effort", effort) }
        }
        ProviderId.CUSTOM -> Unit
    }
}

private fun openAiEffort(id: String, depth: ThinkingDepth): String? = when {
    id.startsWith("gpt-5-pro") || id.startsWith("o3-pro") ->
        "high"
    OPENAI_REASONING.matches(id) ->
        if (depth == ThinkingDepth.OFF) {
            when {
                OPENAI_OPTIONAL_REASONING.matches(id) && "-pro" !in id -> "none"
                id == "gpt-5" || id.startsWith("gpt-5-mini") || id.startsWith("gpt-5-nano") ||
                    id.startsWith("gpt-5-2025") -> "minimal"
                else -> "low"
            }
        } else if ("-pro" in id) "high" else depth.effort
    else -> null
}

private val QWEN_HYBRID_PREFIXES = listOf(
    "qwen3.5-", "qwen3.6-", "qwen3.7-", "qwen3.8-", "qwen3-max", "qwen3-235b-a22b", "qwen3-32b",
    "qwen3-30b-a3b", "qwen3-14b", "qwen3-8b", "qwen3-4b"
)
private val OPENAI_REASONING =
    Regex("^(?:gpt-5(?:[.-].*)?|o[134](?:-.*)?)$")
private val OPENAI_OPTIONAL_REASONING = Regex("^gpt-5\\.[1-9](?:[.-].*)?$")
