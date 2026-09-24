package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.SingleLineInputNode
import org.dreamfinity.dsgl.core.dom.elements.TextInputNode
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.Events
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.event.ValueChangedEvent
import org.dreamfinity.dsgl.core.inspector.InspectorController
import org.dreamfinity.dsgl.core.portal.system.SystemPortalEntryId
import org.dreamfinity.dsgl.core.portal.system.SystemPortalHost
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.StyleEngine
import org.dreamfinity.dsgl.core.style.StyleExpression
import org.dreamfinity.dsgl.core.style.StyleProperty
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Escape cancels a box-model edit; Enter and click-away keep it.
 *
 * Driven through the real `SystemPortalHost`, so each key takes the same route it does in the game: the inspector
 * entry's manual handler first, then the DOM router, whose own Escape rule does the blur after the field has restored
 * itself. The element starts with no inspector override, so "restored" has to mean the override is *gone* - writing
 * the old `0` back would look identical on screen and still pin an override the element never had.
 */
class InspectorEditCancelTests {
    private lateinit var appRoot: ContainerNode
    private lateinit var target: ContainerNode
    private lateinit var controller: InspectorController
    private lateinit var host: SystemPortalHost

    @BeforeTest
    fun setUp() {
        FocusManager.clearFocus()
        StyleEngine.clearAllInspectorOverrides()
        appRoot = ContainerNode(stackLayout = false, key = "app-root")
        target = ContainerNode(stackLayout = false, key = "edit-target").applyParent(appRoot)
        DomTree(appRoot).render(ctx, VIEWPORT_W, VIEWPORT_H)

        controller = InspectorController()
        host = SystemPortalHost(controller)
        controller.toggle()
        host.debugInspectorViewState().selectedPath = TARGET_PATH
        frame()
    }

    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
        StyleEngine.clearAllInspectorOverrides()
    }

    @Test
    fun `escape undoes the edit, removes the override it created, and leaves the field`() {
        editMarginTop()
        type('4')
        assertEquals("4px", marginTop(), "seed: the keystroke applied live")
        val changes = countChanges(field())

        press(KeyCodes.ESCAPE)

        assertNull(StyleEngine.inspectorOverrideFor(target, StyleProperty.MARGIN), "the override must be removed")
        assertEquals("0", field().text, "the field shows the value from before the edit")
        assertNull(FocusManager.focusedNode(), "and Escape still leaves the field")
        assertEquals(0, changes.count, "the blur after a revert must not commit the discarded text")
    }

    @Test
    fun `enter keeps the value and the focus, so a following escape changes nothing`() {
        editMarginTop()
        type('4')

        press(KeyCodes.ENTER, '\n')

        assertEquals("4px", marginTop(), "Enter commits the typed value")
        assertEquals(FIELD, FocusManager.focusedNode()?.key, "and the field keeps focus")

        press(KeyCodes.ESCAPE)

        assertEquals("4px", marginTop(), "Escape after a commit has nothing left to cancel")
        assertNull(FocusManager.focusedNode(), "it only leaves the field")
    }

    @Test
    fun `an emptied field reverts when it is committed`() {
        editMarginTop()
        type('4')
        press(KeyCodes.BACKSPACE)
        assertEquals("", field().text, "seed: the field is empty")

        press(KeyCodes.ENTER, '\n')

        assertNull(StyleEngine.inspectorOverrideFor(target, StyleProperty.MARGIN), "an empty commit is a cancel")
        assertEquals("0", field().text)
    }

    @Test
    fun `clicking away keeps the typed value`() {
        editMarginTop()
        type('4')

        FocusManager.clearFocus()

        assertEquals("4px", marginTop(), "a click-away commits, exactly like Enter")
    }

    @Test
    fun `clicking away back at the starting text leaves no override behind`() {
        editMarginTop()
        type('4')
        press(KeyCodes.BACKSPACE)
        type('0')

        FocusManager.clearFocus()

        assertNull(StyleEngine.inspectorOverrideFor(target, StyleProperty.MARGIN), "no identical override stays pinned")
    }

    @Test
    fun `escape during a second edit returns to the first edit's committed value`() {
        editMarginTop()
        type('4')
        press(KeyCodes.ENTER, '\n')
        type('1')
        assertEquals("41px", marginTop(), "seed: the second edit applied live")

        press(KeyCodes.ESCAPE)

        assertEquals("4px", marginTop(), "the first edit was committed and stays")
        assertEquals("4", field().text)
    }

    @Test
    fun `a pick while editing commits the edit instead of leaving it open`() {
        editMarginTop()
        type('4')
        host.debugInspectorViewState().pickActive = true

        assertTrue(host.handleMouseDown(OUTSIDE_X, OUTSIDE_Y, MouseButton.LEFT), "seed: the pick is consumed")
        frame()
        press(KeyCodes.ESCAPE)

        assertEquals("4px", marginTop(), "the pick committed the edit, so a later Escape has nothing to undo")
    }

    @Test
    fun `a resize mid-edit clears the edit for good`() {
        // A window resize re-runs initGui, which deactivates the inspector and clears every override - in that order,
        // before the next frame, and without clearing focus. Nothing may write the abandoned edit back afterwards:
        // not the blur that follows, and not a later Escape.
        editMarginTop()
        type('4')
        press(KeyCodes.ENTER, '\n') // committed, so the next edit's snapshot is this 4px override
        type('1')
        // Back at the edit's starting text: a commit now would *restore* the 4px snapshot, which is exactly the write
        // that must not happen after the bulk clear. (A commit that merely re-wrote the last value would be skipped
        // as a duplicate, and would hide a missing abandon.)
        press(KeyCodes.BACKSPACE)

        controller.toggle()
        StyleEngine.clearAllInspectorOverrides()
        frame()
        controller.toggle()
        frame()

        assertNull(StyleEngine.inspectorOverrideFor(target, StyleProperty.MARGIN), "the cleared edit stays cleared")
        assertNull(FocusManager.focusedNode(), "closing the inspector leaves the field")

        FocusManager.requestFocus(field())
        press(KeyCodes.ESCAPE)

        assertNull(
            StyleEngine.inspectorOverrideFor(target, StyleProperty.MARGIN),
            "Escape must not bring back the override the bulk clear removed",
        )
    }

    @Test
    fun `after closing and reopening the inspector, a new edit starts from what the field shows`() {
        // F12 keeps overrides, so the abandoned 4px stays. The next edit must measure "back to the start" against
        // that 4, not against the 0 the field showed before the abandoned edit - or typing 0 and pressing Enter
        // would count as returning to the start, and be thrown away.
        editMarginTop()
        type('4')
        closeAndReopenInspector()

        editMarginTop()
        press(KeyCodes.BACKSPACE)
        type('0')
        press(KeyCodes.ENTER, '\n')

        assertEquals("0px", marginTop(), "the value typed and committed must stick")
        assertEquals("0", field().text)
    }

    @Test
    fun `after closing and reopening the inspector, escape restores what the field showed`() {
        editMarginTop()
        type('4')
        closeAndReopenInspector()

        editMarginTop()
        type('1')
        press(KeyCodes.ESCAPE)

        assertEquals("4px", marginTop(), "the override from before this edit comes back")
        assertEquals("4", field().text, "and so does the text that went with it")
    }

    @Test
    fun `a press on the splitter commits the edit instead of leaving it open`() {
        // The splitter press is consumed before the DOM sees it, like the pick. Left open, the edit would be reverted
        // by the next Escape even though a press elsewhere is meant to keep it.
        editMarginTop()
        type('4')
        val splitter = findNode(inspectorNode(), SPLITTER) ?: error("splitter missing")
        val x = splitter.bounds.x + splitter.bounds.width / 2
        val y = splitter.bounds.y + splitter.bounds.height / 2

        assertTrue(host.handleMouseDown(x, y, MouseButton.LEFT), "seed: the splitter takes the press")
        host.handleMouseUp(x, y, MouseButton.LEFT)
        frame()
        press(KeyCodes.ESCAPE)

        assertEquals("4px", marginTop(), "the splitter press committed the edit, so Escape has nothing to undo")
    }

    @Test
    fun `an edit whose field lost focus without a blur is dropped, not cancelled later`() {
        // The unscoped retainFocus re-finds focus by key in whatever tree it is handed and reassigns it directly,
        // posting no BLUR - so the field's own focus-loss handler never closes the session. (Two-argument form, so
        // this test does not also re-point the fallback focus root that later suites read.)
        editMarginTop()
        type('4')
        val elsewhere = ContainerNode(stackLayout = false, key = "elsewhere-root")
        TextInputNode(text = "x", key = FIELD).applyParent(elsewhere)
        FocusManager.retainFocus(elsewhere, updateRootReference = false)
        frame()

        FocusManager.requestFocus(field())
        press(KeyCodes.ESCAPE)

        assertEquals("4px", marginTop(), "a new focus on the field must not cancel the orphaned edit")
    }

    /** F12 twice: unlike a resize, this keeps every override. */
    private fun closeAndReopenInspector() {
        controller.toggle()
        frame()
        controller.toggle()
        frame()
    }

    private fun editMarginTop() {
        FocusManager.requestFocus(field())
        // Caret state persists per key across tests, so start every edit from a known position.
        press(KeyCodes.END)
    }

    private fun type(char: Char) {
        host.handleKeyDown(0, char)
        frame()
    }

    private fun press(keyCode: Int, char: Char = NO_CHAR) {
        host.handleKeyDown(keyCode, char)
        frame()
    }

    /** The margin override's top value, e.g. `4px`. */
    private fun marginTop(): String? {
        val expression = StyleEngine.inspectorOverrideFor(target, StyleProperty.MARGIN) ?: return null
        return (expression as StyleExpression.Literal).value.substringBefore(' ')
    }

    private class Changes {
        var count: Int = 0
    }

    private fun countChanges(node: DOMNode): Changes {
        val changes = Changes()
        with(EventBus) { node.addEventListener<ValueChangedEvent>(Events.CHANGE) { changes.count += 1 } }
        return changes
    }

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

    private fun inspectorNode(): DOMNode = host.debugEntryNode(SystemPortalEntryId.Inspector) ?: error("inspector entry missing")

    private fun field(): SingleLineInputNode = findNode(inspectorNode(), FIELD) as? SingleLineInputNode ?: error("inspector field $FIELD missing")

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
        const val TARGET_PATH: String = "0"
        const val FIELD: String = "margin-top"
        const val SPLITTER: String = "dsgl-inspector-splitter-h"
        const val OUTSIDE_X: Int = 790
        const val OUTSIDE_Y: Int = 590
        const val NO_CHAR: Char = '\u0000'
    }
}
