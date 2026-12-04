package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.layout.Rect
import kotlin.test.Test
import kotlin.test.assertEquals

class InspectorPanelRestoreTests {
    @Test
    fun `an expanded frame keeps the current rect`() {
        val current = Rect(10, 20, 680, 460)
        val resolved =
            resolveInspectorPanelRect(
                current = current,
                minimized = false,
                wasMinimized = false,
                expandedHeight = 460,
                collapsedHeight = COLLAPSED,
            )
        assertEquals(current, resolved)
    }

    @Test
    fun `minimizing collapses the height but keeps position and width`() {
        val resolved =
            resolveInspectorPanelRect(
                current = Rect(10, 20, 680, 460),
                minimized = true,
                wasMinimized = false,
                expandedHeight = 460,
                collapsedHeight = COLLAPSED,
            )
        assertEquals(Rect(10, 20, 680, COLLAPSED), resolved)
    }

    @Test
    fun `staying minimized keeps the collapsed height`() {
        val resolved =
            resolveInspectorPanelRect(
                current = Rect(10, 20, 680, COLLAPSED),
                minimized = true,
                wasMinimized = true,
                expandedHeight = 460,
                collapsedHeight = COLLAPSED,
            )
        assertEquals(Rect(10, 20, 680, COLLAPSED), resolved)
    }

    @Test
    fun `restoring from minimized brings back the remembered expanded height`() {
        val resolved =
            resolveInspectorPanelRect(
                current = Rect(10, 20, 680, COLLAPSED),
                minimized = false,
                wasMinimized = true,
                expandedHeight = 460,
                collapsedHeight = COLLAPSED,
            )
        assertEquals(Rect(10, 20, 680, 460), resolved)
    }

    private companion object {
        private const val COLLAPSED: Int = 64
    }
}
