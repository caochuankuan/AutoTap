package com.autotap.app.data

import com.autotap.app.model.FlowStep
import com.autotap.app.model.PopupWatcherConfig
import com.autotap.app.model.StepType
import com.autotap.app.model.TaskFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlowCodecTest {
    @Test
    fun encodeAndDecodeSingleFlowWithoutWatcher() {
        val flow = TaskFlow(
            id = "flow-1",
            name = "打开设置",
            steps = listOf(
                FlowStep(id = "step-1", type = StepType.OPEN_APP, target = "com.android.settings"),
                FlowStep(id = "step-2", type = StepType.CLICK_TEXT, target = "WLAN", exactMatch = true, optional = true),
            ),
        )
        val json = FlowCodec.encode(flows = listOf(flow), watcher = null)
        val parsed = FlowCodec.decodeImport(json).getOrThrow()

        assertEquals(1, parsed.flows.size)
        assertNull(parsed.watcher)
        assertNotEquals("flow-1", parsed.flows[0].id)
        assertNotEquals("step-1", parsed.flows[0].steps[0].id)
        assertEquals("打开设置", parsed.flows[0].name)
        assertEquals(true, parsed.flows[0].steps[1].exactMatch)
        assertEquals(true, parsed.flows[0].steps[1].optional)
    }

    @Test
    fun encodeAndDecodeBundleWithWatcher() {
        val watcher = PopupWatcherConfig(
            enabled = false,
            dismissTexts = listOf("跳过", "以后再说"),
            maxTriggersPerStep = 5,
        )
        val json = FlowCodec.encode(
            flows = listOf(
                TaskFlow(name = "流程A", steps = listOf(FlowStep(type = StepType.WAIT, waitMs = 1200L))),
                TaskFlow(name = "流程B", steps = listOf(FlowStep(type = StepType.BACK))),
            ),
            watcher = watcher,
        )
        val parsed = FlowCodec.decodeImport(json).getOrThrow()

        assertEquals(2, parsed.flows.size)
        assertNotNull(parsed.watcher)
        assertEquals(false, parsed.watcher?.enabled)
        assertEquals(5, parsed.watcher?.maxTriggersPerStep)
        assertEquals(listOf("跳过", "以后再说"), parsed.watcher?.dismissTexts)
    }

    @Test
    fun decodeRejectsMalformedOrUnknownStepType() {
        assertTrue(FlowCodec.decodeImport("").isFailure)
        assertTrue(FlowCodec.decodeImport("{not json").isFailure)
        val unknownType = """{"version":1,"flows":[{"name":"bad","steps":[{"type":"MAGIC"}]}]}"""
        assertTrue(FlowCodec.decodeImport(unknownType).isFailure)
    }
    @Test
    fun encodeAndDecodeNewStepTypes() {
        val flow = TaskFlow(
            name = "Extended",
            steps = listOf(
                FlowStep(type = StepType.INPUT_TEXT, target = "hello", clearBeforeInput = true),
                FlowStep(
                    type = StepType.SWIPE,
                    swipeDirection = com.autotap.app.model.SwipeDirection.LEFT,
                    swipeDurationMs = 450L,
                ),
                FlowStep(type = StepType.TAP_POINT, tapX = 540, tapY = 1200),
            ),
        )
        val json = FlowCodec.encode(listOf(flow))
        val parsed = FlowCodec.decodeImport(json).getOrThrow()
        val steps = parsed.flows[0].steps
        assertEquals(StepType.INPUT_TEXT, steps[0].type)
        assertEquals("hello", steps[0].target)
        assertEquals(true, steps[0].clearBeforeInput)
        assertEquals(StepType.SWIPE, steps[1].type)
        assertEquals(com.autotap.app.model.SwipeDirection.LEFT, steps[1].swipeDirection)
        assertEquals(450L, steps[1].swipeDurationMs)
        assertEquals(StepType.TAP_POINT, steps[2].type)
        assertEquals(540, steps[2].tapX)
        assertEquals(1200, steps[2].tapY)
    }
}
