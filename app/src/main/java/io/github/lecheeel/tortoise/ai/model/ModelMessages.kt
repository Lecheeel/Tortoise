package io.github.lecheeel.tortoise.ai.model

import androidx.annotation.StringRes
import io.github.lecheeel.tortoise.R

@StringRes
internal fun ProviderFailure.messageRes(): Int = when (this) {
    ProviderFailure.ADDRESS -> R.string.model_error_address
    ProviderFailure.KEY_REQUIRED -> R.string.model_error_key
    ProviderFailure.AUTHENTICATION -> R.string.model_error_auth
    ProviderFailure.RATE_LIMIT -> R.string.model_error_limit
    ProviderFailure.UNSUPPORTED -> R.string.model_error_unsupported
    ProviderFailure.SERVICE -> R.string.model_error_service
    ProviderFailure.NETWORK -> R.string.model_error_network
    ProviderFailure.RESPONSE -> R.string.model_error_response
    ProviderFailure.NO_MODELS -> R.string.model_error_empty
    ProviderFailure.STORAGE -> R.string.model_error_storage
    ProviderFailure.MODEL_ID -> R.string.models_invalid_id
    ProviderFailure.DUPLICATE_MODEL -> R.string.models_duplicate_id
}
