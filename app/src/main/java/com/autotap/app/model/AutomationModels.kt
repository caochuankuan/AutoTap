package com.autotap.app.model

import java.util.UUID

enum class ExecutionMode {
    ACCESSIBILITY,
    SHIZUKU,
    ROOT,
}

enum class StepType {
    OPEN_APP,
    CLICK_TEXT,
    INPUT_TEXT,
    SWIPE,
    TAP_POINT,
    WAIT,
    BACK,
}

enum class SwipeDirection {
    UP,
    DOWN,
    LEFT,
    RIGHT,
}

data class UiRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val isValid: Boolean get() = width > 0 && height > 0
}

data class UiNode(
    val text: String = "",
    val contentDesc: String = "",
    val viewId: String = "",
    val className: String = "",
    val bounds: UiRect,
    val clickable: Boolean = false,
    val enabled: Boolean = true,
    val indexPath: String = "",
    val parentClickableBounds: UiRect? = null,
) {
    val displayLabel: String
        get() = when {
            text.isNotBlank() -> text
            contentDesc.isNotBlank() -> contentDesc
            else -> viewId.substringAfterLast('/')
        }

    val tapBounds: UiRect
        get() = if (clickable || parentClickableBounds == null) bounds else parentClickableBounds
}

data class FlowStep(
    val id: String = UUID.randomUUID().toString(),
    val type: StepType,
    val target: String = "",
    val exactMatch: Boolean = false,
    val optional: Boolean = false,
    val timeoutMs: Long = 8000L,
    val maxScrolls: Int = 5,
    val waitMs: Long = 800L,
    val clearBeforeInput: Boolean = false,
    val swipeDirection: SwipeDirection = SwipeDirection.UP,
    val swipeDurationMs: Long = 380L,
    val tapX: Int = 0,
    val tapY: Int = 0,
)

data class PopupWatcherConfig(
    val enabled: Boolean = true,
    val dismissTexts: List<String> = DEFAULT_DISMISS_TEXTS,
    val maxTriggersPerStep: Int = 3,
) {
    companion object {
        val DEFAULT_DISMISS_TEXTS = listOf(
            "跳过",
            "我知道了",
            "暂不更新",
            "以后再说",
            "下次再说",
            "不再提示",
        )
    }
}

data class TaskFlow(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val steps: List<FlowStep>,
)

data class BackendStatus(
    val ready: Boolean,
    val detail: String,
    val canRequestSetup: Boolean = false,
    val setupActionLabel: String = "",
)

enum class LogLevel { INFO, SUCCESS, WARN, ERROR }

data class LogEntry(
    val time: String,
    val level: LogLevel,
    val message: String,
)

data class InstalledApp(
    val label: String,
    val packageName: String,
)

data class AppActivityInfo(
    val name: String,
    val label: String = "",
    val exported: Boolean = false,
    val permission: String = "",
) {
    val shortName: String
        get() = name.substringAfterLast('.')
}

data class LaunchTarget(
    val packageName: String,
    val activityName: String = "",
) {
    val hasActivity: Boolean get() = activityName.isNotBlank()

    val resolvedActivity: String
        get() = when {
            activityName.isBlank() -> ""
            activityName.startsWith('.') -> packageName + activityName
            !activityName.contains('.') -> "$packageName.$activityName"
            else -> activityName
        }

    val componentString: String
        get() = if (hasActivity) "$packageName/$resolvedActivity" else packageName

    companion object {
        private val pkgRegex = Regex("""^[a-zA-Z0-9._]+$""")
        private val activityRegex = Regex("""^[a-zA-Z0-9._$]+$""")

        fun parse(raw: String): LaunchTarget? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val slash = trimmed.indexOf('/')
            if (slash == -1) {
                if (!pkgRegex.matches(trimmed)) return null
                return LaunchTarget(packageName = trimmed)
            }
            if (trimmed.indexOf('/', slash + 1) != -1) return null
            val pkg = trimmed.substring(0, slash).trim()
            val act = trimmed.substring(slash + 1).trim()
            if (!pkgRegex.matches(pkg) || act.isEmpty() || !activityRegex.matches(act)) return null
            return LaunchTarget(packageName = pkg, activityName = act)
        }

        fun shortDisplay(raw: String): String {
            val parsed = parse(raw) ?: return raw.trim().substringAfterLast('.')
            return if (parsed.hasActivity) {
                parsed.resolvedActivity.substringAfterLast('.')
            } else {
                parsed.packageName.substringAfterLast('.')
            }
        }
    }
}
