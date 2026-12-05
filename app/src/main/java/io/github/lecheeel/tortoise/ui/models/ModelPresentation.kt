package io.github.lecheeel.tortoise.ui.models

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.ai.model.ModelRole
import io.github.lecheeel.tortoise.ai.model.ProviderId
import io.github.lecheeel.tortoise.ai.model.VisionSupport
import io.github.lecheeel.tortoise.ui.design.AppIcon

@StringRes
internal fun ProviderId.labelRes(): Int = when (this) {
    ProviderId.QWEN -> R.string.models_provider_qwen
    ProviderId.DEEPSEEK -> R.string.models_provider_deepseek
    ProviderId.OPENAI -> R.string.models_provider_openai
    ProviderId.CUSTOM -> R.string.models_provider_custom
}

@StringRes
internal fun ModelRole.labelRes(): Int = when (this) {
    ModelRole.PRIMARY -> R.string.models_primary
    ModelRole.SECONDARY -> R.string.models_secondary
    ModelRole.QUICK -> R.string.models_quick
}

@StringRes
internal fun ModelRole.descriptionRes(): Int = when (this) {
    ModelRole.PRIMARY -> R.string.models_primary_desc
    ModelRole.SECONDARY -> R.string.models_secondary_desc
    ModelRole.QUICK -> R.string.models_quick_desc
}

@DrawableRes
internal fun ModelRole.iconRes(): Int = when (this) {
    ModelRole.PRIMARY -> R.drawable.ic_model_role_primary
    ModelRole.SECONDARY -> R.drawable.ic_model_role_secondary
    ModelRole.QUICK -> R.drawable.ic_model_role_quick
}

@StringRes
internal fun VisionSupport.labelRes(): Int = when (this) {
    VisionSupport.YES -> R.string.models_vision_yes
    VisionSupport.NO -> R.string.models_vision_no
    VisionSupport.UNKNOWN -> R.string.models_vision_unknown
}

@Composable
internal fun RoleIcon(role: ModelRole) {
    val colors = MaterialTheme.colorScheme
    val container = when (role) {
        ModelRole.PRIMARY -> colors.primaryContainer
        ModelRole.SECONDARY -> colors.surfaceContainerHigh
        ModelRole.QUICK -> colors.secondaryContainer
    }
    val ink = when (role) {
        ModelRole.PRIMARY -> colors.onPrimaryContainer
        ModelRole.SECONDARY -> colors.onSurfaceVariant
        ModelRole.QUICK -> colors.onSecondaryContainer
    }
    Surface(shape = RoundedCornerShape(13.dp), color = container, contentColor = ink) {
        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) { AppIcon(role.iconRes()) }
    }
}

@Composable
internal fun ProviderMark(provider: ProviderId) {
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val drawable = when (provider) {
        ProviderId.QWEN -> R.drawable.ic_provider_qwen
        ProviderId.DEEPSEEK -> R.drawable.ic_provider_deepseek
        ProviderId.OPENAI -> R.drawable.ic_provider_openai
        ProviderId.CUSTOM -> R.drawable.ic_provider_custom
    }
    val foreground = when (provider) {
        ProviderId.QWEN -> if (dark) Color(0xFFBEADFF) else Color(0xFF6847C8)
        ProviderId.DEEPSEEK -> if (dark) Color(0xFFA2BAFF) else Color(0xFF315BD0)
        ProviderId.OPENAI -> colors.onSurface
        ProviderId.CUSTOM -> colors.onSurfaceVariant
    }
    Surface(shape = RoundedCornerShape(13.dp), color = colors.surfaceContainerHigh, contentColor = foreground) {
        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
            AppIcon(drawable)
        }
    }
}
