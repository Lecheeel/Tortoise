package io.github.lecheeel.tortoise.debug

import android.net.LocalServerSocket
import android.net.LocalSocket
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException

internal class DebugHttpServer(
    private val handle: suspend (DebugRequest) -> DebugResponse
) : Closeable {
    private val listener = LocalServerSocket("tortoise-debug")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val slots = Semaphore(4)

    init {
        scope.launch {
            try {
                while (isActive) {
                    val client = listener.accept()
                    if (!isActive || !slots.tryAcquire()) {
                        client.close()
                        continue
                    }
                    launch { serve(client) }.invokeOnCompletion {
                        try {
                            client.close()
                        } catch (_: IOException) {
                            // The peer may already be gone.
                        } finally {
                            slots.release()
                        }
                    }
                }
            } catch (e: IOException) {
                if (isActive) Log.e("TortoiseDebug", "Debug socket stopped accepting connections", e)
            }
        }
    }

    private suspend fun serve(client: LocalSocket) {
        try {
            val uid = client.peerCredentials.uid
            if (uid != ROOT_UID && uid != SHELL_UID) return
            client.soTimeout = 3_000
            val response = try {
                handle(readRequest(BufferedInputStream(client.inputStream)))
            } catch (e: DebugRequestException) {
                DebugResponse.error(e.status, e.code)
            }
            val bytes = response.body.toString().toByteArray()
            val header = "HTTP/1.1 ${response.status} ${response.reason}\r\n" +
                "Content-Type: application/json; charset=utf-8\r\n" +
                "Cache-Control: no-store\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
            client.outputStream.write(header.toByteArray(Charsets.US_ASCII))
            client.outputStream.write(bytes)
        } catch (_: IOException) {
            // Clients may disconnect while a request is in progress.
        }
    }

    private fun readRequest(input: BufferedInputStream): DebugRequest {
        val header = ByteArrayOutputStream()
        var trailing = 0
        while (trailing != 0x0d0a0d0a) {
            val value = input.read()
            if (value == -1) throw DebugRequestException(400, "incomplete_headers")
            if (header.size() >= 8192) throw DebugRequestException(431, "headers_too_large")
            header.write(value)
            trailing = (trailing shl 8) or value
        }
        val lines = header.toString(Charsets.US_ASCII.name()).dropLast(4).split("\r\n")
        val start = lines.first().split(' ')
        if (start.size != 3 || start[2] !in listOf("HTTP/1.0", "HTTP/1.1") || !start[1].startsWith('/')) {
            throw DebugRequestException(400, "invalid_request_line")
        }
        val headers = mutableMapOf<String, String>()
        for (line in lines.drop(1)) {
            val name = line.substringBefore(':').lowercase()
            if (':' !in line || name.isBlank() || headers.put(name, line.substringAfter(':').trim()) != null) {
                throw DebugRequestException(400, "invalid_headers")
            }
        }
        if ("origin" in headers || headers["host"]?.matches(LOOPBACK_HOST) != true) {
            throw DebugRequestException(403, "local_client_required")
        }
        if ("transfer-encoding" in headers) throw DebugRequestException(400, "unsupported_transfer_encoding")
        val length = (headers["content-length"] ?: "0").toIntOrNull()
            ?.takeIf { it >= 0 } ?: throw DebugRequestException(400, "invalid_content_length")
        if (length > 16384) throw DebugRequestException(413, "body_too_large")
        if (length > 0 && !headers["content-type"].orEmpty().substringBefore(';').trim()
                .equals("application/json", ignoreCase = true)) {
            throw DebugRequestException(415, "json_body_required")
        }
        val body = ByteArray(length)
        try {
            DataInputStream(input).readFully(body)
        } catch (_: EOFException) {
            throw DebugRequestException(400, "incomplete_body")
        }
        return DebugRequest(start[0], start[1], body.toString(Charsets.UTF_8))
    }

    override fun close() {
        scope.cancel()
        try {
            Os.shutdown(listener.fileDescriptor, OsConstants.SHUT_RDWR)
        } catch (_: ErrnoException) {
            // Closing the listener is still required if shutdown fails.
        } finally {
            listener.close()
        }
    }

    private companion object {
        const val ROOT_UID = 0
        const val SHELL_UID = 2000
        val LOOPBACK_HOST = Regex("""(?:localhost|127\.0\.0\.1|\[::1])(?::[0-9]{1,5})?""", RegexOption.IGNORE_CASE)
    }
}

internal data class DebugRequest(val method: String, val path: String, val body: String)

internal data class DebugResponse(val status: Int, val body: JsonObject) {
    val reason: String get() = when (status) {
        200 -> "OK"
        400 -> "Bad Request"
        403 -> "Forbidden"
        404 -> "Not Found"
        409 -> "Conflict"
        413 -> "Content Too Large"
        415 -> "Unsupported Media Type"
        422 -> "Unprocessable Content"
        431 -> "Request Header Fields Too Large"
        500 -> "Internal Server Error"
        504 -> "Gateway Timeout"
        else -> error("Unknown status $status")
    }

    companion object {
        fun error(status: Int, code: String) = DebugResponse(status, buildJsonObject { put("error", code) })
    }
}

internal class DebugRequestException(val status: Int, val code: String) : Exception()
