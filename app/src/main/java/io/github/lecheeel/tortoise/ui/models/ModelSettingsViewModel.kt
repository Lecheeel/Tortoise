package io.github.lecheeel.tortoise.ui.models

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.lecheeel.tortoise.ai.model.ModelGateway
import io.github.lecheeel.tortoise.ai.model.ModelReference
import io.github.lecheeel.tortoise.ai.model.ModelRole
import io.github.lecheeel.tortoise.ai.model.ModelSettingsRepository
import io.github.lecheeel.tortoise.ai.model.ProviderException
import io.github.lecheeel.tortoise.ai.model.ProviderFailure
import io.github.lecheeel.tortoise.ai.model.ProviderId
import io.github.lecheeel.tortoise.ai.model.VisionSupport
import io.github.lecheeel.tortoise.data.settings.UserPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ModelSettingsViewModel(
    application: Application,
    private val repository: ModelSettingsRepository,
    private val gateway: ModelGateway
) : AndroidViewModel(application) {
    constructor(application: Application) : this(application, ModelSettingsRepository.get(application), ModelGateway())
    val configuration = repository.state

    private val _operations = MutableStateFlow<Map<ProviderId, ProviderOperation>>(emptyMap())
    val operations = _operations.asStateFlow()
    private val _selectionError = MutableStateFlow<ProviderFailure?>(null)
    val selectionError = _selectionError.asStateFlow()

    fun resetFeedback(provider: ProviderId) {
        if (_operations.value[provider] != ProviderOperation.Loading) {
            _operations.value -= provider
        }
    }

    fun connect(provider: ProviderId, rawUrl: String, enteredKey: String, preferences: UserPreferences, fetchCatalog: Boolean) {
        run(provider, ProviderChange.CONNECTION) {
            val url = ModelGateway.normalizeAddress(rawUrl)
            val key = ModelGateway.validateApiKey(enteredKey.trim().ifBlank {
                repository.accessForRefresh(provider)?.takeIf { it.url == url }?.key
                    ?: throw ProviderException(ProviderFailure.KEY_REQUIRED)
            })
            val models = if (fetchCatalog) gateway.discover(provider, url, key) else null
            repository.saveProvider(provider, url, key, models, preferences)
        }
    }

    fun refresh(provider: ProviderId, preferences: UserPreferences) {
        val access = repository.accessForRefresh(provider) ?: return
        run(provider, ProviderChange.REFRESH) {
            val models = gateway.discover(provider, access.url, access.key)
            repository.saveProvider(provider, access.url, access.key, models, preferences)
        }
    }

    fun disconnect(provider: ProviderId) = run(provider, ProviderChange.DISCONNECT) { repository.removeProvider(provider) }

    fun addModel(provider: ProviderId, id: String, vision: VisionSupport) = run(provider, ProviderChange.MANUAL_MODEL) {
        repository.addManualModel(provider, id, vision)
    }

    fun removeModel(reference: ModelReference) = run(reference.provider, ProviderChange.MANUAL_MODEL) {
        repository.removeManualModel(reference)
    }

    fun select(role: ModelRole, reference: ModelReference?) {
        _selectionError.value = null
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { repository.select(role, reference) }
            } catch (e: ProviderException) {
                _selectionError.value = e.kind
            }
        }
    }

    private fun run(provider: ProviderId, change: ProviderChange, operation: suspend () -> Unit) {
        if (_operations.value[provider] == ProviderOperation.Loading) return
        _operations.value += provider to ProviderOperation.Loading
        viewModelScope.launch {
            val result = try {
                withContext(Dispatchers.IO) { operation() }
                ProviderOperation.Success(change)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderException) {
                ProviderOperation.Failed(e.kind)
            } catch (_: Exception) {
                ProviderOperation.Failed(ProviderFailure.SERVICE)
            }
            _operations.value += provider to result
        }
    }
}

internal enum class ProviderChange { CONNECTION, REFRESH, DISCONNECT, MANUAL_MODEL }

internal sealed interface ProviderOperation {
    data object Loading : ProviderOperation
    data class Success(val change: ProviderChange) : ProviderOperation
    data class Failed(val failure: ProviderFailure) : ProviderOperation
}
