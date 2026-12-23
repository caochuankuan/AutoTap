package com.autotap.app.backend

import com.autotap.app.model.BackendStatus
import com.autotap.app.model.ExecutionMode
import com.autotap.app.model.SwipeDirection
import com.autotap.app.model.UiNode

interface AutomationBackend {
    val mode: ExecutionMode
    fun screenSize(): Pair<Int, Int>
    suspend fun checkStatus(): BackendStatus
    suspend fun launchApp(target: String): Result<Unit>
    suspend fun dumpNodes(timeoutMs: Long = 12_000L): Result<List<UiNode>>
    suspend fun click(node: UiNode): Result<Unit>
    suspend fun tapPoint(x: Int, y: Int): Result<Unit>
    suspend fun inputText(text: String, clearFirst: Boolean): Result<Unit>
    suspend fun swipe(direction: SwipeDirection, durationMs: Long = 380L): Result<Unit>
    suspend fun scrollForward(): Result<Unit> = swipe(SwipeDirection.UP, 380L)
    suspend fun pressBack(): Result<Unit>
}
