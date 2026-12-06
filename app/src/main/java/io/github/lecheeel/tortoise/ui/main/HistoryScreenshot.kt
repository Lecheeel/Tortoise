package io.github.lecheeel.tortoise.ui.main

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.lecheeel.tortoise.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun HistoryScreenshot(path: String, onClose: () -> Unit) {
    val image = loadScreenshot(path, maxPixels = 8_000_000)
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(12.dp)) {
                TextButton(onClick = onClose) { Text(stringResource(R.string.button_close)) }
                Box(Modifier.weight(1f).fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
                    when (val current = image) {
                        ImageLoad.Loading -> CircularProgressIndicator()
                        ImageLoad.Missing -> Text(stringResource(R.string.history_screenshot_unavailable))
                        is ImageLoad.Loaded -> ZoomableScreenshot(current.bitmap)
                    }
                }
            }
        }
    }
}

@Composable
internal fun HistoryScreenshotPreview(path: String, onOpen: () -> Unit) {
    val image = loadScreenshot(path, maxPixels = 180_000)
    val label = stringResource(R.string.history_screenshot_view)
    when (image) {
        ImageLoad.Loading -> CircularProgressIndicator()
        ImageLoad.Missing -> Text(stringResource(R.string.history_screenshot_unavailable))
        is ImageLoad.Loaded -> {
            val thumbnail = remember(image.bitmap) { image.bitmap.asImageBitmap() }
            Image(thumbnail, stringResource(R.string.history_screenshot),
                Modifier.fillMaxWidth().height(130.dp).clickable(onClickLabel = label, onClick = onOpen))
            TextButton(onClick = onOpen) { Text(label) }
        }
    }
}

@Composable
private fun loadScreenshot(path: String, maxPixels: Long): ImageLoad =
    produceState<ImageLoad>(ImageLoad.Loading, path, maxPixels) {
        value = withContext(Dispatchers.IO) {
            runCatching { decodeScreenshot(path, maxPixels) }.getOrNull()?.let(ImageLoad::Loaded) ?: ImageLoad.Missing
        }
    }.value

@Composable
private fun ZoomableScreenshot(bitmap: Bitmap) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    val transform = rememberTransformableState { _, zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 5f)
        offset = if (scale > 1f) offset + pan else Offset.Zero
    }
    Box(Modifier.fillMaxSize().transformable(transform), contentAlignment = Alignment.Center) {
        Image(image, stringResource(R.string.history_screenshot), Modifier.fillMaxSize().graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationX = offset.x.coerceIn(-size.width * (scale - 1f) / 2, size.width * (scale - 1f) / 2)
            translationY = offset.y.coerceIn(-size.height * (scale - 1f) / 2, size.height * (scale - 1f) / 2)
        })
    }
}

internal fun decodeScreenshot(path: String, maxPixels: Long = 8_000_000): Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, options)
    if (options.outWidth <= 0 || options.outHeight <= 0) return null
    var sample = 1
    while ((options.outWidth / sample).toLong() * (options.outHeight / sample) > maxPixels) sample *= 2
    options.inSampleSize = sample
    options.inJustDecodeBounds = false
    return BitmapFactory.decodeFile(path, options)
}

private sealed interface ImageLoad {
    data object Loading : ImageLoad
    data object Missing : ImageLoad
    data class Loaded(val bitmap: Bitmap) : ImageLoad
}
