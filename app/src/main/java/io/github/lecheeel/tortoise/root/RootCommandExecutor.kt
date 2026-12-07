package io.github.lecheeel.tortoise.root

import android.util.Log
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread

/**
 * Shared utility for executing shell commands via root (su).
 *
 * Consolidates the repeated ProcessBuilder("su", "-c", ...) pattern
 * used across ScreenshotHelper, RootPermissionHelper, and RootClipboardHelper.
 */
object RootCommandExecutor {

    private const val TAG = "RootCommandExecutor"
    private const val DEFAULT_TIMEOUT_SECONDS = 10L

    /**
     * Result of a root command execution.
     *
     * @property exitCode Process exit code (-1 if timed out or exception)
     * @property output Combined stdout/stderr output
     * @property timedOut Whether the command timed out
     * @property exception Exception if command execution threw
     */
    data class Result(
        val exitCode: Int,
        val output: String,
        val timedOut: Boolean,
        val exception: Exception? = null
    ) {
        val isSuccess: Boolean
            get() = !timedOut && exception == null && exitCode == 0
    }

    /**
     * Executes a command via `su -c` and returns a detailed [Result].
     *
     * @param command The shell command (without the "su -c" prefix)
     * @param timeoutSeconds Maximum wait time before the process is destroyed
     * @return [Result] with exit code, output, and status flags
     */
    fun execute(
        command: String,
        timeoutSeconds: Long = DEFAULT_TIMEOUT_SECONDS
    ): Result {
        return try {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds)
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val output = FutureTask { process.inputStream.bufferedReader().use { it.readText().trim() } }
            try {
                process.outputStream.close()
                thread(isDaemon = true, name = "tortoise-root-output") { output.run() }
                if (!process.waitFor(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)) throw TimeoutException()
                Result(
                    exitCode = process.exitValue(),
                    output = output.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS),
                    timedOut = false
                )
            } finally {
                if (process.isAlive) process.destroyForcibly()
                output.cancel(true)
            }
        } catch (_: TimeoutException) {
            Log.w(TAG, "Root command timed out after ${timeoutSeconds}s")
            Result(exitCode = -1, output = "", timedOut = true)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to execute root command", e)
            Result(exitCode = -1, output = e.message ?: "", timedOut = false, exception = e)
        }
    }

    /**
     * Convenience wrapper that returns `true` when exit code is 0.
     *
     * @param command The shell command (without the "su -c" prefix)
     * @param timeoutSeconds Maximum wait time
     * @return `true` if the command succeeded (exit code 0), `false` otherwise
     */
    fun executeForSuccess(
        command: String,
        timeoutSeconds: Long = DEFAULT_TIMEOUT_SECONDS
    ): Boolean = execute(command, timeoutSeconds).isSuccess

    /**
     * Verifies that su runs as UID 0, allowing time for a root manager's consent prompt.
     */
    fun checkRootAccess(): Boolean {
        val result = execute("id -u", timeoutSeconds = 30)
        val hasRoot = result.isSuccess && result.output == "0"
        Log.d(TAG, "Root access check: $hasRoot")
        return hasRoot
    }
}
