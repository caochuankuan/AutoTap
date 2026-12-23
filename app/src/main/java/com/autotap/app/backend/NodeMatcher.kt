package com.autotap.app.backend

import com.autotap.app.model.UiNode
import com.autotap.app.model.UiRect

object NodeMatcher {
    private val boundsRegex = Regex("""\[(-?\d+),(-?\d+)]\[(-?\d+),(-?\d+)]""")

    fun parseBounds(raw: String): UiRect {
        val match = boundsRegex.matchEntire(raw.trim()) ?: return UiRect(0, 0, 0, 0)
        val (l, t, r, b) = match.destructured
        return UiRect(l.toInt(), t.toInt(), r.toInt(), b.toInt())
    }

    fun findBestMatch(
        nodes: List<UiNode>,
        query: String,
        exact: Boolean,
        screenWidth: Int = 0,
        screenHeight: Int = 0,
    ): UiNode? {
        val needle = query.trim()
        if (needle.isEmpty()) return null

        fun matches(candidate: String): Boolean {
            val value = candidate.trim()
            if (value.isEmpty()) return false
            return if (exact) {
                value.equals(needle, ignoreCase = true)
            } else {
                value.contains(needle, ignoreCase = true)
            }
        }

        val valid = nodes.filter { node ->
            node.enabled && node.bounds.isValid && isVisibleOnScreen(node.tapBounds, screenWidth, screenHeight)
        }

        // Prefer exact text match over partial, and clickable rows over passive labels.
        return valid
            .filter { matches(it.text) || matches(it.contentDesc) || matches(it.viewId) }
            .minByOrNull { node ->
                val score = when {
                    node.text.trim().equals(needle, ignoreCase = true) -> 0
                    node.contentDesc.trim().equals(needle, ignoreCase = true) -> 1
                    node.text.trim().contains(needle, ignoreCase = true) -> 2
                    node.contentDesc.trim().contains(needle, ignoreCase = true) -> 3
                    else -> 4
                }
                val clickPenalty = if (node.clickable || node.parentClickableBounds != null) 0 else 10
                val area = node.bounds.width.toLong() * node.bounds.height.toLong()
                val hugePenalty = if (area > 800_000L) 20 else 0
                score + clickPenalty + hugePenalty
            }
    }

    /**
     * Finds a clickable popup/ad dismiss control matching [dismissTexts].
     * Only clickable nodes (or nodes inside a clickable parent) are eligible so static labels are ignored.
     */
    fun findPopupDismissMatch(
        nodes: List<UiNode>,
        dismissTexts: List<String>,
        avoidQuery: String,
        screenWidth: Int = 0,
        screenHeight: Int = 0,
    ): UiNode? {
        val normalizedAvoid = avoidQuery.trim()
        val clickableValid = nodes.filter { node ->
            node.enabled &&
                node.bounds.isValid &&
                (node.clickable || node.parentClickableBounds != null) &&
                isVisibleOnScreen(node.tapBounds, screenWidth, screenHeight)
        }
        if (clickableValid.isEmpty()) return null

        for (raw in dismissTexts) {
            val term = raw.trim()
            if (term.isEmpty()) continue
            if (term.equals(normalizedAvoid, ignoreCase = true)) continue

            val match = findBestMatch(clickableValid, term, exact = true, screenWidth, screenHeight)
            if (match != null) return match
        }
        return null
    }

    fun isVisibleOnScreen(bounds: UiRect, screenWidth: Int, screenHeight: Int): Boolean {
        if (!bounds.isValid) return false
        if (screenWidth <= 0 || screenHeight <= 0) return true
        val overlaps = bounds.right > 0 &&
            bounds.bottom > 0 &&
            bounds.left < screenWidth &&
            bounds.top < screenHeight
        val centerInside = bounds.centerX in 0 until screenWidth &&
            bounds.centerY in 0 until screenHeight
        return overlaps && centerInside
    }

    fun summarizeVisibleTexts(
        nodes: List<UiNode>,
        screenWidth: Int = 0,
        screenHeight: Int = 0,
        limit: Int = 6,
    ): String {
        return nodes
            .filter { it.enabled && isVisibleOnScreen(it.bounds, screenWidth, screenHeight) }
            .map { it.text.ifBlank { it.contentDesc }.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(limit)
            .joinToString(", ")
    }

    fun screenFingerprint(nodes: List<UiNode>): Int {
        var hash = 17
        for (node in nodes) {
            if (node.text.isNotBlank() || node.contentDesc.isNotBlank()) {
                hash = 31 * hash + node.text.hashCode()
                hash = 31 * hash + node.contentDesc.hashCode()
                hash = 31 * hash + node.bounds.top
            }
        }
        return hash
    }
}
