package org.dreamfinity.dsgl.core.portal.panel

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dom.layout.Size
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.render.RenderCommand
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FloatingPanelHeaderSlotTests {
    private val ctx =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    @Test
    fun `custom header spans the header rect`() {
        val (panel, header) = newPanelWithCustomHeader()

        panel.node().render(ctx, 0, 0, 800, 600)

        val headerRect = panel.headerRect() ?: error("header rect missing")
        assertEquals(headerRect, header.bounds)
    }

    @Test
    fun `press on empty header space starts a window drag`() {
        val dragSession = FloatingPanelDragSession()
        val (panel, _) = newPanelWithCustomHeader(dragSession)
        panel.node().render(ctx, 0, 0, 800, 600)
        val headerRect = panel.headerRect() ?: error("header rect missing")

        val started = panel.handleMouseDown(headerRect.x + 4, headerRect.y + 4, MouseButton.LEFT)

        assertTrue(started)
        assertTrue(dragSession.active)
    }

    @Test
    fun `press on an interactive header child does not start a drag`() {
        val dragSession = FloatingPanelDragSession()
        val (panel, header) = newPanelWithCustomHeader(dragSession)
        panel.node().render(ctx, 0, 0, 800, 600)
        val child = header.interactiveChild.bounds

        val started =
            panel.handleMouseDown(
                child.x + child.width / 2,
                child.y + child.height / 2,
                MouseButton.LEFT,
            )

        assertFalse(started)
        assertFalse(dragSession.active)
    }

    private fun newPanelWithCustomHeader(dragSession: FloatingPanelDragSession = FloatingPanelDragSession()): Pair<FloatingPanel, TestHeaderNode> {
        val panelState = FloatingPanelState().apply { updateFromRect(Rect(40, 40, 260, 180)) }
        val panel =
            FloatingPanel(
                ownerId = "header-owner",
                panelState = panelState,
                dragSession = dragSession,
            )
        panel.configure(title = "ignored", draggable = true)
        val header = TestHeaderNode()
        panel.setHeaderContent(header)
        return panel to header
    }

    private class TestHeaderNode : DOMNode("test-header-root") {
        val interactiveChild: DOMNode = InteractiveChild()

        init {
            interactiveChild.applyParent(this)
        }

        override fun measure(ctx: UiMeasureContext): Size = Size(bounds.width.coerceAtLeast(0), bounds.height.coerceAtLeast(0))

        override fun render(
            ctx: UiMeasureContext,
            x: Int,
            y: Int,
            width: Int,
            height: Int,
        ) {
            bounds = Rect(x, y, width, height)
            val childWidth = 30
            interactiveChild.render(ctx, x + width - childWidth, y, childWidth, height)
        }
    }

    private class InteractiveChild : DOMNode("test-header-button") {
        init {
            onMouseClick = {}
        }

        override fun measure(ctx: UiMeasureContext): Size = Size(bounds.width.coerceAtLeast(0), bounds.height.coerceAtLeast(0))

        override fun render(
            ctx: UiMeasureContext,
            x: Int,
            y: Int,
            width: Int,
            height: Int,
        ) {
            bounds = Rect(x, y, width, height)
        }
    }
}
