package org.dreamfinity.dsgl.core.inspector.declarative

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InspectorLayoutSupportTests {
    @Test
    fun `breadcrumbPaths expands a path into root-to-node prefixes`() {
        assertEquals(listOf(""), breadcrumbPaths(""))
        assertEquals(listOf("", "0", "0/2", "0/2/1"), breadcrumbPaths("0/2/1"))
    }

    @Test
    fun `scrollOffsetToReveal scrolls down when the row is below the viewport`() {
        assertEquals(70, scrollOffsetToReveal(rowTop = 150, rowHeight = 20, viewportTop = 0, viewportHeight = 100, currentScrollY = 0, maxScrollY = 200))
    }

    @Test
    fun `scrollOffsetToReveal scrolls up when the row is above the viewport`() {
        assertEquals(30, scrollOffsetToReveal(rowTop = -50, rowHeight = 20, viewportTop = 0, viewportHeight = 100, currentScrollY = 80, maxScrollY = 200))
    }

    @Test
    fun `scrollOffsetToReveal keeps the offset when the row is already visible`() {
        assertEquals(0, scrollOffsetToReveal(rowTop = 10, rowHeight = 20, viewportTop = 0, viewportHeight = 100, currentScrollY = 0, maxScrollY = 200))
    }

    @Test
    fun `scrollOffsetToReveal clamps to maxScrollY`() {
        assertEquals(50, scrollOffsetToReveal(rowTop = 1000, rowHeight = 20, viewportTop = 0, viewportHeight = 100, currentScrollY = 0, maxScrollY = 50))
    }

    @Test
    fun `layout state clamps ratios and fires onChanged only on change`() {
        val state = InspectorLayoutState()
        var changes = 0
        state.onChanged = { changes++ }

        state.treeRatio = 0.6f
        state.treeRatio = 0.95f
        state.treeRatio = 0.05f

        assertEquals(0.2f, state.treeRatio)
        assertEquals(3, changes)
    }

    @Test
    fun `layout state tracks the active splitter drag`() {
        val state = InspectorLayoutState()
        assertFalse(state.dragging)
        state.beginDrag(InspectorSplitter.Tree)
        assertTrue(state.dragging)
        assertEquals(InspectorSplitter.Tree, state.activeSplitter)
        state.endDrag()
        assertFalse(state.dragging)
    }
}
