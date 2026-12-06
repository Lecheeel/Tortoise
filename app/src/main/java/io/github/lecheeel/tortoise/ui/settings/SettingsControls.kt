package io.github.lecheeel.tortoise.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun SettingToggle(
    title: Int,
    caption: Int,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    val label = stringResource(title)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(caption), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange, Modifier.semantics { contentDescription = label }, enabled = enabled)
    }
}

@Composable
internal fun SettingSlider(
    label: Int,
    value: Int,
    range: IntRange,
    enabled: Boolean = true,
    onChange: (Int) -> Unit
) {
    val slider = remember(value, range) {
        SliderState(value = value.coerceIn(range).toFloat(), trackRange = range.first.toFloat()..range.last.toFloat())
    }
    Column {
        Text(stringResource(label, slider.value.roundToInt()), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(state = slider, onValueChange = { slider.value = it }, enabled = enabled,
            onValueChangeFinished = { onChange(slider.value.roundToInt()) })
    }
}
