package com.autotap.app.backend

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.ShizukuRemoteProcess
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit

object ProcessUtils {
    suspend fun run(
        processBuilder: () -> Process,
        timeoutMs: Long,
    ): ShellResult = withContext(Dispatchers.IO) {
        var process: Process? = null
        try {
            process = processBuilder()
            val stdoutBuf = ByteArrayOutputStream()
            val stderrBuf = ByteArrayOutputStream()

            val outThread = Thread { copyStream(process.inputStream, stdoutBuf) }
            val errThread = Thread { copyStream(process.errorStream, stderrBuf) }
            outThread.start()
            errThread.start()

            val finished = if (process is ShizukuRemoteProcess) {
                process.waitForTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            } else {
                process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            }
            if (!finished) {
                process.destroy()
                outThread.join(500)
                errThread.join(500)
                return@withContext ShellResult(
                    exitCode = -1,
                    stdout = stdoutBuf.toString(Charsets.UTF_8.name()),
                    stderr = "timeout (${timeoutMs}ms)",
                )
            }

            outThread.join(1000)
            errThread.join(1000)

            val exitCode = if (process is ShizukuRemoteProcess) {
                process.waitFor()
            } else {
                process.exitValue()
            }
            ShellResult(
                exitCode = exitCode,
                stdout = stdoutBuf.toString(Charsets.UTF_8.name()),
                stderr = stderrBuf.toString(Charsets.UTF_8.name()),
            )
        } catch (t: Throwable) {
            process?.destroy()
            ShellResult(
                exitCode = -1,
                stdout = "",
                stderr = t.message ?: t.javaClass.simpleName,
            )
        }
    }

    private fun copyStream(input: InputStream, output: ByteArrayOutputStream) {
        try {
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count == -1) break
                output.write(buffer, 0, count)
            }
        } catch (_: Throwable) {
            // Stream closed when process exits or times out.
        }
    }
}
