package com.autotap.app.backend

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.content.ClipData
import android.graphics.Rect
import android.os.Bundle
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.lang.reflect.Constructor
import java.lang.reflect.Method
import java.util.concurrent.TimeUnit

/**
 * In-process UiAutomation + InputEvent engine that runs inside a privileged
 * Shizuku UserService (shell/root) or a Root app_process daemon.
 *
 * Uses FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES so existing system
 * accessibility services remain enabled.
 */
class PrivilegedUiEngine {
    private val lock = Any()
    private var handlerThread: HandlerThread? = null
    private var uiAutomation: UiAutomation? = null
    private var disconnectMethod: Method? = null
    private var inputManagerInstance: Any? = null
    private var injectInputEventMethod: Method? = null
    private var lastError: String = ""

    fun isConnected(): Boolean = synchronized(lock) { uiAutomation != null }

    fun ping(): String {
        return try {
            synchronized(lock) {
                ensureConnected()
            }
            "ok uid=${Process.myUid()} pid=${Process.myPid()}"
        } catch (t: Throwable) {
            val msg = t.cause?.message ?: t.message ?: t.javaClass.simpleName
            lastError = msg
            Log.w(TAG, "ping failed: $msg")
            "err:$msg"
        }
    }

    fun disconnectUiAutomation() {
        synchronized(lock) {
            val ua = uiAutomation
            uiAutomation = null
            if (ua != null) {
                runCatching { disconnectMethod?.invoke(ua) }
            }
            handlerThread?.quitSafely()
            handlerThread = null
            Log.i(TAG, "UiAutomation disconnected pid=${Process.myPid()}")
        }
    }

