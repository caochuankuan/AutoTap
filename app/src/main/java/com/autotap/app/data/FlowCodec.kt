package com.autotap.app.data

import com.autotap.app.model.FlowStep
import com.autotap.app.model.PopupWatcherConfig
import com.autotap.app.model.StepType
import com.autotap.app.model.SwipeDirection
import com.autotap.app.model.TaskFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class FlowExportBundle(
    val version: Int = FlowCodec.FORMAT_VERSION,
    val flows: List<TaskFlow>,
    val watcher: PopupWatcherConfig? = null,
)

object FlowCodec {
    const val FORMAT_VERSION = 1

    fun encode(
        flows: List<TaskFlow>,
        watcher: PopupWatcherConfig? = null,
    ): String {
        val root = JSONObject().apply {
            put("app", "AutoTap")
            put("version", FORMAT_VERSION)
            put("flows", encodeFlowsArray(flows))
            if (watcher != null) {
                put(
                    "watcher",
                    JSONObject().apply {
                        put("enabled", watcher.enabled)
                        put("maxTriggersPerStep", watcher.maxTriggersPerStep.coerceIn(1, 10))
                        put(
                            "dismissTexts",
                            JSONArray().apply {
                                watcher.dismissTexts
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() }
                                    .distinct()
                                    .forEach { put(it) }
                            },
                        )
                    },
                )
            }
        }
        return root.toString(2)
    }

    fun encodeFlowsArray(flows: List<TaskFlow>): JSONArray {
        return JSONArray().apply {
            for (flow in flows) {
                put(
                    JSONObject().apply {
                        put("id", flow.id)
                        put("name", flow.name)
                        put(
                            "steps",
                            JSONArray().apply {
                                for (step in flow.steps) {
                                    put(
                                        JSONObject().apply {
                                            put("id", step.id)
                                            put("type", step.type.name)
                                            put("target", step.target)
                                            put("exactMatch", step.exactMatch)
                                            put("optional", step.optional)
                                            put("timeoutMs", step.timeoutMs)
                                            put("maxScrolls", step.maxScrolls)
                                            put("waitMs", step.waitMs)
                                            put("clearBeforeInput", step.clearBeforeInput)
                                            put("swipeDirection", step.swipeDirection.name)
                                            put("swipeDurationMs", step.swipeDurationMs)
                                            put("tapX", step.tapX)
                                            put("tapY", step.tapY)
                                        },
                                    )
                                }
                            },
                        )
                    },
                )
            }
        }
    }

    fun decodeFlowsArray(arr: JSONArray, regenerateIds: Boolean): List<TaskFlow> {
        val result = mutableListOf<TaskFlow>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val flow = decodeFlowObject(obj, regenerateIds) ?: continue
            result.add(flow)
        }
        return result
    }

    /**
     * Parses an imported JSON bundle and regenerates IDs so imported flows
     * never collide with existing local flows.
     */
    fun decodeImport(raw: String): Result<FlowExportBundle> = runCatching {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "Empty import payload" }

        if (trimmed.startsWith('[')) {
            val flows = decodeFlowsArray(JSONArray(trimmed), regenerateIds = true)
            require(flows.isNotEmpty()) { "No valid flows found" }
            return@runCatching FlowExportBundle(flows = flows)
        }

        val obj = JSONObject(trimmed)
        val version = obj.optInt("version", FORMAT_VERSION)
        require(version in 1..FORMAT_VERSION) { "Unsupported config version: v$version" }

        val flows = when {
            obj.has("flows") -> {
                val arr = obj.getJSONArray("flows")
                decodeFlowsArray(arr, regenerateIds = true)
            }
            obj.has("steps") -> {
                listOfNotNull(decodeFlowObject(obj, regenerateIds = true))
            }
            else -> emptyList()
        }
        require(flows.isNotEmpty()) { "No valid flows or steps in JSON" }

        val watcher = if (obj.has("watcher") && !obj.isNull("watcher")) {
            decodeWatcher(obj.getJSONObject("watcher"))
        } else {
            null
        }
        FlowExportBundle(version = version, flows = flows, watcher = watcher)
    }

    private fun decodeFlowObject(obj: JSONObject, regenerateIds: Boolean): TaskFlow? {
        val stepsArr = obj.optJSONArray("steps") ?: return null
        val steps = mutableListOf<FlowStep>()
        for (j in 0 until stepsArr.length()) {
            val s = stepsArr.optJSONObject(j) ?: continue
            val type = StepType.entries.firstOrNull { it.name == s.optString("type") }
                ?: error("Unknown step type: ${s.optString("type")}")
            val stepId = if (regenerateIds) {
                UUID.randomUUID().toString()
            } else {
                s.optString("id").ifBlank { UUID.randomUUID().toString() }
            }
            val swipeDir = SwipeDirection.entries.firstOrNull {
                it.name == s.optString("swipeDirection")
            } ?: SwipeDirection.UP
            steps.add(
                FlowStep(
                    id = stepId,
                    type = type,
                    target = s.optString("target"),
                    exactMatch = s.optBoolean("exactMatch", false),
                    optional = s.optBoolean("optional", false),
                    timeoutMs = s.optLong("timeoutMs", 8000L).coerceIn(1500L, 30_000L),
                    maxScrolls = s.optInt("maxScrolls", 5).coerceIn(0, 20),
                    waitMs = s.optLong("waitMs", 800L).coerceIn(100L, 60_000L),
                    clearBeforeInput = s.optBoolean("clearBeforeInput", false),
                    swipeDirection = swipeDir,
                    swipeDurationMs = s.optLong("swipeDurationMs", 380L).coerceIn(100L, 3000L),
                    tapX = s.optInt("tapX", 0).coerceAtLeast(0),
                    tapY = s.optInt("tapY", 0).coerceAtLeast(0),
                ),
            )
        }
        val flowId = if (regenerateIds) {
            UUID.randomUUID().toString()
        } else {
            obj.optString("id").ifBlank { UUID.randomUUID().toString() }
        }
        return TaskFlow(
            id = flowId,
            name = obj.optString("name", "Untitled Flow").trim().ifBlank { "Untitled Flow" },
            steps = steps,
        )
    }

    private fun decodeWatcher(obj: JSONObject): PopupWatcherConfig {
        val textsArr = obj.optJSONArray("dismissTexts")
        val texts = if (textsArr == null) {
            PopupWatcherConfig.DEFAULT_DISMISS_TEXTS
        } else {
            buildList {
                for (i in 0 until textsArr.length()) {
                    val value = textsArr.optString(i).trim()
                    if (value.isNotEmpty() && value !in this) add(value)
                }
            }
        }
        return PopupWatcherConfig(
            enabled = obj.optBoolean("enabled", true),
            dismissTexts = texts,
            maxTriggersPerStep = obj.optInt("maxTriggersPerStep", 3).coerceIn(1, 10),
        )
    }
}
