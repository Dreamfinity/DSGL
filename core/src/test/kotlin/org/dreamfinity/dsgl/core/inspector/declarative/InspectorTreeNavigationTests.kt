package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import kotlin.test.Test
import kotlin.test.assertEquals

class InspectorTreeNavigationTests {
    @Test
    fun `visibleTreeRows flattens depth-first respecting expansion`() {
        val root = ContainerNode(stackLayout = false, key = "root")
        val a = ContainerNode(stackLayout = false, key = "a").applyParent(root)
        ContainerNode(stackLayout = false, key = "a0").applyParent(a)
        ContainerNode(stackLayout = false, key = "b").applyParent(root)

        val rootOnly = visibleTreeRows(root, setOf("")).map { it.path }
        assertEquals(listOf("", "0", "1"), rootOnly)

        val expanded = visibleTreeRows(root, setOf("", "0"))
        assertEquals(listOf("", "0", "0/0", "1"), expanded.map { it.path })
        assertEquals(listOf(0, 1, 2, 1), expanded.map { it.depth })
    }

    @Test
    fun `stepSelection moves down and up and clamps to the ends`() {
        val paths = listOf("", "0", "1")
        assertEquals("0", stepSelection(paths, "", 1))
        assertEquals("", stepSelection(paths, "0", -1))
        assertEquals("1", stepSelection(paths, "1", 1))
        assertEquals("", stepSelection(paths, "", -1))
    }

    @Test
    fun `stepSelection selects the first row when nothing is selected`() {
        val paths = listOf("", "0", "1")
        assertEquals("", stepSelection(paths, null, 1))
        assertEquals("", stepSelection(paths, null, -1))
    }

    @Test
    fun `stepSelection keeps current when there are no rows`() {
        assertEquals(null, stepSelection(emptyList(), null, 1))
    }
}
