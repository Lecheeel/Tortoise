package io.github.lecheeel.tortoise.data.knowledge

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KnowledgeLibraryTest {
    @Test
    fun importsMixedFilesPersistsCopiesAndRendersEveryPdfPage() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val testDirectory = File(context.cacheDir, "knowledge-test-${UUID.randomUUID()}").apply { mkdir() }
        val stored = File(testDirectory, "store")
        try {
            val source = listOf(
                File(testDirectory, "one.txt").apply { writeText("first reference") },
                File(testDirectory, "two.txt").apply { writeText("second reference") },
                File(testDirectory, "one.png").also(::writePng),
                File(testDirectory, "two.png").also(::writePng),
                File(testDirectory, "one.pdf").also { writePdf(it, 3) },
                File(testDirectory, "two.pdf").also { writePdf(it, 2) }
            )
            val badPdf = File(testDirectory, "broken.pdf").apply { writeText("not a document") }
            val library = KnowledgeLibrary(context, stored)
            assertEquals(1, library.import((source + badPdf).map(Uri::fromFile)))
            source.forEach { it.delete() }

            val restored = KnowledgeLibrary(context, stored).apply { load() }
            assertEquals(6, restored.files.value.size)
            val batches = restored.batches().toList()
            val text = batches.joinToString("\n") { it.text }
            assertTrue(text.contains("first reference"))
            assertTrue(text.contains("second reference"))
            assertTrue(text.contains("one.pdf · 3/3"))
            assertTrue(text.contains("two.pdf · 2/2"))
            assertEquals(7, batches.sumOf { it.images.size })
            assertTrue(batches.all { it.images.size <= 3 })

            restored.remove(restored.files.value.first { it.name == "one.pdf" }.id)
            val afterRemoval = KnowledgeLibrary(context, stored)
            val remaining = afterRemoval.batches().toList()
            assertEquals(4, remaining.sumOf { it.images.size })
            assertFalse(remaining.any { it.text.contains("one.pdf") })
        } finally {
            testDirectory.deleteRecursively()
        }
    }

    private fun writePng(file: File) {
        val bitmap = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.GREEN)
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun writePdf(file: File, pages: Int) {
        val pdf = PdfDocument()
        try {
            for (number in 1..pages) {
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(320, 480, number).create())
                page.canvas.drawColor(Color.GRAY)
                pdf.finishPage(page)
            }
            file.outputStream().use(pdf::writeTo)
        } finally {
            pdf.close()
        }
    }
}
