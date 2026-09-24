package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.TextInputNode
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.inspector.InspectorController
import org.dreamfinity.dsgl.core.portal.system.SystemPortalEntryId
import org.dreamfinity.dsgl.core.portal.system.SystemPortalHost
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.StyleEngine
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A focused text input owns the keyboard; the inspector's tree shortcuts yield to it.
 *
 * The inspector is on the System portal's manual dispatch path, which runs before the DOM router hands a key to the
 * focused node. Without the yield, Up/Down moved the tree selection instead of reaching a field being edited - and
 * because the box-model fields are keyed by side rather than by element, focus stayed on the "same" field, now bound
 * to a different element, which the next keystroke then edited. Left/Right/Enter reached both the tree and the field.
 *
 * Driven through the real `SystemPortalHost`, in the order `DsglScreenHost` uses, rather than calling the entry
 * directly: the bug lives in dispatch order, so a test that skips dispatch cannot see it.
 */
class InspectorKeyboardRoutingTests {
    private lateinit var appRoot: ContainerNode
    private lateinit var appInput: TextInputNode
    private lateinit var host: SystemPortalHost

    @BeforeTest
    fun setUp() {
        // Focus and overrides are process-global; another suite can leave either behind.
        FocusManager.clearFocus()
        appRoot = ContainerNode(stackLayout = false, key = "app-root")
        val target = ContainerNode(stackLayout = false, key = "edit-target").applyParent(appRoot)
        ContainerNode(stackLayout = false, key = "edit-target-child").applyParent(target)
        appInput = TextInputNode(text = "app", key = "app-input").applyParent(appRoot)
        DomTree(appRoot).render(ctx, VIEWPORT_W, VIEWPORT_H)

        val controller = InspectorController()
        host = SystemPortalHost(controller)
        controller.toggle()
        viewState().selectedPath = TARGET_PATH
        frame()
    }

    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
        StyleEngine.clearAllInspectorOverrides()
    }

    @Test
    fun `up in a focused box-model field neither moves the selection nor takes the field's focus`() {
        FocusManager.requestFocus(field("margin-top"))

        host.handleKeyDown(KeyCodes.UP, NO_CHAR)
        frame()

        assertEquals(TARGET_PATH, viewState().selectedPath, "the element being edited must stay selected")
        assertEquals("margin-top", FocusManager.focusedNode()?.key, "and the field must keep focus")
    }

    @Test
    fun `right in a focused field does not expand the selected row`() {
        FocusManager.requestFocus(field("margin-top"))
        val before = viewState().expandedPaths

        host.handleKeyDown(KeyCodes.RIGHT, NO_CHAR)

        assertEquals(before, viewState().expandedPaths, "Right belongs to the caret while a field is focused")
    }

    @Test
    fun `enter in a focused field does not toggle the selected row`() {
        FocusManager.requestFocus(field("margin-top"))
        val before = viewState().expandedPaths

        host.handleKeyDown(KeyCodes.ENTER, '\n')

        assertEquals(before, viewState().expandedPaths, "Enter belongs to the field while it is focused")
    }

    @Test
    fun `with nothing focused the arrow keys still drive the tree`() {
        // The yield must not become "the tree never gets keys".
        assertNull(FocusManager.focusedNode(), "seed: nothing focused")

        assertTrue(host.handleKeyDown(KeyCodes.UP, NO_CHAR), "the tree consumes Up when no field is focused")
        assertEquals(ROOT_PATH, viewState().selectedPath, "and Up moves the selection to the row above")
    }

    @Test
    fun `an application text field keeps up while the inspector is open`() {
        // The yield is global on purpose: the System portal is asked before the application surfaces, so a guard
        // scoped to the inspector's own tree would still take Up/Down from an application field.
        FocusManager.requestFocus(appInput)

        assertFalse(host.handleKeyDown(KeyCodes.UP, NO_CHAR), "the System portal must let the key through")
        assertEquals(TARGET_PATH, viewState().selectedPath, "and the inspector selection must not move")
    }

    @Test
    fun `a pick while a field is being edited blurs that field first`() {
        // The pick press is consumed by the manual half, so no MOUSEDOWN reaches the DOM and nothing else would
        // blur the field - it would stay focused on the "same" side key while the selection moved underneath it.
        FocusManager.requestFocus(field("margin-top"))
        viewState().pickActive = true

        assertTrue(host.handleMouseDown(OUTSIDE_X, OUTSIDE_Y, MouseButton.LEFT), "a pick outside the panel is consumed")

        assertNull(FocusManager.focusedNode(), "the field being edited must lose focus before the pick selects")
    }

    private fun viewState(): InspectorViewState = host.debugInspectorViewState()

    private fun frame() {
        host.onInputFrame(VIEWPORT_W, VIEWPORT_H)
        host.syncFrame(
            appRoot,
            inspectedLayoutRevision = 1L,
            cursorX = 0,
            cursorY = 0,
            inspectorPointerCaptured = false,
        )
        host.render(ctx, VIEWPORT_W, VIEWPORT_H)
        host.paint(ctx)
    }

    private fun field(key: String): DOMNode {
        val inspector = host.debugEntryNode(SystemPortalEntryId.Inspector) ?: error("inspector entry missing")
        return findNode(inspector, key) ?: error("inspector field $key missing")
    }

    private fun findNode(node: DOMNode, key: String): DOMNode? {
        if (node.key == key) return node
        return node.children.firstNotNullOfOrNull { findNode(it, key) }
    }

    private val ctx: UiMeasureContext =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    private companion object {
        const val VIEWPORT_W: Int = 800
        const val VIEWPORT_H: Int = 600
        const val ROOT_PATH: String = ""
        const val TARGET_PATH: String = "0"
        const val OUTSIDE_X: Int = 790
        const val OUTSIDE_Y: Int = 590
        const val NO_CHAR: Char = '\u0000'
    }
}
