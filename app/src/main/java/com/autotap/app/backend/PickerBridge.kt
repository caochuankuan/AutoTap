package com.autotap.app.backend

import com.autotap.app.model.ExecutionMode
import com.autotap.app.model.LogLevel
import com.autotap.app.model.UiNode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

object PickerBridge {
    private val _overlayActive = MutableStateFlow(false)
    val overlayActive: StateFlow<Boolean> = _overlayActive.asStateFlow()

    private val _pickedNode = MutableSharedFlow<UiNode>(extraBufferCapacity = 16)
    val pickedNode: SharedFlow<UiNode> = _pickedNode.asSharedFlow()

    private val _logs = MutableSharedFlow<Pair<LogLevel, String>>(extraBufferCapacity = 16)
    val logs: SharedFlow<Pair<LogLevel, String>> = _logs.asSharedFlow()

    @Volatile
    var activeMode: ExecutionMode = ExecutionMode.SHIZUKU

    fun setOverlayActive(active: Boolean) {
        _overlayActive.value = active
    }

    fun emitPickedNode(node: UiNode) {
        _pickedNode.tryEmit(node)
    }

    fun emitLog(level: LogLevel, message: String) {
        _logs.tryEmit(level to message)
    }
}
