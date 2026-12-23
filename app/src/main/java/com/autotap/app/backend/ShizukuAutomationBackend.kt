package com.autotap.app.backend

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.autotap.app.R
import com.autotap.app.BuildConfig
import com.autotap.app.model.BackendStatus
import com.autotap.app.model.ExecutionMode
import com.autotap.app.model.LaunchTarget
import com.autotap.app.model.SwipeDirection
import com.autotap.app.model.UiNode
import com.autotap.app.service.IUiAutomationService
import com.autotap.app.service.ShizukuUiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.lang.reflect.Method
import kotlin.coroutines.resume

class ShizukuAutomationBackend(
    context: Context,
) : ShellAutomationBackend(context) {

    override val mode: ExecutionMode = ExecutionMode.SHIZUKU

    private val bindMutex = Mutex()
    @Volatile
    private var uiService: IUiAutomationService? = null
    private var serviceConnection: ServiceConnection? = null

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShizukuUiService::class.java.name)
        )
            .daemon(false)
            .tag("autotap_shizuku_ui")
            .processNameSuffix("shizuku_ui")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val newProcessMethod: Method by lazy {
        Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        ).apply { isAccessible = true }
    }

    override suspend fun checkStatus(): BackendStatus {
        val alive = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        if (!alive) {
            return BackendStatus(
                ready = false,
                detail = context.getString(R.string.status_shizuku_not_running),
                canRequestSetup = true,
                setupActionLabel = context.getString(R.string.status_shizuku_refresh),
            )
        }

        if (Shizuku.isPreV11()) {
            return BackendStatus(
                ready = false,
                detail = context.getString(R.string.status_shizuku_old),
            )
        }

        val granted = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            return BackendStatus(
                ready = false,
                detail = context.getString(R.string.status_shizuku_not_granted),
                canRequestSetup = true,
                setupActionLabel = context.getString(R.string.status_shizuku_grant),
            )
        }

        // Never allow duplicate orphaned shizuku_ui or RootDaemonMain processes to squat the single UiAutomation slot.
        cleanupOrphanPeers(keepPid = null)

        val svc = ensureUserService(timeoutMs = 4_000L)
        if (svc != null) {
            val ping = runCatching { svc.ping() }.getOrDefault("")
            if (ping.startsWith("ok")) {
                return BackendStatus(
                    ready = true,
                    detail = context.getString(R.string.status_shizuku_ready, "UserService $ping"),
                )
            }
            if (ping.startsWith("err:")) {
                // Rebind a fresh UserService after wiping stale peers.
                val myPid = extractPid(ping)
                cleanupOrphanPeers(keepPid = myPid)
                val retryPing = runCatching { svc.ping() }.getOrDefault("")
                if (retryPing.startsWith("ok")) {
                    return BackendStatus(
                        ready = true,
                        detail = context.getString(R.string.status_shizuku_ready, "UserService $retryPing"),
                    )
                }
            }
        }

        val idRes = exec("id", timeoutMs = 4_000L)
        return if (idRes.isSuccess) {
            BackendStatus(
                ready = true,
                detail = context.getString(R.string.status_shizuku_ready, idRes.stdout.trim().take(48)),
            )
        } else {
            BackendStatus(
                ready = false,
                detail = context.getString(R.string.status_shizuku_test_failed, idRes.combined),
                canRequestSetup = true,
                setupActionLabel = context.getString(R.string.status_shizuku_recheck),
            )
        }
    }

    private suspend fun ensureUserService(timeoutMs: Long = 3_500L): IUiAutomationService? {
        val existing = uiService
        if (existing != null && runCatching { existing.asBinder().pingBinder() }.getOrDefault(false)) {
            return existing
        }
        return bindMutex.withLock {
            val again = uiService
            if (again != null && runCatching { again.asBinder().pingBinder() }.getOrDefault(false)) {
                return@withLock again
            }
            if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return@withLock null
            if (runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false).not()) {
                return@withLock null
            }

            // Kill any stale UserService / RootDaemon leftover from a previous force-stopped app instance before binding.
            cleanupOrphanPeers(keepPid = null)

            withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine { cont ->
                    val conn = object : ServiceConnection {
                        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                            val stub = service?.let { IUiAutomationService.Stub.asInterface(it) }
                            uiService = stub
                            if (cont.isActive) cont.resume(stub)
                        }

                        override fun onServiceDisconnected(name: ComponentName?) {
                            uiService = null
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                    serviceConnection = conn
                    try {
                        Shizuku.bindUserService(userServiceArgs, conn)
                    } catch (_: Throwable) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }
    }

    override suspend fun dumpNodes(timeoutMs: Long): Result<List<UiNode>> = withContext(Dispatchers.IO) {
        val svc = ensureUserService(timeoutMs = timeoutMs.coerceAtMost(3_500L))
        if (svc != null) {
            val fastResult = runCatching {
                val json = svc.dumpNodesJson()
                PrivilegedNodeCodec.decode(json)
            }
            if (fastResult.isSuccess && fastResult.getOrDefault(emptyList()).isNotEmpty()) {
                return@withContext fastResult
            }
        }
        super.dumpNodes(timeoutMs)
    }

    override suspend fun tapPoint(x: Int, y: Int): Result<Unit> = withContext(Dispatchers.IO) {
        val svc = ensureUserService()
        if (svc != null && runCatching { svc.tap(x, y) }.getOrDefault(false)) {
            return@withContext Result.success(Unit)
        }
        super.tapPoint(x, y)
    }

    override suspend fun swipe(direction: SwipeDirection, durationMs: Long): Result<Unit> = withContext(Dispatchers.IO) {
        val svc = ensureUserService()
        if (svc != null) {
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
            if (runCatching { svc.swipe(sx, sy, ex, ey, dur) }.getOrDefault(false)) {
                return@withContext Result.success(Unit)
            }
        }
        super.swipe(direction, durationMs)
    }

    override suspend fun pressBack(): Result<Unit> = withContext(Dispatchers.IO) {
        val svc = ensureUserService()
        if (svc != null && runCatching { svc.pressBack() }.getOrDefault(false)) {
            return@withContext Result.success(Unit)
        }
        super.pressBack()
    }

    override suspend fun inputText(text: String, clearFirst: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val svc = ensureUserService()
        if (svc != null && runCatching { svc.inputText(text, clearFirst) }.getOrDefault(false)) {
            return@withContext Result.success(Unit)
        }
        super.inputText(text, clearFirst)
    }

    override suspend fun launchApp(target: String): Result<Unit> = withContext(Dispatchers.IO) {
        val parsed = LaunchTarget.parse(target.trim())
        if (parsed != null) {
            val svc = ensureUserService()
            if (svc != null) {
                val err = runCatching { svc.launchComponent(parsed.packageName, parsed.resolvedActivity) }.getOrNull()
                if (err == "") return@withContext Result.success(Unit)
            }
        }
        super.launchApp(target)
    }

    fun release() {
        val conn = serviceConnection
        serviceConnection = null
        uiService = null
        if (conn != null) {
            runCatching { Shizuku.unbindUserService(userServiceArgs, conn, true) }
        }
    }

    fun releaseUiSlot() {
        runCatching { uiService?.releaseUi() }
        runCatching { uiService?.destroy() }
        release()
    }

    suspend fun cleanupStaleProcess() = withContext(Dispatchers.IO) {
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return@withContext
        if (runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false).not()) {
            return@withContext
        }
        cleanupOrphanPeers(keepPid = null)
        release()
    }

    private suspend fun cleanupOrphanPeers(keepPid: Int?) {
        val pkg = context.packageName
        val cmd = if (keepPid != null) {
            "for p in \$(pidof $pkg:shizuku_ui 2>/dev/null); do [ \"\$p\" != \"$keepPid\" ] && kill -9 \"\$p\" 2>/dev/null || true; done; " +
                "pkill -9 -f 'RootDaemonMain $pkg' 2>/dev/null || true"
        } else {
            "for p in \$(pidof $pkg:shizuku_ui 2>/dev/null); do kill -9 \"\$p\" 2>/dev/null || true; done; " +
                "pkill -9 -f 'RootDaemonMain $pkg' 2>/dev/null || true"
        }
        runCatching { exec(cmd, timeoutMs = 2_000L) }
    }

    private fun extractPid(ping: String): Int? {
        val match = Regex("""pid=(\d+)""").find(ping) ?: return null
        return match.groupValues.getOrNull(1)?.toIntOrNull()
    }
    fun requestPermission(requestCode: Int = SHIZUKU_REQUEST_CODE): Boolean {
        return try {
            if (!Shizuku.pingBinder()) return false
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) return true
            Shizuku.requestPermission(requestCode)
            true
        } catch (_: Throwable) {
            false
        }
    }

    override suspend fun exec(command: String, timeoutMs: Long): ShellResult {
        return try {
            if (!Shizuku.pingBinder()) {
                return ShellResult(-1, "", context.getString(R.string.err_shizuku_disconnected))
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                return ShellResult(-1, "", context.getString(R.string.err_shizuku_no_perm))
            }
            ProcessUtils.run(
                processBuilder = {
                    newProcessMethod.invoke(
                        null,
                        arrayOf("sh", "-c", command),
                        null,
                        null,
                    ) as Process
                },
                timeoutMs = timeoutMs,
            )
        } catch (t: Throwable) {
            ShellResult(-1, "", t.cause?.message ?: t.message ?: t.javaClass.simpleName)
        }
    }

    companion object {
        const val SHIZUKU_REQUEST_CODE = 1001
    }
}
