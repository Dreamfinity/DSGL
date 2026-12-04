package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.TextInputNode
import org.dreamfinity.dsgl.core.dom.elements.ToggleNode
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.inspector.InspectorController
import org.dreamfinity.dsgl.core.portal.system.SystemPortalEntryId
import org.dreamfinity.dsgl.core.portal.system.SystemPortalHost
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.StyleEngine
import org.dreamfinity.dsgl.core.style.StyleProperty
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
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
    private lateinit var controller: InspectorController

    @BeforeTest
    fun setUp() {
        // Focus and overrides are process-global; another suite can leave either behind.
        FocusManager.clearFocus()
        appRoot = ContainerNode(stackLayout = false, key = "app-root")
        val target = ContainerNode(stackLayout = false, key = "edit-target").applyParent(appRoot)
        ContainerNode(stackLayout = false, key = "edit-target-child").applyParent(target)
        appInput = TextInputNode(text = "app", key = "app-input").applyParent(appRoot)
        DomTree(appRoot).render(ctx, VIEWPORT_W, VIEWPORT_H)

        controller = InspectorController()
        host = SystemPortalHost(controller)
        controller.toggle()
        viewState().selectedPath = TARGET_PATH
        frame()
    }

    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
        StyleEngine.clearAllInspectorOverrides()
        // EventBus never frees a node on its own, and the colour picker's value field cancels any Escape posted without
        // a target - which other suites post. Every node these tests built has to be unregistered.
        EventBus.run {
            SystemPortalEntryId.entries.forEach { id -> host.debugEntryNode(id)?.clearListenersDeep() }
            appRoot.clearListenersDeep()
        }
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
    fun `escape with nothing focused is left to the surfaces below`() {
        // An open modal or menu below must still close on it; the screen host hides the inspector only when nobody
        // claims the Escape.
        StyleEngine.setInspectorOverrideLiteral("edit-target", StyleProperty.MARGIN, "7px").getOrThrow()
        assertNull(FocusManager.focusedNode(), "seed: nothing focused")

        assertFalse(host.handleKeyDown(KeyCodes.ESCAPE, NO_CHAR), "the System portal lets the Escape through")
        frame()

        assertTrue(controller.active)
        assertNotNull(StyleEngine.inspectorOverrideFor("edit-target", StyleProperty.MARGIN), "and no edit is touched")
    }

    @Test
    fun `escape with pick armed cancels the pick first`() {
        viewState().pickActive = true
        viewState().hoveredPath = TARGET_PATH

        assertTrue(host.handleKeyDown(KeyCodes.ESCAPE, NO_CHAR))
        frame()

        assertFalse(viewState().pickActive, "the pick is cancelled")
        assertNull(viewState().hoveredPath, "and its hover highlight cleared")
        assertTrue(controller.active, "while the inspector stays open")
    }

    @Test
    fun `escape in an inspector field cancels the edit, and the next one is left to the host`() {
        FocusManager.requestFocus(field("margin-top"))

        assertTrue(host.handleKeyDown(KeyCodes.ESCAPE, NO_CHAR), "the field takes the first Escape")
        frame()
        assertNull(FocusManager.focusedNode(), "and is left")
        assertTrue(controller.active, "without closing the inspector")

        assertFalse(host.handleKeyDown(KeyCodes.ESCAPE, NO_CHAR), "the next Escape goes on down")
        assertTrue(controller.active)
    }

    @Test
    fun `escape closes the inspector's colour picker before anything else`() {
        controller.installColorPickerPortalService(host.systemInspectorColorPickerService())
        val target = findNode(appRoot, "edit-target") ?: error("edit target missing")
        controller.openColorPicker(target, StyleProperty.BACKGROUND_COLOR, Rect(10, 10, 10, 10))
        frame()
        frame()
        assertTrue(controller.isColorPickerOpen(), "seed: the picker is open")

        assertTrue(host.handleKeyDown(KeyCodes.ESCAPE, NO_CHAR), "the picker takes the Escape")

        assertFalse(controller.isColorPickerOpen(), "and closes")
        assertTrue(controller.active, "leaving the inspector open")
    }

    @Test
    fun `escape leaves the colour picker open while a field is focused`() {
        // The focused field gets its Escape - to cancel its own edit - before the picker may close on one.
        controller.installColorPickerPortalService(host.systemInspectorColorPickerService())
        val target = findNode(appRoot, "edit-target") ?: error("edit target missing")
        controller.openColorPicker(target, StyleProperty.BACKGROUND_COLOR, Rect(10, 10, 10, 10))
        frame()
        frame()
        FocusManager.requestFocus(field("margin-top"))

        host.handleKeyDown(KeyCodes.ESCAPE, NO_CHAR)

        assertTrue(controller.isColorPickerOpen(), "the picker stays open")
    }

    @Test
    fun `a splitter drag the inspector was hidden in is not resumed when it reopens`() {
        val splitter = inspectorNode("dsgl-inspector-splitter-h")
        val x = splitter.bounds.x + splitter.bounds.width / 2
        val y = splitter.bounds.y + splitter.bounds.height / 2
        assertTrue(host.handleMouseDown(x, y, MouseButton.LEFT), "seed: the splitter drag began")

        controller.deactivate()
        frame()
        controller.toggle()
        frame()

        assertFalse(host.handleMouseMove(VIEWPORT_W - 2, VIEWPORT_H - 2), "a move far from the panel is not captured")
    }

    @Test
    fun `escape with a focused control that is not a text field is left to that control`() {
        // Text fields already skip the inspector's key handling; a focused toggle does not, and must still get its
        // Escape rather than have it close the inspector.
        val toggle = ToggleNode(key = "app-toggle").applyParent(appRoot)
        FocusManager.requestFocus(toggle)

        assertFalse(host.handleKeyDown(KeyCodes.ESCAPE, NO_CHAR))
        assertTrue(controller.active)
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

    private fun inspectorNode(key: String): DOMNode =
        findNode(host.debugEntryNode(SystemPortalEntryId.Inspector) ?: error("inspector entry missing"), key)
            ?: error("inspector node $key missing")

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
