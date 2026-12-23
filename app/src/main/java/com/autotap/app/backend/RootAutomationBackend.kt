package com.autotap.app.backend

import android.content.Context
import android.net.LocalSocket
import android.net.LocalSocketAddress
import com.autotap.app.R
import com.autotap.app.model.BackendStatus
import com.autotap.app.model.ExecutionMode
import com.autotap.app.model.LaunchTarget
import com.autotap.app.model.SwipeDirection
import com.autotap.app.model.UiNode
import com.autotap.app.service.RootDaemonMain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter

class RootAutomationBackend(
    context: Context,
) : ShellAutomationBackend(context) {

    override val mode: ExecutionMode = ExecutionMode.ROOT

    private val daemonMutex = Mutex()
    private val socketName = "${context.packageName}.rootui"
    private var daemonProcess: Process? = null
    private var clientSocket: LocalSocket? = null
    private var reader: BufferedReader? = null
    private var writer: BufferedWriter? = null

    override suspend fun checkStatus(): BackendStatus {
        val daemonPing = requestDaemon(JSONObject().put("op", "ping"), timeoutMs = 4_000L)
        if (daemonPing != null && daemonPing.optBoolean("ok")) {
            val data = daemonPing.optString("data")
            if (data.startsWith("ok")) {
                return BackendStatus(
                    ready = true,
                    detail = context.getString(R.string.status_root_ready, "Daemon $data"),
                )
            }
        }
        val res = exec("id", timeoutMs = 5_000L)
        return if (res.isSuccess && res.stdout.contains("uid=0")) {
            BackendStatus(
                ready = true,
                detail = context.getString(R.string.status_root_ready, res.stdout.trim().take(48)),
            )
        } else {
            BackendStatus(
                ready = false,
                detail = res.combined.ifBlank { context.getString(R.string.status_root_not_ready) },
                canRequestSetup = true,
                setupActionLabel = context.getString(R.string.status_root_retry),
            )
        }
    }

    private suspend fun requestDaemon(req: JSONObject, timeoutMs: Long = 3_000L): JSONObject? =
        withContext(Dispatchers.IO) {
            daemonMutex.withLock {
                if (!ensureDaemonConnected(timeoutMs)) return@withLock null
                try {
                    val w = writer ?: return@withLock null
                    val r = reader ?: return@withLock null
                    w.write(req.toString())
                    w.newLine()
                    w.flush()
                    val line = r.readLine() ?: throw IllegalStateException("EOF")
                    JSONObject(line)
                } catch (_: Throwable) {
                    closeClientLocked()
                    null
                }
            }
        }

    private suspend fun ensureDaemonConnected(timeoutMs: Long): Boolean {
        if (clientSocket?.isConnected == true) {
            return true
        }
        if (tryConnectSocket()) return true

        // Clear any lingering shizuku_ui process holding the single global UiAutomation slot.
        runCatching {
            exec(
                "for p in \$(pidof ${context.packageName}:shizuku_ui 2>/dev/null); do kill -9 \"\$p\" 2>/dev/null || true; done; " +
                    "pkill -9 -f 'RootDaemonMain ${context.packageName}' 2>/dev/null || true",
                timeoutMs = 2_000L,
            )
        }

        val apkPath = context.applicationInfo.sourceDir
        val mainClass = RootDaemonMain::class.java.name
        val cmd = "CLASSPATH='$apkPath' app_process / $mainClass $socketName"
        try {
            daemonProcess = ProcessBuilder("su", "-c", cmd).start()
        } catch (_: Throwable) {
            return false
        }

        val deadline = System.currentTimeMillis() + timeoutMs.coerceIn(1_000L, 6_000L)
        while (System.currentTimeMillis() < deadline) {
            if (tryConnectSocket()) return true
            delay(80L)
        }
        return false
    }

    private fun tryConnectSocket(): Boolean {
        return try {
            val sock = LocalSocket()
            sock.connect(LocalSocketAddress(socketName, LocalSocketAddress.Namespace.ABSTRACT))
            sock.soTimeout = 4_000
            clientSocket = sock
            reader = BufferedReader(InputStreamReader(sock.inputStream, Charsets.UTF_8))
            writer = BufferedWriter(OutputStreamWriter(sock.outputStream, Charsets.UTF_8))
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun closeClientLocked() {
        runCatching { clientSocket?.close() }
        clientSocket = null
        reader = null
        writer = null
    }

    override suspend fun dumpNodes(timeoutMs: Long): Result<List<UiNode>> = withContext(Dispatchers.IO) {
        val resp = requestDaemon(JSONObject().put("op", "dump"), timeoutMs = timeoutMs.coerceAtMost(4_000L))
        if (resp != null && resp.optBoolean("ok")) {
            val parsed = runCatching { PrivilegedNodeCodec.decode(resp.optString("data")) }
            if (parsed.isSuccess && parsed.getOrDefault(emptyList()).isNotEmpty()) {
                return@withContext parsed
            }
        }
        super.dumpNodes(timeoutMs)
    }

    override suspend fun tapPoint(x: Int, y: Int): Result<Unit> = withContext(Dispatchers.IO) {
        val resp = requestDaemon(JSONObject().put("op", "tap").put("x", x).put("y", y))
        if (resp != null && resp.optBoolean("ok") && resp.optBoolean("data")) {
            return@withContext Result.success(Unit)
        }
        super.tapPoint(x, y)
    }

    override suspend fun swipe(direction: SwipeDirection, durationMs: Long): Result<Unit> = withContext(Dispatchers.IO) {
        val (width, height) = screenSize()
        val cx = width / 2
        val cy = height / 2
        val dur = durationMs.coerceIn(100L, 3000L).toInt()
        val (sx, sy, ex, ey) = when (direction) {
            SwipeDirection.UP -> listOf(cx, (height * 0.78f).toInt(), cx, (height * 0.28f).toInt())
            SwipeDirection.DOWN -> listOf(cx, (height * 0.28f).toInt(), cx, (height * 0.78f).toInt())
            SwipeDirection.LEFT -> listOf((width * 0.82f).toInt(), cy, (width * 0.18f).toInt(), cy)
            SwipeDirection.RIGHT -> listOf((width * 0.18f).toInt(), cy, (width * 0.82f).toInt(), cy)
        }
        val resp = requestDaemon(
            JSONObject()
                .put("op", "swipe")
                .put("sx", sx)
                .put("sy", sy)
                .put("ex", ex)
                .put("ey", ey)
                .put("dur", dur),
        )
        if (resp != null && resp.optBoolean("ok") && resp.optBoolean("data")) {
            return@withContext Result.success(Unit)
        }
        super.swipe(direction, durationMs)
    }

    override suspend fun pressBack(): Result<Unit> = withContext(Dispatchers.IO) {
        val resp = requestDaemon(JSONObject().put("op", "back"))
        if (resp != null && resp.optBoolean("ok") && resp.optBoolean("data")) {
            return@withContext Result.success(Unit)
        }
        super.pressBack()
    }

    override suspend fun inputText(text: String, clearFirst: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val resp = requestDaemon(
            JSONObject().put("op", "input").put("text", text).put("clear", clearFirst)
        )
        if (resp != null && resp.optBoolean("ok") && resp.optBoolean("data")) {
            return@withContext Result.success(Unit)
        }
        super.inputText(text, clearFirst)
    }

    override suspend fun launchApp(target: String): Result<Unit> = withContext(Dispatchers.IO) {
        val parsed = LaunchTarget.parse(target.trim())
        if (parsed != null) {
            val resp = requestDaemon(
                JSONObject()
                    .put("op", "launch")
                    .put("pkg", parsed.packageName)
                    .put("act", parsed.resolvedActivity),
            )
            if (resp != null && resp.optBoolean("ok") && resp.optString("data").isEmpty()) {
                return@withContext Result.success(Unit)
            }
        }
        super.launchApp(target)
    }

    fun release() {
        runCatching { clientSocket?.close() }
        runCatching { daemonProcess?.destroy() }
        clientSocket = null
        reader = null
        writer = null
        daemonProcess = null
    }

    suspend fun releaseUiSlot() {
        withContext(Dispatchers.IO) {
            daemonMutex.withLock {
                try {
                    val w = writer
                    val r = reader
                    if (w != null && r != null) {
                        w.write(JSONObject().put("op", "destroy").toString())
                        w.newLine()
                        w.flush()
                        runCatching { r.readLine() }
                    }
                } catch (_: Throwable) {
                } finally {
                    closeClientLocked()
                    runCatching { daemonProcess?.destroy() }
                    daemonProcess = null
                }
            }
        }
    }

    override suspend fun exec(command: String, timeoutMs: Long): ShellResult {
        return ProcessUtils.run(
            processBuilder = {
                ProcessBuilder("su", "-c", command).start()
            },
            timeoutMs = timeoutMs,
        )
    }
}
