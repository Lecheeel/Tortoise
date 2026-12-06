package io.github.lecheeel.tortoise.ai.model

import kotlinx.serialization.Serializable

@Serializable
internal enum class ProviderId(val defaultUrl: String) {
    QWEN("https://dashscope.aliyuncs.com/compatible-mode/v1"),
    DEEPSEEK("https://api.deepseek.com"),
    OPENAI("https://api.openai.com/v1"),
    CUSTOM("")
}

@Serializable
internal enum class VisionSupport { YES, NO, UNKNOWN }

@Serializable
internal data class CatalogModel(
    val id: String,
    val name: String = id,
    val vision: VisionSupport = VisionSupport.UNKNOWN,
    val manual: Boolean = false
)

@Serializable
internal data class ModelReference(val provider: ProviderId, val modelId: String)

@Serializable
internal enum class ModelRole { PRIMARY, SECONDARY, QUICK }

internal data class ProviderCatalog(val url: String, val models: List<CatalogModel>, val catalogVerified: Boolean = true)

internal data class ModelConfiguration(
    val providers: Map<ProviderId, ProviderCatalog> = emptyMap(),
    val selections: Map<ModelRole, ModelReference> = emptyMap(),
    val storageUnavailable: Boolean = false
) {
    fun find(reference: ModelReference): CatalogModel? =
        providers[reference.provider]?.models?.find { it.id == reference.modelId }

    fun assignedModel(role: ModelRole): CatalogModel? = selections[role]?.let(::find)
}

internal fun CatalogModel.canFill(role: ModelRole): Boolean =
    role == ModelRole.SECONDARY || vision != VisionSupport.NO

// Deliberately not a data class so credentials are never part of toString().
internal class ModelAccess(val provider: ProviderId, val url: String, val key: String, val modelId: String)

internal data class ModelPlan(val first: ModelAccess, val second: ModelAccess?)

internal enum class ProviderFailure {
    ADDRESS, KEY_REQUIRED, AUTHENTICATION, RATE_LIMIT, UNSUPPORTED, SERVICE, NETWORK, RESPONSE, NO_MODELS, STORAGE,
    MODEL_ID, DUPLICATE_MODEL
}

internal class ProviderException(val kind: ProviderFailure) : java.io.IOException()
