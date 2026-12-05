package io.github.lecheeel.tortoise.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Utility object for ensuring image files meet size requirements.
 *
 * The Qwen VL API has a 10MB file size limit. This compressor checks
 * file sizes and compresses large images to JPEG format with quality
 * reduction and optional down-sampling if needed.
 */
object ImageCompressor {

    private const val TAG = "ImageCompressor"

    private const val MAX_SIZE_BYTES = 10 * 1024 * 1024L
    private const val JPEG_QUALITY_HIGH = 85
    private const val JPEG_QUALITY_LOW = 70

    /**
     * Max pixel count to keep in memory.  4096×4096 = 16 MP ≈ 64 MB ARGB_8888.
     * Screenshots larger than this (e.g. high-DPI foldables) will be sub-sampled
     * during decode so we never load the full bitmap into the Java heap.
     */
    private const val MAX_PIXELS = 4096 * 4096

    /**
     * Ensures the file is within the size limit.
     *
     * If the file is already within limits, returns it unchanged.
     * If the file exceeds the limit, compresses it to JPEG format
     * (with down-sampling and quality reduction as needed).
     *
     * @param file The image file to check/compress
     * @param maxSizeBytes Maximum allowed size (default: 10MB)
     * @return The original file or a new compressed file
     * @throws IOException if compression fails
     */
    fun ensureFileSizeLimit(
        file: File,
        maxSizeBytes: Long = MAX_SIZE_BYTES
    ): File {
        val fileSize = file.length()

        if (fileSize <= maxSizeBytes) {
            return file
        }

        Log.i(TAG, "File exceeds size limit ($fileSize > $maxSizeBytes), compressing...")

        val bitmap = decodeSampled(file)
            ?: throw IOException("Failed to decode image file: ${file.absolutePath}")

        try {
            val compressedFile = compressToJpeg(file, bitmap, JPEG_QUALITY_HIGH)
            if (compressedFile.length() <= maxSizeBytes) {
                Log.i(TAG, "Compressed with quality $JPEG_QUALITY_HIGH: ${compressedFile.length()} bytes")
                return compressedFile
            }

            Log.w(TAG, "Still too large (${compressedFile.length()}), retrying with quality $JPEG_QUALITY_LOW")
            compressedFile.delete()
            val furtherCompressed = compressToJpeg(file, bitmap, JPEG_QUALITY_LOW)

            if (furtherCompressed.length() > maxSizeBytes) {
                furtherCompressed.delete()
                throw IOException("Screenshot exceeds the image upload size limit")
            }
            return furtherCompressed

        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Decodes an image file with automatic sub-sampling when the raw pixel
     * count would exceed [MAX_PIXELS].
     *
     * Uses [BitmapFactory.Options.inSampleSize] to load a smaller version
     * directly, avoiding a full-resolution allocation that could cause OOM.
     */
    private fun decodeSampled(file: File): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)

        val width = opts.outWidth
        val height = opts.outHeight
        if (width <= 0 || height <= 0) return null

        val pixels = width.toLong() * height.toLong()
        val sampleSize = if (pixels > MAX_PIXELS) {
            val ratio = sqrt(pixels.toDouble() / MAX_PIXELS)
            max(1, ratio.roundToInt())
        } else {
            1
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        Log.d(TAG, "Decoding ${width}x${height} with inSampleSize=$sampleSize")
        return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }

    private fun compressToJpeg(
        originalFile: File,
        bitmap: Bitmap,
        quality: Int
    ): File {
        val compressedFile = File(
            originalFile.parentFile,
            "${originalFile.nameWithoutExtension}_compressed_q${quality}.jpg"
        )

        compressedFile.outputStream().use { outputStream ->
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, outputStream)) {
                throw IOException("Bitmap compression failed")
            }
        }

        Log.d(TAG, "Compressed: ${compressedFile.name}, size: ${compressedFile.length()}")
        return compressedFile
    }
}
