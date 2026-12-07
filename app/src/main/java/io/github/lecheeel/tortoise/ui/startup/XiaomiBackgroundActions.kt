package io.github.lecheeel.tortoise.ui.startup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.permission.XiaomiBackgroundSetting
import io.github.lecheeel.tortoise.permission.isXiaomiDevice

@Composable
internal fun XiaomiBackgroundActions(
    onRequest: (XiaomiBackgroundSetting) -> Boolean,
    onUnavailable: () -> Unit,
    enabled: Boolean = true
) {
    if (!isXiaomiDevice) return

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.permission_setup_xiaomi_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.permission_setup_xiaomi_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = {
                if (!onRequest(XiaomiBackgroundSetting.BATTERY)) onUnavailable()
            }, enabled = enabled) { Text(stringResource(R.string.permission_setup_xiaomi_battery)) }
            TextButton(onClick = {
                if (!onRequest(XiaomiBackgroundSetting.AUTOSTART)) onUnavailable()
            }, enabled = enabled) { Text(stringResource(R.string.permission_setup_xiaomi_autostart)) }
        }
    }
}