    private fun ensureConnected(): UiAutomation {
        val existing = uiAutomation
        if (existing != null) return existing

        // AccessibilityInteractionClient creates a Handler on the main looper in standalone app_process.
        if (Looper.myLooper() == null && Looper.getMainLooper() == null) {
            Looper.prepareMainLooper()
        }

        val connCls = Class.forName("android.app.UiAutomationConnection")
        val conn = connCls.getDeclaredConstructor().newInstance()
        val iConnCls = Class.forName("android.app.IUiAutomationConnection")

        val ht = HandlerThread("autotap-uiautomation")
        ht.start()

        val ctor: Constructor<UiAutomation> = UiAutomation::class.java
            .getDeclaredConstructor(Looper::class.java, iConnCls)
            .apply { isAccessible = true }
        val ua = ctor.newInstance(ht.looper, conn)

        val connect = UiAutomation::class.java.getDeclaredMethod("connect", Int::class.javaPrimitiveType)
        connect.isAccessible = true
        try {
            connect.invoke(ua, UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        } catch (t: Throwable) {
            ht.quitSafely()
            val unwrapped = t.cause ?: t
            lastError = unwrapped.message ?: unwrapped.javaClass.simpleName
            throw unwrapped
        }

        val info = ua.serviceInfo
        if (info != null) {
            info.flags = info.flags or
                AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            ua.serviceInfo = info
        }

        disconnectMethod = UiAutomation::class.java
            .getDeclaredMethod("disconnect")
            .apply { isAccessible = true }
        handlerThread = ht
        uiAutomation = ua
        lastError = ""
        Log.i(TAG, "UiAutomation connected pid=${Process.myPid()} uid=${Process.myUid()}")
        return ua
    }

    fun dumpNodesJson(): String {
        synchronized(lock) {
            val ua = try {
                ensureConnected()
            } catch (t: Throwable) {
                Log.w(TAG, "dumpNodesJson connect failed: ${t.message}")
                return ""
            }
            runCatching { ua.clearCache() }

            val roots = mutableListOf<AccessibilityNodeInfo>()
            val activeRoot = runCatching { ua.rootInActiveWindow }.getOrNull()
            if (activeRoot != null) roots.add(activeRoot)
            runCatching { ua.windows }.getOrNull()?.forEach { window ->
                val root = window.root ?: return@forEach
                if (root != activeRoot) roots.add(root)
            }
            // If rootInActiveWindow was briefly null during transition, wait slightly and retry once.
            if (roots.isEmpty()) {
                SystemClock.sleep(80L)
                runCatching { ua.clearCache() }
                val retryActive = runCatching { ua.rootInActiveWindow }.getOrNull()
                if (retryActive != null) roots.add(retryActive)
            }

            val arr = JSONArray()
            val rectBuffer = Rect()
            for (root in roots) {
                traverse(root, null, arr, rectBuffer, 0)
            }
            return arr.toString()
        }
    }

    private fun traverse(
        node: AccessibilityNodeInfo?,
        parentClickable: Rect?,
        out: JSONArray,
        rectBuffer: Rect,
        depth: Int,
    ) {
        if (node == null || depth > 48) return
        node.getBoundsInScreen(rectBuffer)
        val left = rectBuffer.left
        val top = rectBuffer.top
        val right = rectBuffer.right
        val bottom = rectBuffer.bottom
        val valid = right > left && bottom > top
        val clickable = node.isClickable

        val nextParent = if (clickable && valid) {
            Rect(left, top, right, bottom)
        } else {
            parentClickable
        }

        val obj = JSONObject()
        obj.put("t", node.text?.toString().orEmpty())
        obj.put("d", node.contentDescription?.toString().orEmpty())
        obj.put("id", node.viewIdResourceName.orEmpty())
        obj.put("c", node.className?.toString().orEmpty())
        obj.put("l", left)
        obj.put("top", top)
        obj.put("r", right)
        obj.put("b", bottom)
        obj.put("cl", clickable)
        obj.put("en", node.isEnabled)
        if (parentClickable != null) {
            obj.put("pl", parentClickable.left)
            obj.put("pt", parentClickable.top)
            obj.put("pr", parentClickable.right)
            obj.put("pb", parentClickable.bottom)
        }
        out.put(obj)

        val childCount = node.childCount
        for (i in 0 until childCount) {
            val child = try {
                node.getChild(i)
            } catch (_: Throwable) {
                null
            }
            traverse(child, nextParent, out, rectBuffer, depth + 1)
        }
    }

    fun tap(x: Int, y: Int): Boolean {
        synchronized(lock) {
            val ua = runCatching { ensureConnected() }.getOrNull() ?: return false
            val now = SystemClock.uptimeMillis()
            val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x.toFloat(), y.toFloat(), 0)
            val up = MotionEvent.obtain(now, now + 45L, MotionEvent.ACTION_UP, x.toFloat(), y.toFloat(), 0)
            down.source = InputDevice.SOURCE_TOUCHSCREEN
            up.source = InputDevice.SOURCE_TOUCHSCREEN
            return try {
                val okDown = injectEvent(ua, down)
                SystemClock.sleep(35L)
                val okUp = injectEvent(ua, up)
                okDown && okUp
            } finally {
                down.recycle()
                up.recycle()
            }
        }
    }

    fun swipe(startX: Int, startY: Int, endX: Int, endY: Int, durationMs: Int): Boolean {
        synchronized(lock) {
            val ua = runCatching { ensureConnected() }.getOrNull() ?: return false
            val duration = durationMs.coerceIn(100, 3000).toLong()
            val steps = (duration / 16L).toInt().coerceIn(6, 90)
            val downTime = SystemClock.uptimeMillis()

            val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, startX.toFloat(), startY.toFloat(), 0)
            down.source = InputDevice.SOURCE_TOUCHSCREEN
            var ok = injectEvent(ua, down)
            down.recycle()
            if (!ok) return false

            for (i in 1..steps) {
                val fraction = i.toFloat() / steps.toFloat()
                val x = startX + (endX - startX) * fraction
                val y = startY + (endY - startY) * fraction
                val targetElapsed = downTime + (duration * i / steps)
                val sleepMs = targetElapsed - SystemClock.uptimeMillis()
                if (sleepMs > 0) SystemClock.sleep(sleepMs)
                val move = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, x, y, 0)
                move.source = InputDevice.SOURCE_TOUCHSCREEN
                injectEvent(ua, move)
                move.recycle()
            }

