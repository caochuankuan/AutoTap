package com.autotap.app.backend

import com.autotap.app.model.UiNode
import com.autotap.app.model.UiRect
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader

object UiDumpParser {
    private data class StackFrame(
        val clickable: Boolean,
        val bounds: UiRect,
    )

    fun parse(xml: String): List<UiNode> {
        val startIdx = xml.indexOf("<hierarchy")
        val endIdx = xml.lastIndexOf("</hierarchy>")
        if (startIdx == -1 || endIdx == -1) return emptyList()
        val cleanXml = xml.substring(startIdx, endIdx + "</hierarchy>".length)

        val nodes = mutableListOf<UiNode>()
        val stack = ArrayDeque<StackFrame>()

        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        val parser = factory.newPullParser()
        parser.setInput(StringReader(cleanXml))

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> if (parser.name == "node") {
                    val text = parser.getAttributeValue(null, "text").orEmpty()
                    val desc = parser.getAttributeValue(null, "content-desc").orEmpty()
                    val viewId = parser.getAttributeValue(null, "resource-id").orEmpty()
                    val className = parser.getAttributeValue(null, "class").orEmpty()
                    val bounds = NodeMatcher.parseBounds(parser.getAttributeValue(null, "bounds").orEmpty())
                    val clickable = parser.getAttributeValue(null, "clickable") == "true"
                    val enabled = parser.getAttributeValue(null, "enabled") != "false"

                    val parentClickableBounds = stack.lastOrNull { it.clickable && it.bounds.isValid }?.bounds
                    nodes.add(
                        UiNode(
                            text = text,
                            contentDesc = desc,
                            viewId = viewId,
                            className = className,
                            bounds = bounds,
                            clickable = clickable,
                            enabled = enabled,
                            parentClickableBounds = parentClickableBounds,
                        )
                    )
                    stack.addLast(StackFrame(clickable = clickable, bounds = bounds))
                }

                XmlPullParser.END_TAG -> if (parser.name == "node" && stack.isNotEmpty()) {
                    stack.removeLast()
                }
            }
            eventType = parser.next()
        }
        return nodes
    }
}
