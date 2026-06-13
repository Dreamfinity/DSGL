package org.dreamfinity.dsgl.core.inspector.declarative

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
}
