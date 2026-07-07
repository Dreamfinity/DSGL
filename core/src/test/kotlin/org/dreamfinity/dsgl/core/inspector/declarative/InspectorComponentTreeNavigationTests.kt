package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.hooks.ComponentSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InspectorComponentTreeNavigationTests {
    private val tree =
        listOf(
            snapshot("root", null, 0),
            snapshot("root.A", "root", 1),
            snapshot("root.B", "root", 1),
            snapshot("root.A.C", "root.A", 2),
        )

    @Test
    fun `visibleComponentRows shows only the expanded subtrees`() {
        val rows = visibleComponentRows(tree, expandedPaths = setOf("root"))

        assertEquals(listOf("root", "root.A", "root.B"), rows.map { it.component.path })
        assertTrue(rows.first { it.component.path == "root" }.hasChildren)
        assertTrue(rows.first { it.component.path == "root.A" }.hasChildren)
        assertFalse(rows.first { it.component.path == "root.B" }.hasChildren)
        assertEquals(1, rows.first { it.component.path == "root.A" }.depth)
    }

    @Test
    fun `expanding a component reveals its children`() {
        val rows = visibleComponentRows(tree, expandedPaths = setOf("root", "root.A"))

        assertEquals(listOf("root", "root.A", "root.A.C", "root.B"), rows.map { it.component.path })
    }

    @Test
    fun `collapsing the root hides everything below it`() {
        val rows = visibleComponentRows(tree, expandedPaths = emptySet())

        assertEquals(listOf("root"), rows.map { it.component.path })
    }

    @Test
    fun `an orphan component whose parent is missing still appears`() {
        val orphan = listOf(snapshot("ghost", "missing", 1))

        assertEquals(listOf("ghost"), visibleComponentRows(orphan, emptySet()).map { it.component.path })
    }

    @Test
    fun `ancestorComponentPaths walks the parent chain excluding the path itself`() {
        assertEquals(setOf("root.A", "root"), ancestorComponentPaths(tree, "root.A.C"))
        assertEquals(setOf("root"), ancestorComponentPaths(tree, "root.A"))
        assertEquals(emptySet(), ancestorComponentPaths(tree, "root"))
    }

    private fun snapshot(path: String, parent: String?, depth: Int): ComponentSnapshot =
        ComponentSnapshot(path = path, parentPath = parent, label = path, depth = depth, hooks = emptyList())
}
