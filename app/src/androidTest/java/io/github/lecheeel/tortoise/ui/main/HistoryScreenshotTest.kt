package io.github.lecheeel.tortoise.ui.main

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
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
