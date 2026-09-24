package org.dreamfinity.dsgl.core.dom.elements

import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.event.KeyboardKeyDownEvent
import org.dreamfinity.dsgl.core.render.RenderCommand
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * An end-of-text caret must land inside the input's own content clip.
 *
 * An auto-width input sizes its content box from its text and clips drawing to that box. The caret is drawn at
 * `contentX + width(text before caret)`, so with the caret after the last glyph it sits at `contentX + textWidth`.
 * If the box is exactly as wide as the text, that is the first column *outside* the clip and the caret is discarded -
 * the inspector's box-model fields lost their caret from the second digit on.
 */
class SingleLineInputCaretClipTests {
    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
    }

    @Test
    fun `an end-of-text caret stays inside the clip once the text outgrows the minimum width`() {
        // 3 glyphs x 6px = 18px, wider than the 16px minimum: the box is sized by the text, not the minimum.
        val input = focusedAutoWidthInput(text = "123")

        val caret = caretRect(input)
        val clip = contentClip(input)

        assertEquals(clip.x + GLYPH * 3, caret.x, "the caret sits after the third glyph")
        assertTrue(caret.x in clip.x until clip.x + clip.width, "caret at ${caret.x} must be inside clip $clip")
    }

    @Test
    fun `a short value is unaffected because the minimum width already leaves room`() {
        // 1 glyph = 6px, under the 16px minimum. This case always worked; pinned so the fix does not disturb it.
        val input = focusedAutoWidthInput(text = "5")

        assertEquals(MIN_WIDTH, contentClip(input).width, "the minimum width still decides a short value's box")
        assertTrue(caretRect(input).x < contentClip(input).let { it.x + it.width })
    }

    @Test
    fun `a caret moved to the start of a wide value is inside the clip too`() {
        val input = focusedAutoWidthInput(text = "123")
        pressKey(input, KeyCodes.HOME)

        val caret = caretRect(input)
        assertEquals(contentClip(input).x, caret.x, "Home puts the caret at the content edge")
    }

    private fun focusedAutoWidthInput(text: String): TextInputNode {
        // Unkeyed, so no persisted caret from another test leaks in: a fresh input starts with its caret at the end.
        val input = TextInputNode(text = text)
        input.minContentWidth = MIN_WIDTH
        input.caretBlinkPeriodMs = 0L // always visible, so the assertions do not race the blink clock
        val size = input.measure(ctx)
        input.render(ctx, 0, 0, size.width, size.height)
        FocusManager.requestFocus(input)
        return input
    }

    private fun pressKey(input: TextInputNode, keyCode: Int) {
        val event = KeyboardKeyDownEvent('\u0000', keyCode)
        event.target = input
        EventBus.post(event)
    }

    private fun commands(input: TextInputNode): List<RenderCommand> = ArrayList<RenderCommand>().also { input.buildRenderCommands(ctx, it) }

    private fun contentClip(input: TextInputNode): RenderCommand.PushClip = commands(input).filterIsInstance<RenderCommand.PushClip>().single()

    private fun caretRect(input: TextInputNode): RenderCommand.DrawRect =
        commands(input)
            .filterIsInstance<RenderCommand.DrawRect>()
            .single { it.width == SingleLineInputNode.CARET_WIDTH && it.color == input.textColor }

    private val ctx: UiMeasureContext =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * GLYPH

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    private companion object {
        const val GLYPH: Int = 6
        const val MIN_WIDTH: Int = 16
    }
}
