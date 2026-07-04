package org.dreamfinity.dsgl.core.dom.elements

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.AlignItems
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.Overflow
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A flex container that scrolls on its cross-axis (e.g. a column with overflow-x: auto) sizes its children to
 * their content instead of clamping them to the container width, so the content extent can scroll (CSS behavior).
 */
class FlexCrossAxisScrollTests {
    private val ctx =
        object : UiMeasureContext {
            override val fontHeight: Int = 10

            override fun measureText(text: String): Int = text.length * 6

            override fun measureText(text: String, fontId: String?, fontSize: Int?): Int = text.length * 6

            override fun fontHeight(fontId: String?, fontSize: Int?): Int = fontSize ?: 10

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    @Test
    fun `a column that scrolls on x keeps an over-wide row at its content width`() {
        val root = ContainerNode(key = "root")
        val column = wideRowColumn(root, scrolls = true)

        DomTree(root).render(ctx, 400, 400)

        assertEquals(
            300,
            column.children
                .first()
                .bounds.width,
        )
    }

    @Test
    fun `a non-scrolling column still clamps an over-wide row to the container width`() {
        val root = ContainerNode(key = "root")
        val column = wideRowColumn(root, scrolls = false)

        DomTree(root).render(ctx, 400, 400)

        assertEquals(
            100,
            column.children
                .first()
                .bounds.width,
        )
    }

    private fun wideRowColumn(root: ContainerNode, scrolls: Boolean): ContainerNode {
        val column =
            ContainerNode(key = "column").applyParent(root).apply {
                applyStyle {
                    display = Display.Flex
                    flexDirection = FlexDirection.Column
                    alignItems = AlignItems.Start
                    if (scrolls) overflowX = Overflow.Auto
                    width = 100.px
                    height = 200.px
                }
            }
        val row =
            ContainerNode(key = "row").applyParent(column).apply {
                applyStyle {
                    display = Display.Flex
                    flexDirection = FlexDirection.Row
                    height = 40.px
                }
            }
        ContainerNode(key = "cell").applyParent(row).apply {
            applyStyle {
                width = 300.px
                height = 40.px
                flexShrink = 0f
            }
        }
        return column
    }
}
