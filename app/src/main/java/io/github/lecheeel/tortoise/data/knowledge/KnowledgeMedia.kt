package io.github.lecheeel.tortoise.data.knowledge

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.Base64
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.flow

private const val MAX_IMAGE_SIDE = 1536
private const val MAX_TEXT_PER_BATCH = 16_000
private const val MAX_IMAGES_PER_BATCH = 3

internal fun writeReferenceImage(source: File, destination: File) {
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(source)) { decoder, info, _ ->
        val (width, height) = scaledSize(info.size.width, info.size.height)
        decoder.setTargetSize(width, height)
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    try {
        if (bitmap.hasAlpha()) {
            val opaque = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            try {
                opaque.eraseColor(Color.WHITE)
                Canvas(opaque).drawBitmap(bitmap, 0f, 0f, null)
                destination.outputStream().use { check(opaque.compress(Bitmap.CompressFormat.JPEG, 88, it)) }
            } finally {
                opaque.recycle()
            }
        } else {
            destination.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it)) }
        }
    } finally {
        bitmap.recycle()
    }
}

internal fun validateReferencePdf(source: File) {
    openPdf(source).use { pdf -> if (pdf.pageCount == 0) throw IOException("Empty PDF") }
}

internal fun knowledgeBatches(files: () -> List<Pair<KnowledgeFile, File>>) = flow {
    var text = StringBuilder()
    var images = mutableListOf<String>()

    suspend fun flush() {
        if (text.isNotEmpty() || images.isNotEmpty()) emit(KnowledgeBatch(text.toString(), images))
        text = StringBuilder()
        images = mutableListOf()
    }

    suspend fun addImage(label: String, bytes: ByteArray) {
        if (images.size == MAX_IMAGES_PER_BATCH || text.length + label.length + 32 > MAX_TEXT_PER_BATCH) flush()
        text.appendLine("[图片 ${images.size + 1}] $label")
        images.add("data:image/jpeg;base64," + Base64.getEncoder().encodeToString(bytes))
    }

    for ((entry, file) in files()) {
        try {
            when (entry.type) {
                KnowledgeType.TEXT -> {
                    val document = readKnowledgeText(file)
                    for (chunk in document.chunked(MAX_TEXT_PER_BATCH - 240)) {
                        if (text.length + chunk.length + entry.name.length + 10 > MAX_TEXT_PER_BATCH) flush()
                        text.appendLine(entry.name).appendLine(chunk).appendLine()
                    }
                }
                KnowledgeType.IMAGE -> addImage(entry.name, file.readBytes())
                KnowledgeType.PDF -> openPdf(file).use { pdf ->
                    for (index in 0 until pdf.pageCount) {
                        val bytes = pdf.openPage(index).use(::renderPage)
                        addImage("${entry.name} · ${index + 1}/${pdf.pageCount}", bytes)
                    }
                }
            }
        } catch (e: FileNotFoundException) {
            if (file.exists()) throw e
            // A document removed while processing will be absent from the next request.
        }
    }
    flush()
}

private fun openPdf(source: File): PdfRenderer {
    val descriptor = ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY)
    return try {
        PdfRenderer(descriptor)
    } catch (e: Exception) {
        descriptor.close()
        throw e
    }
}

private fun renderPage(page: PdfRenderer.Page): ByteArray {
    val (width, height) = scaledSize(page.width, page.height, allowUpscale = true)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    return try {
        bitmap.eraseColor(Color.WHITE)
        val transform = Matrix().apply { setScale(width.toFloat() / page.width, height.toFloat() / page.height) }
        page.render(bitmap, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        ByteArrayOutputStream().apply { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, this)) }.toByteArray()
    } finally {
        bitmap.recycle()
    }
}

private fun scaledSize(width: Int, height: Int, allowUpscale: Boolean = false): Pair<Int, Int> {
    val ratio = MAX_IMAGE_SIDE.toFloat() / maxOf(width, height)
    val scale = if (allowUpscale) ratio else ratio.coerceAtMost(1f)
    return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
}
