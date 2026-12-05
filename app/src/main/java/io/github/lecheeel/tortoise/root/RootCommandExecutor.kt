package io.github.lecheeel.tortoise.root

import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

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
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()

            process.outputStream.close()

            val output = BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                reader.readText().trim()
            }

            val completed = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)

            if (!completed) {
                Log.w(TAG, "Command timed out after ${timeoutSeconds}s: $command")
                process.destroy()
                return Result(exitCode = -1, output = output, timedOut = true)
            }

            val exitCode = process.exitValue()
            Result(exitCode = exitCode, output = output, timedOut = false)

        } catch (e: Exception) {
            Log.e(TAG, "Failed to execute root command: $command", e)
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
     * Quick root-access probe: runs `echo test` via su and verifies
     * that the output is "test" with exit code 0.
     */
    fun checkRootAccess(): Boolean {
        val result = execute("echo test", timeoutSeconds = 5)
        val hasRoot = result.isSuccess && result.output == "test"
        Log.d(TAG, "Root access check: $hasRoot")
        return hasRoot
    }
}
