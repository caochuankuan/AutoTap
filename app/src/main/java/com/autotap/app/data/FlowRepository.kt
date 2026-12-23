package com.autotap.app.data

import android.content.Context
import com.autotap.app.R
import com.autotap.app.model.ExecutionMode
import com.autotap.app.model.FlowStep
import com.autotap.app.model.PopupWatcherConfig
import com.autotap.app.model.StepType
import com.autotap.app.model.TaskFlow
import org.json.JSONArray

class FlowRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("autotap_prefs", Context.MODE_PRIVATE)

    fun loadMode(): ExecutionMode {
        val saved = prefs.getString(KEY_MODE, null)
        return ExecutionMode.entries.firstOrNull { it.name == saved } ?: ExecutionMode.SHIZUKU
    }

    fun saveMode(mode: ExecutionMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
    }

    fun loadWatcherConfig(): PopupWatcherConfig {
        val enabled = prefs.getBoolean(KEY_WATCHER_ENABLED, true)
        val maxTriggers = prefs.getInt(KEY_WATCHER_MAX_TRIGGERS, 3).coerceIn(1, 10)
        val rawTexts = prefs.getString(KEY_WATCHER_TEXTS, null)
        val texts = if (rawTexts == null) {
            PopupWatcherConfig.DEFAULT_DISMISS_TEXTS
        } else {
            rawTexts.split('\n')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
        }
        return PopupWatcherConfig(
            enabled = enabled,
            dismissTexts = texts,
            maxTriggersPerStep = maxTriggers,
        )
    }

    fun saveWatcherConfig(config: PopupWatcherConfig) {
        prefs.edit()
            .putBoolean(KEY_WATCHER_ENABLED, config.enabled)
            .putInt(KEY_WATCHER_MAX_TRIGGERS, config.maxTriggersPerStep.coerceIn(1, 10))
            .putString(
                KEY_WATCHER_TEXTS,
                config.dismissTexts.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n"),
            )
            .apply()
    }

    fun loadFlows(): List<TaskFlow> {
        val raw = prefs.getString(KEY_FLOWS, null) ?: return defaultFlows(context)
        return try {
            val result = FlowCodec.decodeFlowsArray(JSONArray(raw), regenerateIds = false)
            if (result.isEmpty()) defaultFlows(context) else result
        } catch (_: Throwable) {
            defaultFlows(context)
        }
    }

    fun saveFlows(flows: List<TaskFlow>) {
        val arr = FlowCodec.encodeFlowsArray(flows)
        prefs.edit().putString(KEY_FLOWS, arr.toString()).apply()
    }

    companion object {
        private const val KEY_MODE = "execution_mode"
        private const val KEY_FLOWS = "saved_flows"
        private const val KEY_WATCHER_ENABLED = "watcher_enabled"
        private const val KEY_WATCHER_TEXTS = "watcher_texts"
        private const val KEY_WATCHER_MAX_TRIGGERS = "watcher_max_triggers"

        fun defaultFlows(context: Context? = null): List<TaskFlow> = listOf(
            TaskFlow(
                id = "preset-settings-device",
                name = context?.getString(R.string.preset_device_os) ?: "My Device → OS",
                steps = listOf(
                    FlowStep(
                        type = StepType.OPEN_APP,
                        target = "com.android.settings",
                    ),
                    FlowStep(
                        type = StepType.CLICK_TEXT,
                        target = "我的设备",
                        exactMatch = false,
                        timeoutMs = 8000L,
                        maxScrolls = 4,
                    ),
                    FlowStep(
                        type = StepType.CLICK_TEXT,
                        target = "OS版本",
                        exactMatch = false,
                        timeoutMs = 8000L,
                        maxScrolls = 4,
                    ),
                ),
            ),
            TaskFlow(
                id = "preset-settings-wifi",
                name = context?.getString(R.string.preset_settings_wifi) ?: "Settings · WLAN",
                steps = listOf(
                    FlowStep(
                        type = StepType.OPEN_APP,
                        target = "com.android.settings",
                    ),
                    FlowStep(
                        type = StepType.CLICK_TEXT,
                        target = "WLAN",
                        exactMatch = true,
                        timeoutMs = 8000L,
                        maxScrolls = 3,
                    ),
                ),
            ),
        )
    }
}
