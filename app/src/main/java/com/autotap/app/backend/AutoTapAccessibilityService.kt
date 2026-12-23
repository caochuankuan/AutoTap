package com.autotap.app.backend

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.autotap.app.model.UiNode
import com.autotap.app.model.UiRect
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class AutoTapAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Active polling happens when a task runs.
    }

    override fun onInterrupt() {
        // No persistent speech/feedback resources to clean up.
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    fun dumpUiNodes(): List<UiNode> {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        try {
            val activeRoot = rootInActiveWindow
            if (activeRoot != null) roots.add(activeRoot)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                for (window in windows) {
                    val root = window.root ?: continue
                    if (root != activeRoot) {
                        roots.add(root)
                    }
                }
            }
        } catch (_: Throwable) {
            return emptyList()
        }

        val collected = mutableListOf<UiNode>()
        val rectBuffer = Rect()
        for (root in roots) {
            traverse(root, null, collected, rectBuffer, 0)
        }
        return collected
    }

    fun inputTextToFocused(text: String, clearFirst: Boolean): Boolean {
        var target: AccessibilityNodeInfo? = null
        for (attempt in 0..3) {
            target = findEditableNode(rootInActiveWindow, 0)
                ?: windows.firstNotNullOfOrNull { findEditableNode(it.root, 0) }
            if (target != null) break
            if (attempt < 3) android.os.SystemClock.sleep(80L)
        }
        if (target == null) return false
        val newText = if (clearFirst) {
            text
        } else {
            val existing = target.text?.toString().orEmpty()
            // Ignore hint text when appending.
            if (target.isShowingHintText) text else existing + text
        }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
        }
        if (target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            return true
        }
        val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("autotap", text))
        return target.performAction(AccessibilityNodeInfo.ACTION_PASTE)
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

    private fun traverse(
        node: AccessibilityNodeInfo?,
        parentClickableBounds: UiRect?,
        out: MutableList<UiNode>,
        rectBuffer: Rect,
        depth: Int,
    ) {
        if (node == null || depth > 48) return
        node.getBoundsInScreen(rectBuffer)
        val bounds = UiRect(rectBuffer.left, rectBuffer.top, rectBuffer.right, rectBuffer.bottom)
        val clickable = node.isClickable
        val nextParentClickable = if (clickable && bounds.isValid) bounds else parentClickableBounds

        out.add(
            UiNode(
                text = node.text?.toString().orEmpty(),
                contentDesc = node.contentDescription?.toString().orEmpty(),
                viewId = node.viewIdResourceName.orEmpty(),
                className = node.className?.toString().orEmpty(),
                bounds = bounds,
                clickable = clickable,
                enabled = node.isEnabled,
                parentClickableBounds = parentClickableBounds,
            )
        )

        for (i in 0 until node.childCount) {
            val child = try {
                node.getChild(i)
            } catch (_: Throwable) {
                null
            }
            traverse(child, nextParentClickable, out, rectBuffer, depth + 1)
        }
    }

    fun clickByNodeAction(target: UiNode): Boolean {
        val roots = buildList {
            rootInActiveWindow?.let { add(it) }
            windows.forEach { w -> w.root?.let { if (it !in this) add(it) } }
        }
        for (root in roots) {
            if (findAndClick(root, target, Rect(), 0)) return true
        }
        return false
    }

    private fun findAndClick(
        node: AccessibilityNodeInfo?,
        target: UiNode,
        rectBuffer: Rect,
        depth: Int,
    ): Boolean {
        if (node == null || depth > 48) return false
        node.getBoundsInScreen(rectBuffer)
        val sameBounds = rectBuffer.left == target.bounds.left &&
            rectBuffer.top == target.bounds.top &&
            rectBuffer.right == target.bounds.right &&
            rectBuffer.bottom == target.bounds.bottom
        val sameText = node.text?.toString().orEmpty() == target.text &&
            node.contentDescription?.toString().orEmpty() == target.contentDesc

        if (sameBounds && sameText) {
            var current: AccessibilityNodeInfo? = node
            var hops = 0
            while (current != null && hops < 6) {
                if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
                current = current.parent
                hops++
            }
        }

        for (i in 0 until node.childCount) {
            if (findAndClick(node.getChild(i), target, rectBuffer, depth + 1)) return true
        }
        return false
    }

    suspend fun dispatchTap(x: Float, y: Float): Boolean = suspendCancellableCoroutine { cont ->
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val accepted = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(false)
                }
            },
            null,
        )
        if (!accepted && cont.isActive) {
            cont.resume(false)
        }
    }

    suspend fun dispatchSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 380L,
    ): Boolean = suspendCancellableCoroutine { cont ->
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val accepted = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(false)
                }
            },
            null,
        )
        if (!accepted && cont.isActive) {
            cont.resume(false)
        }
    }

    fun pressBackAction(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    companion object {
        @Volatile
        var instance: AutoTapAccessibilityService? = null
            private set
    }
}
