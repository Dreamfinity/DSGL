package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.layout.Rect
import kotlin.test.Test
import kotlin.test.assertEquals

class InspectorPanelMinWidthTests {
    @Test
    fun `tab bar content width is the buttons span, not the stretched bar width`() {
        val bar = ContainerNode(key = "bar").apply { bounds = Rect(x = 10, y = 0, width = 500, height = 30) }
        ContainerNode(key = "a").apply { bounds = Rect(x = 10, y = 0, width = 60, height = 30) }.applyParent(bar)
        ContainerNode(key = "b").apply { bounds = Rect(x = 74, y = 0, width = 76, height = 30) }.applyParent(bar)

        assertEquals(140, inspectorTabBarContentWidth(bar))
    }

    @Test
    fun `tab bar content width falls back to the bar width when there are no children`() {
        val bar = ContainerNode(key = "bar").apply { bounds = Rect(x = 0, y = 0, width = 120, height = 30) }

        assertEquals(120, inspectorTabBarContentWidth(bar))
    }

    @Test
    fun `falls back to the floor before the tab bar is measured`() {
        assertEquals(360, inspectorMinWidthFor(tabBarWidth = 0, leftInset = 8, floor = 360))
    }

    @Test
    fun `uses the tab bar width plus symmetric inset when it exceeds the floor`() {
        assertEquals(464, inspectorMinWidthFor(tabBarWidth = 440, leftInset = 12, floor = 360))
    }

    @Test
    fun `keeps the floor when the content is narrower than it`() {
        assertEquals(360, inspectorMinWidthFor(tabBarWidth = 200, leftInset = 6, floor = 360))
    }

    @Test
    fun `treats a negative inset as zero`() {
        assertEquals(500, inspectorMinWidthFor(tabBarWidth = 500, leftInset = -10, floor = 360))
    }
}
