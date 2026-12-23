package com.autotap.app.backend

import com.autotap.app.model.UiNode
import com.autotap.app.model.UiRect
import org.json.JSONArray

object PrivilegedNodeCodec {
    fun decode(json: String): List<UiNode> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        val out = ArrayList<UiNode>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val bounds = UiRect(
                left = obj.optInt("l"),
                top = obj.optInt("top"),
                right = obj.optInt("r"),
                bottom = obj.optInt("b"),
            )
            val parentBounds = if (obj.has("pl")) {
                UiRect(
                    left = obj.optInt("pl"),
                    top = obj.optInt("pt"),
                    right = obj.optInt("pr"),
                    bottom = obj.optInt("pb"),
                )
            } else {
                null
            }
            out.add(
                UiNode(
                    text = obj.optString("t"),
                    contentDesc = obj.optString("d"),
                    viewId = obj.optString("id"),
                    className = obj.optString("c"),
                    bounds = bounds,
                    clickable = obj.optBoolean("cl", false),
                    enabled = obj.optBoolean("en", true),
                    parentClickableBounds = parentBounds,
                ),
            )
        }
        return out
    }
}
