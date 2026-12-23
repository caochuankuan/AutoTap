package com.autotap.app.model

import android.content.Context
import com.autotap.app.R

fun ExecutionMode.label(context: Context): String = when (this) {
    ExecutionMode.ACCESSIBILITY -> context.getString(R.string.mode_accessibility)
    ExecutionMode.SHIZUKU -> context.getString(R.string.mode_shizuku)
    ExecutionMode.ROOT -> context.getString(R.string.mode_root)
}

fun StepType.label(context: Context): String = when (this) {
    StepType.OPEN_APP -> context.getString(R.string.step_open_app)
    StepType.CLICK_TEXT -> context.getString(R.string.step_click_text)
    StepType.INPUT_TEXT -> context.getString(R.string.step_input_text)
    StepType.SWIPE -> context.getString(R.string.step_swipe)
    StepType.TAP_POINT -> context.getString(R.string.step_tap_point)
    StepType.WAIT -> context.getString(R.string.step_wait)
    StepType.BACK -> context.getString(R.string.step_back)
}

fun StepType.shortLabel(context: Context): String = when (this) {
    StepType.OPEN_APP -> context.getString(R.string.step_open_app_short)
    StepType.CLICK_TEXT -> context.getString(R.string.step_click_text_short)
    StepType.INPUT_TEXT -> context.getString(R.string.step_input_text_short)
    StepType.SWIPE -> context.getString(R.string.step_swipe_short)
    StepType.TAP_POINT -> context.getString(R.string.step_tap_point_short)
    StepType.WAIT -> context.getString(R.string.step_wait_short)
    StepType.BACK -> context.getString(R.string.step_back_short)
}

fun SwipeDirection.label(context: Context): String = when (this) {
    SwipeDirection.UP -> context.getString(R.string.swipe_up)
    SwipeDirection.DOWN -> context.getString(R.string.swipe_down)
    SwipeDirection.LEFT -> context.getString(R.string.swipe_left)
    SwipeDirection.RIGHT -> context.getString(R.string.swipe_right)
}

fun FlowStep.summary(context: Context): String = when (type) {
    StepType.OPEN_APP -> target.ifBlank { context.getString(R.string.summary_open_app_empty) }
    StepType.CLICK_TEXT -> buildString {
        val matchText = context.getString(
            if (exactMatch) R.string.summary_match_exact else R.string.summary_match_contains
        )
        append(context.getString(R.string.summary_click_text, matchText, target, maxScrolls))
        if (optional) append(context.getString(R.string.summary_optional_suffix))
    }
    StepType.INPUT_TEXT -> buildString {
        if (target.isBlank()) {
            append(context.getString(R.string.summary_input_empty))
        } else {
            append(context.getString(R.string.summary_input_text, target))
        }
        if (clearBeforeInput) append(context.getString(R.string.summary_input_clear))
    }
    StepType.SWIPE -> context.getString(
        R.string.summary_swipe,
        swipeDirection.label(context),
        swipeDurationMs,
    )
    StepType.TAP_POINT -> context.getString(R.string.summary_tap_point, tapX, tapY)
    StepType.WAIT -> context.getString(R.string.summary_wait, waitMs)
    StepType.BACK -> context.getString(R.string.summary_back)
}
