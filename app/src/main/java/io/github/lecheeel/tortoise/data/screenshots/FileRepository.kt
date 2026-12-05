package io.github.lecheeel.tortoise.data.screenshots

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Repository for managing screenshot file creation, storage, and media scanning.
 *
 * This class handles all file-related operations including:
 * - Creating unique file names with timestamps
 * - Managing the storage directory
 * - Triggering media scanner to make files visible in gallery apps
 *
 * @property context Application context for accessing system services
 */
class FileRepository(private val context: Context) {

    /**
     * Creates a new temporary file for storing a screenshot.
     * The file name includes a timestamp and UUID to ensure uniqueness.
     *
     * Format: screenshot_yyyyMMdd_HHmmss_SSS_[UUID].png
     *
     * @return A new File object in the screenshots directory
     */
    fun createScreenshotFile(): File {
        val directory = ensureScreenshotsDirectory()
        val timestamp = SimpleDateFormat(FILE_NAME_DATE_FORMAT, Locale.US).format(Date())
        val uniqueId = UUID.randomUUID().toString().substring(0, 8)
        val fileName = "screenshot_${timestamp}_${uniqueId}.png"

        val file = File(directory, fileName)
        Log.d(TAG, "Created screenshot file path: ${file.absolutePath}")
        return file
    }

    /**
     * Triggers the media scanner to scan the file and make it visible
     * in gallery applications and other media consumers.
     *
     * @param file The file to scan
     */
    fun scanMediaFile(file: File) {
        if (!file.exists()) {
            Log.w(TAG, "Cannot scan non-existent file: ${file.absolutePath}")
            return
        }

        Log.d(TAG, "Scanning media file: ${file.absolutePath}")
        MediaScannerConnection.scanFile(
            context,
            arrayOf(file.absolutePath),
            arrayOf(MIME_TYPE_PNG)
        ) { path, uri ->
            Log.d(TAG, "Media scan completed for: $path, URI: $uri")
        }
    }

    /**
     * Gets the screenshots directory, creating it if it doesn't exist.
     *
     * The directory structure is: /storage/emulated/0/Tortoise/Screenshots/
     *
     * @return The screenshots directory
     * @throws SecurityException if unable to create directory due to permissions
     */
    @Suppress("DEPRECATION")
    private fun ensureScreenshotsDirectory(): File {
        // Using deprecated method as it's acceptable for root-based screenshot storage
        val externalStorageDirectory = Environment.getExternalStorageDirectory()
        val screenshotsDir = File(externalStorageDirectory, SCREENSHOTS_DIR_PATH)

        if (!screenshotsDir.exists()) {
            val created = screenshotsDir.mkdirs()
            if (created) {
                Log.d(TAG, "Screenshots directory created: ${screenshotsDir.absolutePath}")
            } else {
                Log.w(TAG, "Failed to create screenshots directory: ${screenshotsDir.absolutePath}")
            }
        }

        return screenshotsDir
    }

    /**
     * Returns the storage directory path for display purposes.
     *
     * @return Human-readable storage path
     */
    fun getStorageDirectoryPath(): String {
        return SCREENSHOTS_DIR_PATH
    }

    /**
     * Cleans up old screenshot files to prevent storage bloat.
     * Deletes files older than the specified retention period.
     *
     * @param retentionDays Number of days to retain files (default: 7)
     * @return Number of files deleted
     */
    fun cleanupOldScreenshots(retentionDays: Int = DEFAULT_RETENTION_DAYS): Int {
        val directory = ensureScreenshotsDirectory()
        val now = System.currentTimeMillis()
        val retentionMillis = retentionDays * 24 * 60 * 60 * 1000L

        var deletedCount = 0
        directory.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < (now - retentionMillis)) {
                if (file.delete()) {
                    deletedCount++
                    Log.d(TAG, "Deleted old screenshot: ${file.name}")
                }
            }
        }

        if (deletedCount > 0) {
            Log.d(TAG, "Cleanup completed: $deletedCount files deleted")
        }

        return deletedCount
    }

    companion object {
        private const val TAG = "FileRepository"

        /** Directory path for storing screenshots */
        private const val SCREENSHOTS_DIR_PATH = "Tortoise/Screenshots"

        /** Date format for file names */
        private const val FILE_NAME_DATE_FORMAT = "yyyyMMdd_HHmmss_SSS"

        /** MIME type for PNG images */
        private const val MIME_TYPE_PNG = "image/png"

        /** Default retention period in days for cleanup */
        private const val DEFAULT_RETENTION_DAYS = 7
    }
}
