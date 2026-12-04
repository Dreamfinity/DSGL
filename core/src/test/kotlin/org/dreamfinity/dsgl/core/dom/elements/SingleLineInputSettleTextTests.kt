package org.dreamfinity.dsgl.core.dom.elements

import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.Events
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.InputEvent
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.event.KeyboardKeyDownEvent
import org.dreamfinity.dsgl.core.event.ValueChangedEvent
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * `settleText` rolls a field back without leaving anything behind for the next commit to find.
 *
 * The inspector's Escape relies on exactly this: it restores the field and then lets the surface router blur it. If
 * the replacement posted INPUT, the edit session would re-apply it; if it left the change tracker dirty, the blur would
 * post a CHANGE for the text that was just discarded.
 */
class SingleLineInputSettleTextTests {
    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
    }

    @Test
    fun `settling posts no input, and the blur that follows posts no change`() {
        val input = TextInputNode(text = "abc")
        FocusManager.requestFocus(input)
        type(input, 'd')
        val events = countEvents(input)

        input.settleText("xyz")
        FocusManager.clearFocus()

        assertEquals("xyz", input.text)
        assertEquals(0, events.inputs, "a programmatic rollback is not user input")
        assertEquals(0, events.changes, "nothing may be left pending for the blur to commit")
    }

    @Test
    fun `the settled text becomes the committed text`() {
        val input = TextInputNode(text = "abc")
        FocusManager.requestFocus(input)
        type(input, 'd')

        input.settleText("xyz")

        assertEquals("xyz", input.committedText)
    }

    @Test
    fun `a number input's value follows the settled text`() {
        // Setting `text` directly would leave `value` behind; settling goes through applyText so it cannot.
        val input = NumberInputNode(value = 5L)

        input.settleText("12")

        assertEquals(12L, input.value)
        assertEquals("12", input.text)
    }

    @Test
    fun `committed text moves on when enter commits`() {
        val input = TextInputNode(text = "abc")
        FocusManager.requestFocus(input)
        type(input, 'd')

        pressKey(input, KeyCodes.ENTER)

        assertEquals("abcd", input.committedText, "Enter commits, so the baseline moves to the typed text")
    }

    private class Counts {
        var inputs: Int = 0
        var changes: Int = 0
    }

    private fun countEvents(input: TextInputNode): Counts {
        val counts = Counts()
        with(EventBus) {
            input.addEventListener<InputEvent>(Events.INPUT) { counts.inputs += 1 }
            input.addEventListener<ValueChangedEvent>(Events.CHANGE) { counts.changes += 1 }
        }
        return counts
    }

    private fun type(input: TextInputNode, char: Char) {
        val event = KeyboardKeyDownEvent(char, 0)
        event.target = input
        EventBus.post(event)
    }

    private fun pressKey(input: TextInputNode, keyCode: Int) {
        val event = KeyboardKeyDownEvent('\u0000', keyCode)
        event.target = input
        EventBus.post(event)
    }
}
