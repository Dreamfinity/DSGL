package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.inspector.InspectorController
import org.dreamfinity.dsgl.core.portal.panel.FloatingPanelState
import org.dreamfinity.dsgl.core.portal.system.SystemPortalEntryId
import org.dreamfinity.dsgl.core.portal.system.SystemPortalHost
import org.dreamfinity.dsgl.core.render.RenderCommand
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A resize keeps the inspector open, so the window can shrink under a panel placed for a larger one. A drag clamps the
 * panel as it goes; between drags nothing did, and a panel placed near the far edge of a fullscreen window ended up
 * wholly outside the smaller one - still open, still taking Escape and picks, and out of reach.
 */
class InspectorPanelViewportClampTests {
    private val appRoot = ContainerNode(stackLayout = false, key = "clamp-app-root")
    private val controller = InspectorController()
    private val host = SystemPortalHost(controller)

    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
        EventBus.run {
            SystemPortalEntryId.entries.forEach { id -> host.debugEntryNode(id)?.clearListenersDeep() }
            appRoot.clearListenersDeep()
        }
    }

    @Test
    fun `a panel left outside a smaller window is pulled back into it`() {
        controller.toggle()
        frame(LARGE_W, LARGE_H)
        val placed = panel().currentRectOrNull() ?: error("seed: the panel is shown")
        panel().updateFromRect(Rect(LARGE_W - placed.width - EDGE, LARGE_H - placed.height - EDGE, placed.width, placed.height))

        frame(SMALL_W, SMALL_H)

        val rect = panel().currentRectOrNull() ?: error("the panel stays shown")
        assertEquals(maxOf(SMALL_W - rect.width - EDGE, EDGE), rect.x, "pulled in from the right")
        assertEquals(maxOf(SMALL_H - rect.height - EDGE, EDGE), rect.y, "and from the bottom")
        assertTrue(host.declarativeInspectorContainsPoint(rect.x + EDGE, rect.y + EDGE), "its header is reachable again")
    }

    @Test
    fun `a panel inside the window stays where it was put`() {
        controller.toggle()
        frame(LARGE_W, LARGE_H)
        val placed = panel().currentRectOrNull() ?: error("seed: the panel is shown")
        val moved = Rect(INSIDE_X, INSIDE_Y, placed.width, placed.height)
        panel().updateFromRect(moved)

        frame(LARGE_W, LARGE_H)

        assertEquals(moved, panel().currentRectOrNull())
    }

    private fun panel(): FloatingPanelState = host.debugEntryState(SystemPortalEntryId.Inspector)?.panelState ?: error("inspector entry missing")

    private fun frame(width: Int, height: Int) {
        host.onInputFrame(width, height)
        host.syncFrame(
            appRoot,
            inspectedLayoutRevision = 1L,
            cursorX = 0,
            cursorY = 0,
            inspectorPointerCaptured = false,
        )
        host.render(ctx, width, height)
        host.paint(ctx)
    }

    private val ctx: UiMeasureContext =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    private companion object {
        const val LARGE_W: Int = 1920
        const val LARGE_H: Int = 1080
        const val SMALL_W: Int = 854
        const val SMALL_H: Int = 480
        const val EDGE: Int = 2
        const val INSIDE_X: Int = 300
        const val INSIDE_Y: Int = 120
    }
}
