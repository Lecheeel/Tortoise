package io.github.lecheeel.tortoise.ui.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.ai.model.ThinkingDepth
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ThinkingDepthPicker(selected: ThinkingDepth, onDismiss: () -> Unit, onSelect: (ThinkingDepth) -> Unit) {
    val levels = ThinkingDepth.entries
    val slider = remember(selected) {
        SliderState(selected.ordinal.toFloat(), steps = levels.size - 2, trackRange = 0f..levels.lastIndex.toFloat())
    }
    val preview = levels[slider.value.roundToInt().coerceIn(levels.indices)]
    val haptics = LocalHapticFeedback.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.thinking_depth_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(preview.labelRes()), style = MaterialTheme.typography.headlineMedium)
            Text(
                stringResource(when (preview) {
                    ThinkingDepth.AUTO -> R.string.thinking_depth_auto_desc
                    ThinkingDepth.OFF -> R.string.thinking_depth_off_desc
                    else -> R.string.thinking_depth_level_desc
                }),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                state = slider,
                onValueChange = { next ->
                    if (next.roundToInt() != slider.value.roundToInt()) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    slider.value = next
                },
                onValueChangeFinished = { onSelect(levels[slider.value.roundToInt().coerceIn(levels.indices)]) }
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(ThinkingDepth.OFF.labelRes()), style = MaterialTheme.typography.labelMedium)
                Text(stringResource(ThinkingDepth.HIGH.labelRes()), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

internal fun ThinkingDepth.labelRes(): Int = when (this) {
    ThinkingDepth.OFF -> R.string.thinking_depth_off
    ThinkingDepth.AUTO -> R.string.thinking_depth_auto
    ThinkingDepth.LOW -> R.string.thinking_depth_low
    ThinkingDepth.MEDIUM -> R.string.thinking_depth_medium
    ThinkingDepth.HIGH -> R.string.thinking_depth_high
}
