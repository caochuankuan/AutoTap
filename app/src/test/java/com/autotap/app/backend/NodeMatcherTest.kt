package com.autotap.app.backend

import com.autotap.app.model.UiNode
import com.autotap.app.model.UiRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NodeMatcherTest {
    @Test
    fun parseBoundsParsesValidAndInvalidStrings() {
        assertEquals(UiRect(10, 20, 300, 400), NodeMatcher.parseBounds("[10,20][300,400]"))
        assertEquals(UiRect(0, 0, 0, 0), NodeMatcher.parseBounds("invalid"))
    }

    @Test
    fun findBestMatchPrefersExactAndClickableNodes() {
        val nodes = listOf(
            UiNode(
                text = "我的设备信息",
                bounds = UiRect(0, 100, 400, 180),
                clickable = false,
            ),
            UiNode(
                text = "我的设备",
                bounds = UiRect(0, 200, 400, 280),
                clickable = false,
                parentClickableBounds = UiRect(0, 190, 1080, 290),
            ),
        )
        val match = NodeMatcher.findBestMatch(nodes, "我的设备", exact = false)
        assertNotNull(match)
        assertEquals("我的设备", match?.text)
        assertEquals(UiRect(0, 190, 1080, 290), match?.tapBounds)
    }

    @Test
    fun findBestMatchRespectsExactFlagAndContentDesc() {
        val nodes = listOf(
            UiNode(
                text = "WLAN 开关",
                bounds = UiRect(0, 100, 400, 180),
                clickable = true,
            ),
            UiNode(
                contentDesc = "返回",
                bounds = UiRect(10, 10, 90, 90),
                clickable = true,
            ),
        )
        assertNull(NodeMatcher.findBestMatch(nodes, "WLAN", exact = true))
        val back = NodeMatcher.findBestMatch(nodes, "返回", exact = true)
        assertEquals("返回", back?.contentDesc)
    }

    @Test
    fun findPopupDismissMatchUsesExactMatchAndAvoidsCurrentTarget() {
        val nodes = listOf(
            UiNode(
                text = "跳过广告 3s",
                bounds = UiRect(800, 80, 1040, 160),
                clickable = true,
            ),
            UiNode(
                text = "关闭",
                bounds = UiRect(500, 1500, 620, 1580),
                clickable = true,
            ),
            UiNode(
                text = "取消",
                bounds = UiRect(200, 1500, 320, 1580),
                clickable = true,
            ),
        )
        // Partial "跳过广告 3s" shouldn't falsely match exact "跳过", so it picks exact "关闭".
        val popup = NodeMatcher.findPopupDismissMatch(nodes, listOf("跳过", "关闭", "取消"), avoidQuery = "确认")
        assertEquals("关闭", popup?.text)

        // If current step itself is targeting "关闭", watcher must not consume it.
        val avoided = NodeMatcher.findPopupDismissMatch(nodes, listOf("关闭", "取消"), avoidQuery = "关闭")
        assertEquals("取消", avoided?.text)
    }
    @Test
    fun findBestMatchFiltersOutOffscreenNodes() {
        val nodes = listOf(
            UiNode(
                text = "目标项",
                bounds = UiRect(0, 2600, 1000, 2750),
                clickable = true,
            ),
            UiNode(
                text = "目标项",
                bounds = UiRect(0, 500, 1000, 620),
                clickable = true,
            ),
        )
        val match = NodeMatcher.findBestMatch(nodes, "目标项", exact = true, screenWidth = 1080, screenHeight = 2400)
        assertNotNull(match)
        assertEquals(500, match?.bounds?.top)

        val onlyOffscreen = listOf(nodes[0])
        assertNull(NodeMatcher.findBestMatch(onlyOffscreen, "目标项", exact = true, screenWidth = 1080, screenHeight = 2400))
    }

    @Test
    fun findPopupDismissMatchIgnoresStaticNonClickableLabels() {
        val nodes = listOf(
            UiNode(
                text = "跳过",
                bounds = UiRect(100, 200, 300, 280),
                clickable = false,
            ),
            UiNode(
                text = "我知道了",
                bounds = UiRect(400, 1200, 680, 1300),
                clickable = false,
                parentClickableBounds = UiRect(360, 1180, 720, 1320),
            ),
        )
        val popup = NodeMatcher.findPopupDismissMatch(
            nodes = nodes,
            dismissTexts = listOf("跳过", "我知道了"),
            avoidQuery = "确定",
            screenWidth = 1080,
            screenHeight = 2400,
        )
        assertNotNull(popup)
        assertEquals("我知道了", popup?.text)
    }

    @Test
    fun summarizeVisibleTextsReturnsUniqueOnscreenLabels() {
        val nodes = listOf(
            UiNode(text = "WLAN", bounds = UiRect(0, 100, 300, 180)),
            UiNode(text = "WLAN", bounds = UiRect(0, 100, 300, 180)),
            UiNode(text = "Offscreen", bounds = UiRect(0, 3000, 300, 3100)),
            UiNode(contentDesc = "Back", bounds = UiRect(10, 50, 100, 120)),
        )
        assertEquals("WLAN, Back", NodeMatcher.summarizeVisibleTexts(nodes, 1080, 2400))
    }
}
