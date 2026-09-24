package org.dreamfinity.dsgl.core.portal.panel

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.TextInputNode
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dom.layout.Size
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.render.RenderCommand
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FloatingPanelTests {
    private val ctx =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    @AfterTest
    fun clearFocusAfterTest() {
        FocusManager.clearFocus()
    }

    @Test
    fun `grabbing the header blurs an input focused inside the panel`() {
        // A header press returns true, and a surface's manual dispatch short-circuits on that
        // (dispatchManualThenDomFallback), so the DOM router never posts the press and the usual
        // FocusManager.updateFocusFromTarget blur never runs. Measured on the inspector before this fix:
        // header press = consumed, edge press = consumed, body press = not consumed.
        val (panel, body) = panelWithFocusableBody()
        val input = TextInputNode(text = "typed", key = "panel-input").applyParent(body)
        FocusManager.requestFocus(input)
        assertTrue(FocusManager.isFocused(input), "seed: the input must hold focus first")

        assertTrue(panel.handleMouseDown(120, 44, MouseButton.LEFT), "a header press is consumed for the drag")

        assertFalse(FocusManager.isFocused(input), "grabbing the header must drop focus held inside the panel")
    }

    @Test
    fun `a body press leaves focus alone, because the dom router still sees it`() {
        val (panel, body) = panelWithFocusableBody()
        val input = TextInputNode(text = "typed", key = "panel-input-2").applyParent(body)
        FocusManager.requestFocus(input)

        panel.handleMouseDown(120, 140, MouseButton.LEFT)

        assertTrue(FocusManager.isFocused(input), "the panel must not blur presses it does not consume")
    }

    @Test
    fun `chrome presses do not blur focus that lives outside the panel`() {
        val (panel, _) = panelWithFocusableBody()
        val outside = TextInputNode(text = "elsewhere", key = "outside-input")
        FocusManager.requestFocus(outside)

        panel.handleMouseDown(120, 44, MouseButton.LEFT)

        assertTrue(FocusManager.isFocused(outside), "one panel's chrome must not blur an editor somewhere else")
    }

    @Test
    fun `the close button blurs an input focused inside the panel`() {
        // Same short-circuit as the header: the close press is consumed, so the DOM blur never runs. Closing also
        // unmounts the body, so without this focus would be left on a node that is no longer in any tree.
        val panelState = FloatingPanelState().apply { updateFromRect(Rect(30, 40, 240, 180)) }
        val panel =
            FloatingPanel(
                ownerId = "close-owner",
                panelState = panelState,
                dragSession = FloatingPanelDragSession(),
            )
        panel.configure(title = "Closable", draggable = true, onClose = {})
        val body = FillNode("close-body")
        panel.setBodyContent(body)
        panel.node().render(ctx, 0, 0, 800, 600)
        val input = TextInputNode(text = "typed", key = "close-input").applyParent(body)
        FocusManager.requestFocus(input)
        val closeRect = panel.closeRect() ?: error("close rect missing")

        assertTrue(panel.handleMouseDown(closeRect.x + 1, closeRect.y + 1, MouseButton.LEFT), "close is consumed")

        assertFalse(FocusManager.isFocused(input), "closing the panel must drop focus held inside it")
    }

    private fun panelWithFocusableBody(): Pair<FloatingPanel, DOMNode> {
        val panelState = FloatingPanelState().apply { updateFromRect(Rect(30, 40, 240, 180)) }
        val panel =
            FloatingPanel(
                ownerId = "focus-owner",
                panelState = panelState,
                dragSession = FloatingPanelDragSession(),
            )
        panel.configure(title = "Focus", draggable = true)
        val body = FillNode("focus-body")
        panel.setBodyContent(body)
        panel.node().render(ctx, 0, 0, 800, 600)
        return panel to body
    }

    @Test
    fun `panel uses native node path and does not expose legacy append commands api`() {
        assertTrue(
            FloatingPanel::class.java.methods
                .none { it.name == "appendCommands" },
        )

        val panelState =
            FloatingPanelState().apply {
                updateFromRect(Rect(30, 40, 240, 180))
            }
        val panel =
            FloatingPanel(
                ownerId = "demo-owner",
                panelState = panelState,
                dragSession = FloatingPanelDragSession(),
            )
        panel.configure(title = "Demo", draggable = true)
        panel.setBodyContent(FillNode("body"))

        val node = panel.node()
        node.render(ctx, 0, 0, 800, 600)
        val commands = ArrayList<RenderCommand>()
        node.appendRenderCommands(ctx, commands)

        assertTrue(commands.isNotEmpty())
        assertTrue(node.children.any { it.styleType == "div" || it.styleType == "button" || it.styleType == "text" })
        assertTrue(node.children.none { it.styleType == "dsgl-system-raw-render-command" })
    }

    @Test
    fun `panel drag keeps persistent drag session and updates panel state`() {
        val panelState =
            FloatingPanelState().apply {
                updateFromRect(Rect(60, 70, 260, 180))
            }
        val dragSession = FloatingPanelDragSession()
        val panel =
            FloatingPanel(
                ownerId = "drag-owner",
                panelState = panelState,
                dragSession = dragSession,
            )
        panel.configure(title = "Drag", draggable = true)

        val header = panel.headerRect() ?: error("header rect missing")
        val startX = header.x + 8
        val startY = header.y + 8
        assertTrue(panel.handleMouseDown(startX, startY, MouseButton.LEFT))
        assertTrue(dragSession.active)
        assertEquals("drag-owner", dragSession.ownerId)

        var lastRect: Rect? = null
        assertTrue(
            panel.handleMouseMove(
                mouseX = startX + 42,
                mouseY = startY + 26,
                viewportWidth = 1200,
                viewportHeight = 800,
            ) { rect ->
                lastRect = rect
            },
        )
        val movedRect = panelState.currentRectOrNull() ?: error("panel rect missing")
        assertNotNull(lastRect)
        assertEquals(lastRect, movedRect)
        assertTrue(movedRect.x > 60)

        assertTrue(
            panel.handleMouseUp(
                mouseX = startX + 42,
                mouseY = startY + 26,
                button = MouseButton.LEFT,
                viewportWidth = 1200,
                viewportHeight = 800,
            ) { rect ->
                lastRect = rect
            },
        )
        assertFalse(dragSession.active)
        assertEquals(null, dragSession.ownerId)
        assertEquals(movedRect, panelState.currentRectOrNull())
    }

    @Test
    fun `panel close button invokes close callback`() {
        val panelState =
            FloatingPanelState().apply {
                updateFromRect(Rect(12, 20, 220, 140))
            }
        val panel =
            FloatingPanel(
                ownerId = Any(),
                panelState = panelState,
                dragSession = FloatingPanelDragSession(),
            )
        var closed = 0
        panel.configure(title = "Closable", draggable = true, onClose = { closed += 1 })
        val closeRect = panel.closeRect() ?: error("close rect missing")

        assertTrue(panel.handleMouseDown(closeRect.x + 1, closeRect.y + 1, MouseButton.LEFT))
        assertEquals(1, closed)
    }

    private class FillNode(
        key: Any?,
    ) : DOMNode(key) {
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
