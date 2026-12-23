package com.autotap.app.backend

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.WindowManager
import com.autotap.app.R
import com.autotap.app.model.BackendStatus
import com.autotap.app.model.ExecutionMode
import com.autotap.app.model.LaunchTarget
import com.autotap.app.model.SwipeDirection
import com.autotap.app.model.UiNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AccessibilityAutomationBackend(
    private val context: Context,
) : AutomationBackend {

    override val mode: ExecutionMode = ExecutionMode.ACCESSIBILITY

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

    override suspend fun checkStatus(): BackendStatus {
        val service = AutoTapAccessibilityService.instance
        return if (service != null) {
            BackendStatus(
                ready = true,
                detail = context.getString(R.string.status_a11y_ready),
            )
        } else {
            BackendStatus(
                ready = false,
                detail = context.getString(R.string.status_a11y_not_ready),
                canRequestSetup = true,
                setupActionLabel = context.getString(R.string.status_a11y_action),
            )
        }
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    override suspend fun launchApp(target: String): Result<Unit> = withContext(Dispatchers.Main) {
        val raw = target.trim()
        if (raw.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException(context.getString(R.string.err_target_empty)))
        }
        val parsed = LaunchTarget.parse(raw)
            ?: return@withContext Result.failure(
                IllegalArgumentException(context.getString(R.string.err_target_invalid, raw))
            )

        val intent = if (parsed.hasActivity) {
            Intent().setComponent(ComponentName(parsed.packageName, parsed.resolvedActivity))
        } else if (parsed.packageName == "com.android.settings") {
            Intent(Settings.ACTION_SETTINGS)
        } else {
            context.packageManager.getLaunchIntentForPackage(parsed.packageName)
        } ?: return@withContext Result.failure(
            IllegalStateException(context.getString(R.string.err_launcher_missing, parsed.packageName))
        )

        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launcherContext = AutoTapAccessibilityService.instance ?: context
        return@withContext try {
            launcherContext.startActivity(intent)
            Result.success(Unit)
        } catch (se: SecurityException) {
            Result.failure(
                IllegalStateException(
                    context.getString(
                        R.string.err_launch_security,
                        parsed.componentString,
                        se.message ?: "SecurityException",
                    )
                )
            )
        } catch (anf: ActivityNotFoundException) {
            Result.failure(
                IllegalStateException(context.getString(R.string.err_activity_missing, parsed.componentString))
            )
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun dumpNodes(timeoutMs: Long): Result<List<UiNode>> = withContext(Dispatchers.Main) {
        val service = AutoTapAccessibilityService.instance
            ?: return@withContext Result.failure(IllegalStateException(context.getString(R.string.err_a11y_disconnected)))
        val nodes = service.dumpUiNodes()
        if (nodes.isEmpty()) {
            Result.failure(IllegalStateException(context.getString(R.string.err_a11y_no_nodes)))
        } else {
            Result.success(nodes)
        }
    }

    override suspend fun click(node: UiNode): Result<Unit> = withContext(Dispatchers.Main) {
        val service = AutoTapAccessibilityService.instance
            ?: return@withContext Result.failure(IllegalStateException(context.getString(R.string.err_a11y_disconnected)))

        if (service.clickByNodeAction(node)) {
            return@withContext Result.success(Unit)
        }
        val target = node.tapBounds
        if (!target.isValid) {
            return@withContext Result.failure(
                IllegalStateException(context.getString(R.string.err_node_invalid, node.displayLabel))
            )
        }
        val ok = service.dispatchTap(target.centerX.toFloat(), target.centerY.toFloat())
        if (ok) Result.success(Unit)
        else Result.failure(
            IllegalStateException(context.getString(R.string.err_click_failed, node.displayLabel))
        )
    }

    override suspend fun tapPoint(x: Int, y: Int): Result<Unit> = withContext(Dispatchers.Main) {
        val service = AutoTapAccessibilityService.instance
            ?: return@withContext Result.failure(IllegalStateException(context.getString(R.string.err_a11y_disconnected)))
        val ok = service.dispatchTap(x.toFloat(), y.toFloat())
        if (ok) Result.success(Unit)
        else Result.failure(
            IllegalStateException(context.getString(R.string.err_click_failed, "($x, $y)"))
        )
    }

    override suspend fun inputText(text: String, clearFirst: Boolean): Result<Unit> = withContext(Dispatchers.Main) {
        val service = AutoTapAccessibilityService.instance
            ?: return@withContext Result.failure(IllegalStateException(context.getString(R.string.err_a11y_disconnected)))
        val ok = service.inputTextToFocused(text, clearFirst)
        if (ok) Result.success(Unit)
        else Result.failure(IllegalStateException(context.getString(R.string.err_input_no_focus)))
    }

    override suspend fun swipe(direction: SwipeDirection, durationMs: Long): Result<Unit> = withContext(Dispatchers.Main) {
        val service = AutoTapAccessibilityService.instance
            ?: return@withContext Result.failure(IllegalStateException(context.getString(R.string.err_a11y_disconnected)))
        val (width, height) = screenSize()
        val cx = width / 2f
        val cy = height / 2f
        val dur = durationMs.coerceIn(100L, 3000L)
        val (sx, sy, ex, ey) = when (direction) {
            SwipeDirection.UP -> listOf(cx, height * 0.78f, cx, height * 0.28f)
            SwipeDirection.DOWN -> listOf(cx, height * 0.28f, cx, height * 0.78f)
            SwipeDirection.LEFT -> listOf(width * 0.82f, cy, width * 0.18f, cy)
            SwipeDirection.RIGHT -> listOf(width * 0.18f, cy, width * 0.82f, cy)
        }
        val ok = service.dispatchSwipe(sx, sy, ex, ey, dur)
        if (ok) Result.success(Unit)
        else Result.failure(IllegalStateException(context.getString(R.string.err_swipe_failed, direction.name)))
    }

    override suspend fun pressBack(): Result<Unit> = withContext(Dispatchers.Main) {
        val service = AutoTapAccessibilityService.instance
            ?: return@withContext Result.failure(IllegalStateException(context.getString(R.string.err_a11y_disconnected)))
        if (service.pressBackAction()) Result.success(Unit)
        else Result.failure(IllegalStateException(context.getString(R.string.err_back_failed, "GLOBAL_ACTION_BACK")))
    }
}
