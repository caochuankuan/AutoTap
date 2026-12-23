package com.autotap.app.service

import androidx.annotation.Keep
import com.autotap.app.backend.PrivilegedUiEngine
import kotlin.system.exitProcess

@Keep
class ShizukuUiService : IUiAutomationService.Stub() {
    private val engine = PrivilegedUiEngine()

    // Release global UiAutomation slot if this process exits or shuts down.
    init {
        Runtime.getRuntime().addShutdownHook(Thread {
            engine.destroy()
        })
    }

    override fun ping(): String = engine.ping()

    override fun dumpNodesJson(): String = engine.dumpNodesJson()

    override fun tap(x: Int, y: Int): Boolean = engine.tap(x, y)

    override fun swipe(startX: Int, startY: Int, endX: Int, endY: Int, durationMs: Int): Boolean {
        return engine.swipe(startX, startY, endX, endY, durationMs)
    }

    override fun pressBack(): Boolean = engine.pressBack()

    override fun inputText(text: String, clearFirst: Boolean): Boolean {
        return engine.inputText(text, clearFirst)
    }

    override fun launchComponent(packageName: String, resolvedActivity: String): String {
        return engine.launchComponent(packageName, resolvedActivity)
    }

    override fun releaseUi() {
        engine.disconnectUiAutomation()
    }

    override fun destroy() {
        engine.destroy()
        exitProcess(0)
    }
}
