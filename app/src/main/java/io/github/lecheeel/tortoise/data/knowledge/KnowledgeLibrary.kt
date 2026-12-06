package io.github.lecheeel.tortoise.data.knowledge

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.ByteBuffer
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

internal class KnowledgeLibrary(private val context: Context, private val directory: File) {
    private val index = AtomicFile(File(directory, "index.json"))
    private val lock = Any()
    private val _files = MutableStateFlow<List<KnowledgeFile>>(emptyList())
    val files = _files.asStateFlow()

    private val initialLoad = lazy {
        synchronized(lock) {
            val saved = try {
                Json.decodeFromString<List<KnowledgeFile>>(index.readFully().decodeToString())
            } catch (e: FileNotFoundException) {
                if (index.baseFile.exists()) throw e
                emptyList()
            }
            _files.value = saved
        }
    }

    fun load() { initialLoad.value }

    suspend fun import(uris: List<Uri>): Int {
        load()
        var failed = 0
        for (uri in uris.distinct()) {
            currentCoroutineContext().ensureActive()
            try {
                importFile(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed++
            }
        }
        return failed
    }

    private fun importFile(uri: Uri) {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?.takeIf(String::isNotBlank) ?: uri.lastPathSegment?.takeIf { uri.scheme == "file" }
        val mime = resolver.getType(uri).orEmpty()
        val type = when {
            mime == "application/pdf" || name?.endsWith(".pdf", ignoreCase = true) == true -> KnowledgeType.PDF
            mime.startsWith("image/") || name?.substringAfterLast('.')?.lowercase() in IMAGE_EXTENSIONS -> KnowledgeType.IMAGE
            mime == "text/plain" || name?.endsWith(".txt", ignoreCase = true) == true -> KnowledgeType.TEXT
            else -> throw IOException("Unsupported knowledge file type")
        }
        val entry = KnowledgeFile(UUID.randomUUID().toString(), name?.take(180) ?: "Document.${type.extension}", type)
        check(directory.mkdirs() || directory.isDirectory)
        val pending = File.createTempFile("import-", ".tmp", directory)
        val destination = fileFor(entry)
        try {
            val limit = if (type == KnowledgeType.TEXT) TEXT_FILE_LIMIT else MEDIA_FILE_LIMIT
            val source = resolver.openInputStream(uri) ?: throw IOException("Unable to open document")
            source.use { input ->
                pending.outputStream().buffered().use { out ->
                    val buffer = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count == -1) break
                        total += count
                        if (total > limit) throw IOException("Document exceeds size limit")
                        out.write(buffer, 0, count)
                    }
                    if (total == 0L) throw IOException("Empty document")
                }
            }
            when (type) {
                KnowledgeType.TEXT -> if (readKnowledgeText(pending).isBlank()) throw IOException("Empty text")
                KnowledgeType.IMAGE -> writeReferenceImage(pending, destination)
                KnowledgeType.PDF -> validateReferencePdf(pending)
            }
            if (type != KnowledgeType.IMAGE && !pending.renameTo(destination)) throw IOException("Unable to store document")
            synchronized(lock) { save(_files.value + entry) }
        } catch (e: Exception) {
            destination.delete()
            throw e
        } finally {
            pending.delete()
        }
    }

    fun remove(id: String) {
        load()
        synchronized(lock) {
            val entry = _files.value.firstOrNull { it.id == id } ?: return
            save(_files.value.filterNot { it.id == id })
            fileFor(entry).delete()
        }
    }

    internal fun batches() = knowledgeBatches {
        load()
        synchronized(lock) { _files.value.map { it to fileFor(it) } }
    }

    private fun fileFor(entry: KnowledgeFile) = File(directory, "${entry.id}.${entry.type.extension}")

    private fun save(next: List<KnowledgeFile>) {
        val stream = index.startWrite()
        try {
            stream.write(Json.encodeToString(next).encodeToByteArray())
            index.finishWrite(stream)
        } catch (e: Exception) {
            index.failWrite(stream)
            throw e
        }
        _files.value = next
    }

    companion object {
        private const val TEXT_FILE_LIMIT = 2L * 1024 * 1024
        private const val MEDIA_FILE_LIMIT = 32L * 1024 * 1024
        private val IMAGE_EXTENSIONS = setOf("jpeg", "jpg", "png", "webp", "gif", "heic", "heif", "avif", "bmp")
        @Volatile private var instance: KnowledgeLibrary? = null

        fun get(context: Context): KnowledgeLibrary = instance ?: synchronized(this) {
            instance ?: KnowledgeLibrary(context.applicationContext, File(context.noBackupFilesDir, "knowledge"))
                .also { instance = it }
        }
    }
}

internal fun readKnowledgeText(file: File): String =
    Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file.readBytes())).toString().removePrefix("\uFEFF")
