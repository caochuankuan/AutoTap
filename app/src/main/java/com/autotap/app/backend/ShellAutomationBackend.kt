package com.autotap.app.backend

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.view.WindowManager
import com.autotap.app.R
import com.autotap.app.model.BackendStatus
import com.autotap.app.model.LaunchTarget
import com.autotap.app.model.SwipeDirection
import com.autotap.app.model.UiNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ShellResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
) {
    val isSuccess: Boolean get() = exitCode == 0
    val combined: String
        get() = listOf(stdout, stderr).filter { it.isNotBlank() }.joinToString("\n").trim()
}

abstract class ShellAutomationBackend(
    protected val context: Context,
) : AutomationBackend {

    protected abstract suspend fun exec(command: String, timeoutMs: Long = 10_000L): ShellResult

    private val dumpPath = "/data/local/tmp/autotap_ui.xml"

    override fun screenSize(): Pair<Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            bounds.width().coerceAtLeast(1) to bounds.height().coerceAtLeast(1)
        } else {
            val dm = context.resources.displayMetrics
            dm.widthPixels.coerceAtLeast(1) to dm.heightPixels.coerceAtLeast(1)
        }
    }

    override suspend fun launchApp(target: String): Result<Unit> = withContext(Dispatchers.IO) {
        val raw = target.trim()
        if (raw.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException(context.getString(R.string.err_target_empty)))
        }
        val parsed = LaunchTarget.parse(raw)
            ?: return@withContext Result.failure(
                IllegalArgumentException(context.getString(R.string.err_target_invalid, raw))
            )

        val cmd = if (parsed.hasActivity) {
            "am start -n '${parsed.packageName}/${parsed.resolvedActivity}'"
        } else {
            val launchComponent = resolveLauncherComponent(parsed.packageName)
            when {
                launchComponent != null -> "am start -n '$launchComponent'"
                parsed.packageName == "com.android.settings" -> "am start -a android.settings.SETTINGS"
                else -> "monkey -p ${parsed.packageName} -c android.intent.category.LAUNCHER 1"
            }
        }

        val res = exec(cmd)
        if (res.isSuccess && !res.combined.contains("Error", ignoreCase = true)) {
            Result.success(Unit)
        } else {
            Result.failure(
                IllegalStateException(
                    context.getString(
                        R.string.err_launch_failed,
                        parsed.componentString,
                        res.combined.ifBlank { "exit=${res.exitCode}" },
                    )
                )
            )
        }
    }

    override suspend fun dumpNodes(timeoutMs: Long): Result<List<UiNode>> = withContext(Dispatchers.IO) {
        // Two attempts help when an app is briefly animating during page transitions.
        val deadline = System.currentTimeMillis() + timeoutMs.coerceAtLeast(1_000L)
        var lastError = ""
        repeat(2) { attempt ->
            val remaining = deadline - System.currentTimeMillis()
            if (remaining < 500L) return@repeat
            val cmd = "rm -f $dumpPath && uiautomator dump $dumpPath >/dev/null 2>&1 && cat $dumpPath"
            val res = exec(cmd, timeoutMs = remaining.coerceIn(500L, 12_000L))
            if (res.isSuccess && res.stdout.contains("<hierarchy")) {
                val parsed = UiDumpParser.parse(res.stdout)
                if (parsed.isNotEmpty()) {
                    return@withContext Result.success(parsed)
                }
            }
            lastError = res.combined.ifBlank { "empty uiautomator dump (attempt ${attempt + 1})" }
        }
        Result.failure(
            IllegalStateException(context.getString(R.string.err_dump_failed, lastError))
        )
    }

    override suspend fun click(node: UiNode): Result<Unit> = withContext(Dispatchers.IO) {
        val target = node.tapBounds
        if (!target.isValid) {
            return@withContext Result.failure(
                IllegalStateException(context.getString(R.string.err_node_invalid, node.displayLabel))
            )
        }
        tapPoint(target.centerX, target.centerY)
    }

    override suspend fun tapPoint(x: Int, y: Int): Result<Unit> = withContext(Dispatchers.IO) {
        val res = exec("input tap $x $y")
        if (res.isSuccess) Result.success(Unit)
        else Result.failure(
            IllegalStateException(
                context.getString(R.string.err_click_failed, res.combined.ifBlank { "exit=${res.exitCode}" })
            )
        )
    }

    override suspend fun inputText(text: String, clearFirst: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val isAscii = text.all { it.code in 0x20..0x7E }
        if (!isAscii) {
            // Android `input text` throws NPE on non-ASCII characters; paste via clipboard instead.
            val copied = withContext(Dispatchers.Main) {
                runCatching {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("autotap", text))
                }.isSuccess
            }
            if (!copied) {
                return@withContext Result.failure(
                    IllegalStateException(context.getString(R.string.err_input_failed, "clipboard copy failed"))
                )
            }
            val clearPrefix = if (clearFirst) {
                "input keyevent 29 --meta-state 4096 && input keyevent 67 && "
            } else {
                ""
            }
            val res = exec("${clearPrefix}input keyevent 279")
            return@withContext if (res.isSuccess) Result.success(Unit)
            else Result.failure(
                IllegalStateException(
                    context.getString(R.string.err_input_failed, res.combined.ifBlank { "exit=${res.exitCode}" })
                )
            )
        }

        val escaped = text
            .replace("\\", "\\\\")
            .replace("'", "'\\''")
            .replace(" ", "%s")
        val clearCmd = if (clearFirst) {
            "input keyevent 123 && for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do input keyevent 67; done && "
        } else {
            ""
        }
        val res = exec("${clearCmd}input text '$escaped'")
        if (res.isSuccess) Result.success(Unit)
        else Result.failure(
            IllegalStateException(
                context.getString(R.string.err_input_failed, res.combined.ifBlank { "exit=${res.exitCode}" })
            )
        )
    }

    override suspend fun swipe(direction: SwipeDirection, durationMs: Long): Result<Unit> = withContext(Dispatchers.IO) {
        val (width, height) = screenSize()
        val cx = width / 2
        val cy = height / 2
        val dur = durationMs.coerceIn(100L, 3000L)
        val (sx, sy, ex, ey) = when (direction) {
            SwipeDirection.UP -> listOf(cx, (height * 0.78f).toInt(), cx, (height * 0.28f).toInt())
            SwipeDirection.DOWN -> listOf(cx, (height * 0.28f).toInt(), cx, (height * 0.78f).toInt())
            SwipeDirection.LEFT -> listOf((width * 0.82f).toInt(), cy, (width * 0.18f).toInt(), cy)
            SwipeDirection.RIGHT -> listOf((width * 0.18f).toInt(), cy, (width * 0.82f).toInt(), cy)
        }
        val res = exec("input swipe $sx $sy $ex $ey $dur")
        if (res.isSuccess) Result.success(Unit)
        else Result.failure(
            IllegalStateException(
                context.getString(R.string.err_swipe_failed, res.combined.ifBlank { "exit=${res.exitCode}" })
            )
        )
    }

    override suspend fun pressBack(): Result<Unit> = withContext(Dispatchers.IO) {
        val res = exec("input keyevent 4")
        if (res.isSuccess) Result.success(Unit)
        else Result.failure(
            IllegalStateException(
                context.getString(R.string.err_back_failed, res.combined.ifBlank { "exit=${res.exitCode}" })
            )
        )
    }

    private fun resolveLauncherComponent(packageName: String): String? {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(packageName)
        }
        val resolve = context.packageManager.queryIntentActivities(intent, 0).firstOrNull() ?: return null
        val activity = resolve.activityInfo ?: return null
        return "${activity.packageName}/${activity.name}"
    }
}
