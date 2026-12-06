package io.github.lecheeel.tortoise.ai.model

import android.content.Context
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal class ModelSettingsRepository(context: Context, storageName: String = "model-configuration") {
    private val store = ModelCredentialStore(context, storageName)
    private val lock = Any()
    private val json = Json { ignoreUnknownKeys = true }
    private var readFailed = false
    private var records = try {
        store.read()?.let { json.decodeFromString<StoredConfiguration>(it) } ?: StoredConfiguration()
    } catch (_: Exception) {
        readFailed = true
        StoredConfiguration()
    }
    private val _state = MutableStateFlow(snapshot())
    val state = _state.asStateFlow()

    fun accessForRefresh(provider: ProviderId): ModelAccess? = synchronized(lock) {
        records.providers[provider]?.let { ModelAccess(provider, it.url, it.key, "") }
    }

    fun plan(preferences: UserPreferences, quickShortcut: Boolean): ModelPlan? = synchronized(lock) {
        val firstRole = if (quickShortcut) ModelRole.QUICK else preferences.solveModel.role
        val first = access(firstRole) ?: return@synchronized null
        val second = if (!quickShortcut && preferences.secondaryModelEnabled) access(ModelRole.SECONDARY) else null
        ModelPlan(first, second)
    }

    fun saveProvider(
        provider: ProviderId,
        url: String,
        key: String,
        discoveredModels: List<CatalogModel>?,
        previousPreferences: UserPreferences
    ) = synchronized(lock) {
        val previous = records.providers[provider]
        val sameAddress = previous?.url == url
        val retained = if (sameAddress) previous.models else emptyList()
        val models = if (discoveredModels == null) retained else {
            (retained.filter(CatalogModel::manual) + discoveredModels).distinctBy(CatalogModel::id)
        }
        val choices = records.selections.filter { (role, ref) ->
            ref.provider != provider || (sameAddress && models.any { it.id == ref.modelId && it.canFill(role) })
        }.toMutableMap()
        val firstQwenSetup = provider == ProviderId.QWEN && discoveredModels != null && !records.qwenPreferencesMigrated
        if (firstQwenSetup && ModelRole.PRIMARY !in choices) {
            models.find { it.id == previousPreferences.visionModel && it.canFill(ModelRole.PRIMARY) }?.let {
                choices[ModelRole.PRIMARY] = ModelReference(provider, it.id)
            }
            if (choices[ModelRole.PRIMARY]?.provider == provider && previousPreferences.useMaxStage &&
                ModelRole.SECONDARY !in choices && models.any { it.id == "qwen3.7-max" }
            ) {
                choices[ModelRole.SECONDARY] = ModelReference(provider, "qwen3.7-max")
            }
        }
        save(records.copy(
            providers = records.providers + (provider to StoredProvider(
                url, key, models,
                catalogVerified = discoveredModels != null || (sameAddress && previous.key == key && previous.catalogVerified)
            )),
            selections = choices,
            qwenPreferencesMigrated = records.qwenPreferencesMigrated || firstQwenSetup
        ))
    }

    fun addManualModel(provider: ProviderId, id: String, vision: VisionSupport) = synchronized(lock) {
        val modelId = id.trim()
        if (modelId.isBlank() || modelId.length > 256 || modelId.any { it.isWhitespace() || it.isISOControl() }) {
            throw ProviderException(ProviderFailure.MODEL_ID)
        }
        val current = records.providers[provider] ?: throw ProviderException(ProviderFailure.KEY_REQUIRED)
        if (current.models.any { it.id == modelId }) throw ProviderException(ProviderFailure.DUPLICATE_MODEL)
        val model = CatalogModel(modelId, vision = vision, manual = true)
        save(records.copy(providers = records.providers + (provider to current.copy(models = current.models + model))))
    }

    fun removeManualModel(reference: ModelReference) = synchronized(lock) {
        val current = records.providers[reference.provider] ?: return@synchronized
        val models = current.models.filterNot { it.id == reference.modelId && it.manual }
        if (models.size == current.models.size) return@synchronized
        save(records.copy(
            providers = records.providers + (reference.provider to current.copy(models = models)),
            selections = records.selections.filterValues { it != reference }
        ))
    }

    fun removeProvider(provider: ProviderId) = synchronized(lock) {
        save(records.copy(
            providers = records.providers - provider,
            selections = records.selections.filterValues { it.provider != provider }
        ))
    }

    fun select(role: ModelRole, reference: ModelReference?) = synchronized(lock) {
        if (reference != null && snapshot().find(reference)?.canFill(role) != true) {
            throw ProviderException(ProviderFailure.UNSUPPORTED)
        }
        val selections = if (reference == null) records.selections - role else records.selections + (role to reference)
        save(records.copy(selections = selections))
    }

    private fun access(role: ModelRole): ModelAccess? {
        val ref = records.selections[role] ?: return null
        val provider = records.providers[ref.provider] ?: return null
        if (provider.models.none { it.id == ref.modelId && it.canFill(role) }) return null
        return ModelAccess(ref.provider, provider.url, provider.key, ref.modelId)
    }

    private fun save(next: StoredConfiguration) {
        try {
            store.write(json.encodeToString(next))
        } catch (_: Exception) {
            throw ProviderException(ProviderFailure.STORAGE)
        }
        records = next
        readFailed = false
        _state.value = snapshot()
    }

    private fun snapshot() = ModelConfiguration(
        providers = records.providers.mapValues { (provider, stored) ->
            val models = stored.models.map { model ->
                if (!model.manual && model.vision == VisionSupport.UNKNOWN) {
                    model.copy(vision = inferredVision(model.id.lowercase(), provider))
                } else model
            }
            ProviderCatalog(stored.url, models, stored.catalogVerified)
        },
        selections = records.selections,
        storageUnavailable = readFailed
    )

    @Serializable
    private data class StoredProvider(
        val url: String,
        val key: String,
        val models: List<CatalogModel>,
        val catalogVerified: Boolean = true
    ) {
        override fun toString(): String = "StoredProvider(${models.size} models)"
    }

    @Serializable
    private data class StoredConfiguration(
        val providers: Map<ProviderId, StoredProvider> = emptyMap(),
        val selections: Map<ModelRole, ModelReference> = emptyMap(),
        val qwenPreferencesMigrated: Boolean = false
    )

    companion object {
        @Volatile private var instance: ModelSettingsRepository? = null

        fun get(context: Context): ModelSettingsRepository = instance ?: synchronized(this) {
            instance ?: ModelSettingsRepository(context.applicationContext).also { instance = it }
        }
    }
}
