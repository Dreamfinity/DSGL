package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.style.StyleEngine
import org.dreamfinity.dsgl.core.style.StyleExpression
import org.dreamfinity.dsgl.core.style.StyleProperty
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/**
 * The edit contract on its own: what Escape restores, what a commit keeps, and what the session refuses to touch.
 *
 * Every assertion reads the override map directly, because the failure modes are all about *which* expression ends up
 * stored - restoring the old number instead of removing the override, or re-snapshotting mid-edit - and each of those
 * would still leave the field showing a plausible value.
 */
class InspectorEditSessionTests {
    private val session = InspectorEditSession()
    private val node: DOMNode = ContainerNode(stackLayout = false, key = "session-target")
    private val edit = InspectorValueEdit(node, StyleProperty.MARGIN) { text -> text.toLongOrNull()?.let { "${it}px" } }

    @BeforeTest
    fun setUp() {
        StyleEngine.clearAllInspectorOverrides()
    }

    @AfterTest
    fun cleanup() {
        StyleEngine.clearAllInspectorOverrides()
    }

    @Test
    fun `cancel removes an override the element did not have before the edit`() {
        session.input(FIELD, edit, text = "7", textBefore = "3")
        assertEquals(StyleExpression.Literal("7px"), margin(), "seed: the keystroke applied live")

        val restoredText = session.cancel(FIELD)

        // Writing "3px" back would look right on screen and still pin an override the element never had.
        assertNull(margin(), "the override the edit created must be removed, not overwritten")
        assertEquals("3", restoredText, "and the field gets its starting text back")
    }

    @Test
    fun `cancel restores a variable reference exactly`() {
        StyleEngine.setInspectorOverride(node, StyleProperty.MARGIN, StyleExpression.VariableRef("gap"))

        session.input(FIELD, edit, text = "7", textBefore = "3")
        session.cancel(FIELD)

        assertEquals(StyleExpression.VariableRef("gap"), margin(), "the expression is restored, not its resolved value")
    }

    @Test
    fun `the snapshot is the state before the first keystroke, not before the latest one`() {
        session.input(FIELD, edit, text = "7", textBefore = "3")
        session.input(FIELD, edit, text = "71", textBefore = "3")

        session.cancel(FIELD)

        assertNull(margin(), "re-snapshotting on each keystroke would restore the first keystroke's 7px")
    }

    @Test
    fun `cancelling an edit that wrote nothing leaves the override alone`() {
        StyleEngine.setInspectorOverride(node, StyleProperty.MARGIN, StyleExpression.Literal("5px"))
        session.input(FIELD, edit, text = "", textBefore = "5") // not a value: opens the session, writes nothing
        // Something else changes the property meanwhile. A restore would put the stale 5px back over it.
        StyleEngine.setInspectorOverride(node, StyleProperty.MARGIN, StyleExpression.Literal("9px"))

        assertEquals("5", session.cancel(FIELD), "the field still gets its starting text back")
        assertEquals(StyleExpression.Literal("9px"), margin(), "but nothing that was not written is restored")
    }

    @Test
    fun `cancel from a different field does nothing`() {
        session.input(FIELD, edit, text = "7", textBefore = "3")

        assertNull(session.cancel("some-other-field"), "only the field that opened the edit can cancel it")
        assertEquals(StyleExpression.Literal("7px"), margin())
    }

    @Test
    fun `abandon drops the session without restoring`() {
        session.input(FIELD, edit, text = "7", textBefore = "3")

        session.abandon()

        assertEquals(StyleExpression.Literal("7px"), margin(), "abandon must not restore")
        assertNull(session.cancel(FIELD), "and nothing is left to cancel later")
        assertFalse(session.isOpen)
    }

    @Test
    fun `commit keeps a typed value`() {
        session.input(FIELD, edit, text = "7", textBefore = "3")

        assertNull(session.commit(FIELD, "7"), "a kept edit settles nothing back into the field")
        assertEquals(StyleExpression.Literal("7px"), margin())
    }

    @Test
    fun `an emptied field commits as a cancel`() {
        session.input(FIELD, edit, text = "7", textBefore = "3")
        session.input(FIELD, edit, text = "", textBefore = "3")

        assertEquals("3", session.commit(FIELD, ""), "the starting text comes back")
        assertNull(margin(), "rather than pinning the 7px the field last parsed")
    }

    @Test
    fun `committing the starting text leaves no override behind`() {
        session.input(FIELD, edit, text = "7", textBefore = "3")
        session.input(FIELD, edit, text = "3", textBefore = "3")

        session.commit(FIELD, "3")

        assertNull(margin(), "typing back to the start must not leave an identical override pinned")
    }

    @Test
    fun `cancelling a second edit returns to the first edit's commit`() {
        session.input(FIELD, edit, text = "7", textBefore = "3")
        session.commit(FIELD, "7")
        session.input(FIELD, edit, text = "71", textBefore = "7")

        assertEquals("7", session.cancel(FIELD))
        assertEquals(StyleExpression.Literal("7px"), margin(), "the first edit was committed and stays")
    }

    @Test
    fun `a field rebound to another element opens a fresh edit and leaves the first element's alone`() {
        // The box-model fields are keyed by side, so the same field key can end up editing a different element.
        val other = ContainerNode(stackLayout = false, key = "session-other")
        val otherEdit = InspectorValueEdit(other, StyleProperty.MARGIN) { text -> text.toLongOrNull()?.let { "${it}px" } }
        session.input(FIELD, edit, text = "7", textBefore = "3")

        session.input(FIELD, otherEdit, text = "8", textBefore = "5")
        assertEquals("5", session.cancel(FIELD), "the open edit is the second element's")

        assertEquals(StyleExpression.Literal("7px"), margin(), "the first element keeps what was applied to it")
        assertNull(StyleEngine.inspectorOverrideFor(other, StyleProperty.MARGIN), "the second element is restored")
    }

    private fun margin(): StyleExpression? = StyleEngine.inspectorOverrideFor(node, StyleProperty.MARGIN)

    private companion object {
        const val FIELD: String = "margin-top"
    }
}
