package com.autotap.app.backend

import android.content.Context
import com.autotap.app.R
import com.autotap.app.model.FlowStep
import com.autotap.app.model.LaunchTarget
import com.autotap.app.model.LogLevel
import com.autotap.app.model.PopupWatcherConfig
import com.autotap.app.model.StepType
import com.autotap.app.model.TaskFlow
import com.autotap.app.model.label
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

class FlowRunner(
    private val context: Context,
    private val onLog: (LogLevel, String) -> Unit,
    private val onStepChanged: (Int?) -> Unit,
    private val onStepNotification: ((stepIndex: Int, totalSteps: Int, stepLabel: String) -> Unit)? = null,
    private val watcherConfig: PopupWatcherConfig = PopupWatcherConfig(enabled = false),
) {
    var lastFailureReason: String = ""
        private set

    suspend fun run(flow: TaskFlow, backend: AutomationBackend): Boolean {
        lastFailureReason = ""
        val status = backend.checkStatus()
        if (!status.ready) {
            lastFailureReason = status.detail
            onLog(LogLevel.ERROR, context.getString(R.string.run_not_ready, backend.mode.label(context), status.detail))
            onStepChanged(null)
            return false
        }

        onLog(LogLevel.INFO, context.getString(R.string.run_start, flow.name, backend.mode.label(context)))
        try {
            for ((index, step) in flow.steps.withIndex()) {
                onStepChanged(index)
                onStepNotification?.invoke(index, flow.steps.size, stepNotificationLabel(step))
                val ok = executeStep(index + 1, step, backend)
                if (!ok) {
                    onStepChanged(null)
                    return false
                }
            }
            onLog(LogLevel.SUCCESS, context.getString(R.string.run_done, flow.steps.size))
            onStepChanged(null)
            return true
        } catch (ce: CancellationException) {
            onLog(LogLevel.WARN, context.getString(R.string.run_cancelled))
            onStepChanged(null)
            throw ce
        } catch (t: Throwable) {
            val msg = t.message ?: t.javaClass.simpleName
            lastFailureReason = msg
            onLog(LogLevel.ERROR, context.getString(R.string.run_exception, msg))
            onStepChanged(null)
            return false
        }
    }

    private fun stepNotificationLabel(step: FlowStep): String = when (step.type) {
        StepType.OPEN_APP -> context.getString(R.string.notif_step_open, LaunchTarget.shortDisplay(step.target))
        StepType.CLICK_TEXT -> context.getString(R.string.notif_step_click, step.target)
        StepType.INPUT_TEXT -> context.getString(R.string.notif_step_input, step.target)
        StepType.SWIPE -> context.getString(R.string.notif_step_swipe, step.swipeDirection.label(context))
        StepType.TAP_POINT -> context.getString(R.string.notif_step_tap, step.tapX, step.tapY)
        StepType.WAIT -> context.getString(R.string.notif_step_wait, step.waitMs)
        StepType.BACK -> context.getString(R.string.notif_step_back)
    }

    private suspend fun executeStep(
        stepNumber: Int,
        step: FlowStep,
        backend: AutomationBackend,
    ): Boolean {
        when (step.type) {
            StepType.OPEN_APP -> {
                onLog(LogLevel.INFO, context.getString(R.string.run_open_app, stepNumber, step.target))
                val result = backend.launchApp(step.target)
                if (result.isFailure) {
                    val msg = result.exceptionOrNull()?.message.orEmpty()
                    lastFailureReason = msg
                    onLog(LogLevel.ERROR, "[$stepNumber] $msg")
                    return false
                }
                delay(900L)
                onLog(LogLevel.SUCCESS, context.getString(R.string.run_open_app_ok, stepNumber, step.target))
                return true
            }

            StepType.INPUT_TEXT -> {
                if (step.target.isEmpty()) {
                    val msg = context.getString(R.string.run_input_empty, stepNumber)
                    lastFailureReason = msg
                    onLog(LogLevel.ERROR, msg)
                    return false
                }
                onLog(LogLevel.INFO, context.getString(R.string.run_input, stepNumber, step.target))
                val result = backend.inputText(step.target, step.clearBeforeInput)
                if (result.isFailure) {
                    val msg = result.exceptionOrNull()?.message.orEmpty()
                    lastFailureReason = msg
                    onLog(LogLevel.ERROR, "[$stepNumber] $msg")
                    return false
                }
                onLog(LogLevel.SUCCESS, context.getString(R.string.run_input_ok, stepNumber))
                delay(400L)
                return true
            }

            StepType.SWIPE -> {
                val dur = step.swipeDurationMs.coerceIn(100L, 3000L)
                onLog(
                    LogLevel.INFO,
                    context.getString(R.string.run_swipe, stepNumber, step.swipeDirection.label(context), dur),
                )
                val result = backend.swipe(step.swipeDirection, dur)
                if (result.isFailure) {
                    val msg = result.exceptionOrNull()?.message.orEmpty()
                    lastFailureReason = msg
                    onLog(LogLevel.ERROR, "[$stepNumber] $msg")
                    return false
                }
                delay(500L)
                return true
            }

            StepType.TAP_POINT -> {
                onLog(LogLevel.INFO, context.getString(R.string.run_tap, stepNumber, step.tapX, step.tapY))
                val result = backend.tapPoint(step.tapX, step.tapY)
                if (result.isFailure) {
                    val msg = result.exceptionOrNull()?.message.orEmpty()
                    lastFailureReason = msg
                    onLog(LogLevel.ERROR, "[$stepNumber] $msg")
                    return false
                }
                delay(600L)
                return true
            }

            StepType.WAIT -> {
                val ms = step.waitMs.coerceIn(100L, 60_000L)
                onLog(LogLevel.INFO, context.getString(R.string.run_wait, stepNumber, ms))
                delay(ms)
                return true
            }

            StepType.BACK -> {
                onLog(LogLevel.INFO, context.getString(R.string.run_back, stepNumber))
                val result = backend.pressBack()
                if (result.isFailure) {
                    val msg = result.exceptionOrNull()?.message.orEmpty()
                    lastFailureReason = msg
                    onLog(LogLevel.ERROR, "[$stepNumber] $msg")
                    return false
                }
                delay(500L)
                return true
            }

            StepType.CLICK_TEXT -> {
                val query = step.target.trim()
                if (query.isEmpty()) {
                    val msg = context.getString(R.string.run_click_empty, stepNumber)
                    lastFailureReason = msg
                    onLog(LogLevel.ERROR, msg)
                    return false
                }
                val optTag = if (step.optional) context.getString(R.string.run_click_optional_tag) else ""
                val matchLabel = context.getString(
                    if (step.exactMatch) R.string.summary_match_exact else R.string.summary_match_contains
                )
                onLog(
                    LogLevel.INFO,
                    context.getString(R.string.run_click_start, stepNumber, matchLabel, optTag, query),
                )
                return findAndClick(stepNumber, query, step, backend)
            }
        }
    }

    private suspend fun findAndClick(
        stepNumber: Int,
        query: String,
        step: FlowStep,
        backend: AutomationBackend,
    ): Boolean {
        val (screenW, screenH) = backend.screenSize()
        val deadline = System.currentTimeMillis() + step.timeoutMs.coerceIn(1500L, 30_000L)
        var scrollsDone = 0
        var previousFingerprint: Int? = null
        var lastDumpError = ""
        var lastVisibleSummary = ""
        var watcherTriggers = 0

        while (System.currentTimeMillis() < deadline) {
            val remainingMs = (deadline - System.currentTimeMillis()).coerceAtLeast(1L)
            val dumpResult = withTimeoutOrNull(remainingMs) {
                backend.dumpNodes(timeoutMs = remainingMs)
            } ?: Result.failure(IllegalStateException(context.getString(R.string.run_dump_timeout)))

            if (dumpResult.isFailure) {
                lastDumpError = dumpResult.exceptionOrNull()?.message.orEmpty()
                val sleepMs = (deadline - System.currentTimeMillis()).coerceIn(0L, 450L)
                if (sleepMs > 0L) delay(sleepMs)
                continue
            }

            val nodes = dumpResult.getOrDefault(emptyList())
            lastVisibleSummary = NodeMatcher.summarizeVisibleTexts(nodes, screenW, screenH, limit = 6)

            val match = NodeMatcher.findBestMatch(nodes, query, step.exactMatch, screenW, screenH)
            if (match != null) {
                val tap = match.tapBounds
                onLog(
                    LogLevel.INFO,
                    context.getString(R.string.run_click_found, stepNumber, match.displayLabel, tap.centerX, tap.centerY),
                )
                val clickRes = backend.click(match)
                if (clickRes.isFailure) {
                    val msg = clickRes.exceptionOrNull()?.message.orEmpty()
                    lastFailureReason = msg
                    onLog(LogLevel.ERROR, "[$stepNumber] $msg")
                    return false
                }
                onLog(LogLevel.SUCCESS, context.getString(R.string.run_click_ok, stepNumber, match.displayLabel))
                delay(700L)
                return true
            }

            if (
                watcherConfig.enabled &&
                watcherConfig.dismissTexts.isNotEmpty() &&
                watcherTriggers < watcherConfig.maxTriggersPerStep
            ) {
                val popup = NodeMatcher.findPopupDismissMatch(
                    nodes = nodes,
                    dismissTexts = watcherConfig.dismissTexts,
                    avoidQuery = query,
                    screenWidth = screenW,
                    screenHeight = screenH,
                )
                if (popup != null) {
                    watcherTriggers++
                    val tap = popup.tapBounds
                    onLog(
                        LogLevel.WARN,
                        context.getString(
                            R.string.run_watcher_hit,
                            stepNumber,
                            popup.displayLabel,
                            watcherTriggers,
                            watcherConfig.maxTriggersPerStep,
                            tap.centerX,
                            tap.centerY,
                        ),
                    )
                    val dismissRes = backend.click(popup)
                    if (dismissRes.isSuccess) {
                        // Reset scroll fingerprint so the page revealed behind the popup can still be scanned.
                        previousFingerprint = null
                        delay(650L)
                        continue
                    } else {
                        onLog(
                            LogLevel.WARN,
                            context.getString(
                                R.string.run_watcher_fail,
                                stepNumber,
                                dismissRes.exceptionOrNull()?.message.orEmpty(),
                            ),
                        )
                    }
                }
            }

            val currentFingerprint = NodeMatcher.screenFingerprint(nodes)
            if (scrollsDone < step.maxScrolls && previousFingerprint != currentFingerprint) {
                previousFingerprint = currentFingerprint
                scrollsDone++
                onLog(
                    LogLevel.INFO,
                    context.getString(R.string.run_scroll, stepNumber, scrollsDone, step.maxScrolls),
                )
                backend.scrollForward()
                delay(650L)
            } else {
                if (previousFingerprint == currentFingerprint && scrollsDone > 0) {
                    onLog(LogLevel.WARN, context.getString(R.string.run_bottom_reached, stepNumber))
                }
                val sleepMs = (deadline - System.currentTimeMillis()).coerceIn(0L, 450L)
                if (sleepMs > 0L) delay(sleepMs)
            }
        }

        if (step.optional) {
            onLog(LogLevel.WARN, context.getString(R.string.run_optional_skipped, stepNumber, query))
            return true
        }

        val details = buildString {
            if (lastDumpError.isNotBlank()) {
                append(context.getString(R.string.run_timeout_dump_err, lastDumpError))
            }
            if (lastVisibleSummary.isNotBlank()) {
                append(context.getString(R.string.run_timeout_visible_nodes, lastVisibleSummary))
            }
        }
        lastFailureReason = context.getString(R.string.run_fail_short_timeout, query)
        onLog(LogLevel.ERROR, context.getString(R.string.run_timeout, stepNumber, query, details))
        return false
    }
}
