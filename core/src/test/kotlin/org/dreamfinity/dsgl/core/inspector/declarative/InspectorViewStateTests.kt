package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.hooks.ComponentInstanceId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InspectorViewStateTests {
    @Test
    fun `setting selectedPath fires onChanged only when the value changes`() {
        val state = InspectorViewState()
        var changes = 0
        state.onChanged = { changes++ }

        state.selectedPath = "0"
        state.selectedPath = "0"
        state.selectedPath = "1"

        assertEquals(2, changes)
        assertEquals("1", state.selectedPath)
    }

    @Test
    fun `toggleExpanded adds and removes a path and fires onChanged`() {
        val state = InspectorViewState()
        var changes = 0
        state.onChanged = { changes++ }

        assertTrue(state.expandedPaths.contains(""))
        state.toggleExpanded("0")
        assertTrue(state.expandedPaths.contains("0"))
        state.toggleExpanded("0")
        assertFalse(state.expandedPaths.contains("0"))
        assertEquals(2, changes)
    }

    @Test
    fun `toggleComponentExpanded flips a path and defaults to the root expanded`() {
        val state = InspectorViewState()

        assertTrue(state.componentExpandedPaths.contains("root"))
        state.toggleComponentExpanded("root.A")
        assertTrue(state.componentExpandedPaths.contains("root.A"))
        state.toggleComponentExpanded("root.A")
        assertFalse(state.componentExpandedPaths.contains("root.A"))
    }

    @Test
    fun `selectComponent stores the path and the live component id`() {
        val state = InspectorViewState()
        val id = ComponentInstanceId.root(Any()).child("A", explicitKey = null, positionalIndex = 0)

        state.selectComponent("root.A", id)

        assertEquals("root.A", state.selectedComponentPath)
        assertEquals(id, state.selectedComponentId)
    }

    @Test
    fun `changing the active tab clears a stale hovered path`() {
        val state = InspectorViewState()
        state.hoveredPath = "0"

        state.activeTab = InspectorTab.Components

        assertNull(state.hoveredPath)
    }
}
