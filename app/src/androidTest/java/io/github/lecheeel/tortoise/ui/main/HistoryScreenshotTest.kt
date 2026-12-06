package io.github.lecheeel.tortoise.ui.main

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.ui.design.TortoiseTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class HistoryScreenshotTest {
    @Test
    fun decodesAnExistingScreenshotAndHandlesAnUnavailableFile() {
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val file = File.createTempFile("history-screenshot", ".png", cache)
        try {
            val original = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
            file.outputStream().use { original.compress(Bitmap.CompressFormat.PNG, 100, it) }
            original.recycle()
            val loaded = decodeScreenshot(file.absolutePath)
            assertNotNull(loaded)
            assertEquals(2400, loaded?.height)
            loaded?.recycle()
            file.delete()
            assertNull(decodeScreenshot(file.absolutePath))
        } finally {
            file.delete()
        }
    }
}

class HistoryScreenshotPreviewTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun opensFullImageFromThumbnailAndReturnsToDetails() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("history-preview", ".png", app.cacheDir)
        try {
            val bitmap = Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            compose.setContent {
                TortoiseTheme {
                    var expanded by remember { mutableStateOf(false) }
                    if (expanded) {
                        HistoryScreenshot(file.absolutePath) { expanded = false }
                    } else {
                        Column {
                            HistoryScreenshotPreview(file.absolutePath) { expanded = true }
                            Text("History details")
                        }
                    }
                }
            }
            val label = app.getString(R.string.history_screenshot)
            compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription(label)).fetchSemanticsNodes().size == 1 }
            compose.onNodeWithContentDescription(label).performClick()
            compose.onNodeWithText("History details").assertDoesNotExist()
            compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription(label)).fetchSemanticsNodes().size == 1 }
            compose.onNodeWithText(app.getString(R.string.button_close)).performClick()
            compose.onNodeWithText("History details").assertExists()
        } finally {
            file.delete()
        }
    }
}
