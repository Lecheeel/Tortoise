package io.github.lecheeel.tortoise.data.knowledge

import kotlinx.serialization.Serializable

@Serializable
internal enum class KnowledgeType(val extension: String) {
    TEXT("txt"), IMAGE("jpg"), PDF("pdf")
}

@Serializable
internal data class KnowledgeFile(val id: String, val name: String, val type: KnowledgeType)

internal data class KnowledgeBatch(val text: String = "", val images: List<String> = emptyList())
