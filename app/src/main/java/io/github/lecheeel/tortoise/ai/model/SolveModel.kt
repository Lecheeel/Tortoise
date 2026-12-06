package io.github.lecheeel.tortoise.ai.model

import io.github.lecheeel.tortoise.R

enum class SolveModel(internal val role: ModelRole, internal val requiredMessageRes: Int) {
    PRIMARY(ModelRole.PRIMARY, R.string.model_error_primary_required),
    QUICK(ModelRole.QUICK, R.string.model_error_solve_quick_required);

    companion object {
        internal fun fromPreference(value: String?): SolveModel = entries.firstOrNull { it.name == value } ?: PRIMARY
    }
}