            val up = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, endX.toFloat(), endY.toFloat(), 0)
            up.source = InputDevice.SOURCE_TOUCHSCREEN
            ok = injectEvent(ua, up)
            up.recycle()
            return ok
        }
    }

    fun pressBack(): Boolean {
        synchronized(lock) {
            val ua = runCatching { ensureConnected() }.getOrNull() ?: return false
            val now = SystemClock.uptimeMillis()
            val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD)
            val up = KeyEvent(now, now + 20L, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD)
            return injectEvent(ua, down) && injectEvent(ua, up)
        }
    }

    fun inputText(text: String, clearFirst: Boolean): Boolean {
        synchronized(lock) {
            val ua = runCatching { ensureConnected() }.getOrNull()
            // Retry briefly in case the field is still gaining focus after a preceding tap.
            val target = if (ua != null) {
                var found: AccessibilityNodeInfo? = null
                for (attempt in 0..3) {
                    runCatching { ua.clearCache() }
                    found = findEditableNode(runCatching { ua.rootInActiveWindow }.getOrNull(), 0)
                        ?: runCatching { ua.windows }.getOrNull()?.firstNotNullOfOrNull { findEditableNode(it.root, 0) }
                    if (found != null) break
                    if (attempt < 3) SystemClock.sleep(100L)
                }
                found
            } else {
                null
            }

            if (target != null) {
                val newText = if (clearFirst) {
                    text
                } else {
                    val existing = target.text?.toString().orEmpty()
                    if (target.isShowingHintText) text else existing + text
                }
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
                }
                if (target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                    return true
                }
            }

            // `input text` crashes with NPE on non-ASCII (e.g. Chinese), so use clipboard paste for Unicode text.
            val isAscii = text.all { it.code in 0x20..0x7E }
            if (!isAscii) {
                return inputViaClipboardPaste(ua, target, text, clearFirst)
            }

            if (clearFirst) {
                if (ua != null) {
                    sendSelectAllAndDelete(ua)
                } else {
                    runShell("input keyevent 123 && input keyevent 67", 4_000L)
                }
            }
            val escaped = text
                .replace("\\", "\\\\")
                .replace("'", "'\\''")
                .replace(" ", "%s")
            return runShell("input text '$escaped'", 6_000L).first == 0
        }
    }

    private fun inputViaClipboardPaste(
        ua: UiAutomation?,
        target: AccessibilityNodeInfo?,
        text: String,
        clearFirst: Boolean,
    ): Boolean {
        val clipSet = setSystemClipboardText(text)
        if (!clipSet) {
            Log.w(TAG, "setSystemClipboardText failed")
            return false
        }
        if (clearFirst) {
            if (ua != null) {
                sendSelectAllAndDelete(ua)
            }
            SystemClock.sleep(60L)
        }
        if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_PASTE)) {
            return true
        }
        if (ua != null) {
            return sendKeyChord(ua, KeyEvent.KEYCODE_V, KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON)
        }
        return runShell("input keyevent 279", 4_000L).first == 0
    }

    private fun sendSelectAllAndDelete(ua: UiAutomation) {
        sendKeyChord(ua, KeyEvent.KEYCODE_A, KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON)
        SystemClock.sleep(40L)
        val now = SystemClock.uptimeMillis()
        injectEvent(ua, KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD))
        injectEvent(ua, KeyEvent(now, now + 20L, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD))
    }

    private fun sendKeyChord(ua: UiAutomation, keyCode: Int, metaState: Int): Boolean {
        val now = SystemClock.uptimeMillis()
        val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, metaState, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD)
        val up = KeyEvent(now, now + 25L, KeyEvent.ACTION_UP, keyCode, 0, metaState, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD)
        return injectEvent(ua, down) && injectEvent(ua, up)
    }

    private fun setSystemClipboardText(text: String): Boolean {
        return runCatching {
            val sm = Class.forName("android.os.ServiceManager")
            val binder = sm.getMethod("getService", String::class.java).invoke(null, "clipboard") as? IBinder
                ?: return false
            val stub = Class.forName("android.content.IClipboard\$Stub")
            val iClip = stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder) ?: return false
            val clip = ClipData.newPlainText("autotap", text)
            val method = iClip.javaClass.declaredMethods.firstOrNull {
                it.name == "setPrimaryClip" && it.parameterCount == 5
            }
            if (method != null) {
                method.invoke(iClip, clip, "com.android.shell", null, 0, 0)
                return true
            }
            val method4 = iClip.javaClass.declaredMethods.firstOrNull {
                it.name == "setPrimaryClip" && it.parameterCount == 4
            }
            if (method4 != null) {
                method4.invoke(iClip, clip, "com.android.shell", null, 0)
                return true
            }
            val method3 = iClip.javaClass.declaredMethods.firstOrNull {
                it.name == "setPrimaryClip" && it.parameterCount == 3
            }
            if (method3 != null) {
                method3.invoke(iClip, clip, "com.android.shell", 0)
                return true
            }
            false
        }.getOrElse {
            Log.w(TAG, "setSystemClipboardText error: ${it.cause?.message ?: it.message}")
            false
        }
    }

    fun launchComponent(packageName: String, resolvedActivity: String): String {
        val cmd = if (resolvedActivity.isNotBlank()) {
            "am start -n '$packageName/$resolvedActivity'"
        } else if (packageName == "com.android.settings") {
            "am start -a android.settings.SETTINGS"
        } else {
            "monkey -p $packageName -c android.intent.category.LAUNCHER 1"
        }
        val (code, output) = runShell(cmd, 8_000L)
        return if (code == 0 && !output.contains("Error", ignoreCase = true)) {
            ""
        } else {
            output.ifBlank { "exit=$code" }
        }
    }

    private fun injectEvent(ua: UiAutomation, event: InputEvent): Boolean {
        if (runCatching { ua.injectInputEvent(event, true) }.getOrDefault(false)) {
            return true
        }
        return runCatching {
            val method = injectInputEventMethod ?: run {
                val cls = Class.forName("android.hardware.input.InputManagerGlobal")
                inputManagerInstance = cls.getMethod("getInstance").invoke(null)
                cls.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
                    .also { injectInputEventMethod = it }
            }
            method.invoke(inputManagerInstance, event, 0) as Boolean
        }.getOrDefault(false)
    }

    private fun findEditableNode(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > 48) return null
        if (node.isEditable && node.isFocused) return node
        for (i in 0 until node.childCount) {
            val found = findEditableNode(node.getChild(i), depth + 1)
            if (found != null) return found
        }
        return if (depth == 0) findAnyEditableNode(node, 0) else null
    }

    private fun findAnyEditableNode(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > 48) return null
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val found = findAnyEditableNode(node.getChild(i), depth + 1)
            if (found != null) return found
        }
        return null
    }

    private fun runShell(cmd: String, timeoutMs: Long): Pair<Int, String> {
        var process: java.lang.Process? = null
        return try {
            process = ProcessBuilder("sh", "-c", cmd).start()
            val out = ByteArrayOutputStream()
            val err = ByteArrayOutputStream()
            val t1 = Thread { copy(process.inputStream, out) }
            val t2 = Thread { copy(process.errorStream, err) }
            t1.start()
            t2.start()
            val done = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!done) {
                process.destroy()
                return -1 to "timeout (${timeoutMs}ms)"
            }
            t1.join(500)
            t2.join(500)
            val text = listOf(out.toString(Charsets.UTF_8.name()), err.toString(Charsets.UTF_8.name()))
                .filter { it.isNotBlank() }
                .joinToString("\n")
                .trim()
            process.exitValue() to text
        } catch (t: Throwable) {
            process?.destroy()
            -1 to (t.message ?: t.javaClass.simpleName)
        }
    }

    private fun copy(input: InputStream, output: ByteArrayOutputStream) {
        try {
            val buf = ByteArray(4096)
            while (true) {
                val n = input.read(buf)
                if (n == -1) break
                output.write(buf, 0, n)
            }
        } catch (_: Throwable) {
        }
    }

    fun destroy() {
        disconnectUiAutomation()
    }

    companion object {
        private const val TAG = "AutoTapUiEngine"
    }
}
