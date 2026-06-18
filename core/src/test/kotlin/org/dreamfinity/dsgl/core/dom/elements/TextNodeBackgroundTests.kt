package org.dreamfinity.dsgl.core.dom.elements

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.StyleEngine
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TextNodeBackgroundTests {
    private val ctx =
        object : UiMeasureContext {
            override fun measureText(text: String): Int = text.length * 6

            override fun measureText(text: String, fontId: String?, fontSize: Int?): Int = text.length * 6

            override val fontHeight: Int = 9

            override fun fontHeight(fontId: String?, fontSize: Int?): Int = 9

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    @AfterTest
    fun cleanup() {
        StyleEngine.clearAllInspectorOverrides()
        StyleEngine.clearCache()
    }

    @Test
    fun `background-color style paints a fill rect at the text bounds before the glyphs`() {
        val bg = 0xFF204060.toInt()
        val root = ContainerNode(key = "root")
        val text = TextNode(TextSource.Static("hello"), key = "text").applyParent(root)
        text.applyStyle { backgroundColor = bg }
        val tree = DomTree(root)

        tree.render(ctx, VIEWPORT_WIDTH, VIEWPORT_HEIGHT)
        val commands = tree.paint(ctx).toList()

        assertEquals(bg, text.backgroundColor)

        val rectIndex = commands.indexOfFirst { it is RenderCommand.DrawRect && it.color == bg }
        val textIndex = commands.indexOfFirst { it is RenderCommand.DrawText }
        assertTrue(rectIndex >= 0, "expected a background fill rect of the text color")
        assertTrue(textIndex >= 0, "expected glyphs to be drawn")
        assertTrue(rectIndex < textIndex, "the background must paint before the glyphs")

        val rect = commands[rectIndex] as RenderCommand.DrawRect
        assertEquals(text.bounds.x, rect.x)
        assertEquals(text.bounds.y, rect.y)
        assertEquals(text.bounds.width, rect.width)
        assertEquals(text.bounds.height, rect.height)
    }

    @Test
    fun `text without a background-color paints no fill rect`() {
        val root = ContainerNode(key = "root")
        TextNode(TextSource.Static("hello"), key = "text").applyParent(root)
        val tree = DomTree(root)

        tree.render(ctx, VIEWPORT_WIDTH, VIEWPORT_HEIGHT)
        val commands = tree.paint(ctx).toList()

        assertFalse(
            commands.any { it is RenderCommand.DrawRect },
            "text with no background must not emit a fill rect",
        )
        assertTrue(commands.any { it is RenderCommand.DrawText }, "glyphs are still drawn")
    }

    private companion object {
        private const val VIEWPORT_WIDTH: Int = 320
        private const val VIEWPORT_HEIGHT: Int = 180
    }
}
