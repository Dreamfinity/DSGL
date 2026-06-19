package org.dreamfinity.dsgl.core.dom.elements

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.AlignItems
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.JustifyContent
import org.dreamfinity.dsgl.core.style.StyleEngine
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Centering an item wider/taller than its container offsets it into the negative free space, matching CSS:
 * the content is centered and the leading edge clips (the trailing overflow stays scroll-reachable).
 */
class FlexCenterOverflowTests {
    private val ctx =
        object : UiMeasureContext {
            override val fontHeight: Int = 10

            override fun measureText(text: String): Int = text.length * 6

            override fun measureText(text: String, fontId: String?, fontSize: Int?): Int = text.length * 6

            override fun fontHeight(fontId: String?, fontSize: Int?): Int = fontSize ?: 10

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    @AfterTest
    fun cleanup() {
        StyleEngine.clearAllInspectorOverrides()
        StyleEngine.clearCache()
    }

    @Test
    fun `justify-content center offsets an over-wide child into the negative space`() {
        val root = ContainerNode(key = "root")
        val container =
            ContainerNode(key = "container").applyParent(root).apply {
                applyStyle {
                    display = Display.Flex
                    flexDirection = FlexDirection.Row
                    justifyContent = JustifyContent.Center
                    width = 100.px
                    height = 60.px
                }
            }
        val inner =
            ContainerNode(key = "inner").applyParent(container).apply {
                applyStyle {
                    width = 300.px
                    height = 40.px
                    flexShrink = 0f
                }
            }

        DomTree(root).render(ctx, 400, 200)

        // Centered: child center == container center.
        assertEquals(
            container.bounds.x + container.bounds.width / 2,
            inner.bounds.x + inner.bounds.width / 2,
        )
        // Leading edge overflows (clips) instead of left-anchoring.
        assertTrue(inner.bounds.x < container.bounds.x, "leading edge should overflow, was ${inner.bounds.x}")
    }

    @Test
    fun `align-items center offsets an over-tall child into the negative cross space`() {
        val root = ContainerNode(key = "root")
        val container =
            ContainerNode(key = "container").applyParent(root).apply {
                applyStyle {
                    display = Display.Flex
                    flexDirection = FlexDirection.Row
                    alignItems = AlignItems.Center
                    width = 200.px
                    height = 60.px
                }
            }
        val inner =
            ContainerNode(key = "inner").applyParent(container).apply {
                applyStyle {
                    width = 40.px
                    height = 200.px
                    flexShrink = 0f
                }
            }

        DomTree(root).render(ctx, 400, 400)

        assertEquals(
            container.bounds.y + container.bounds.height / 2,
            inner.bounds.y + inner.bounds.height / 2,
        )
        assertTrue(inner.bounds.y < container.bounds.y, "top edge should overflow, was ${inner.bounds.y}")
    }

    @Test
    fun `justify-content center still centers without overflow when the child fits`() {
        val root = ContainerNode(key = "root")
        val container =
            ContainerNode(key = "container").applyParent(root).apply {
                applyStyle {
                    display = Display.Flex
                    flexDirection = FlexDirection.Row
                    justifyContent = JustifyContent.Center
                    width = 300.px
                    height = 60.px
                }
            }
        val inner =
            ContainerNode(key = "inner").applyParent(container).apply {
                applyStyle {
                    width = 100.px
                    height = 40.px
                    flexShrink = 0f
                }
            }

        DomTree(root).render(ctx, 400, 200)

        assertEquals(
            container.bounds.x + container.bounds.width / 2,
            inner.bounds.x + inner.bounds.width / 2,
        )
        // Fits: no leading overflow.
        assertTrue(inner.bounds.x >= container.bounds.x, "fitting child must not overflow, was ${inner.bounds.x}")
    }

    @Test
    fun `space-between falls back to flex-start on overflow instead of negative gaps`() {
        val root = ContainerNode(key = "root")
        val container =
            ContainerNode(key = "container").applyParent(root).apply {
                applyStyle {
                    display = Display.Flex
                    flexDirection = FlexDirection.Row
                    justifyContent = JustifyContent.SpaceBetween
                    width = 100.px
                    height = 60.px
                }
            }
        val first =
            ContainerNode(key = "first").applyParent(container).apply {
                applyStyle {
                    width = 80.px
                    height = 40.px
                    flexShrink = 0f
                }
            }
        val second =
            ContainerNode(key = "second").applyParent(container).apply {
                applyStyle {
                    width = 80.px
                    height = 40.px
                    flexShrink = 0f
                }
            }

        DomTree(root).render(ctx, 400, 200)

        // Packed from the start (no negative spacing causing overlap): first at the leading edge,
        // second after it.
        assertEquals(container.bounds.x, first.bounds.x)
        assertTrue(second.bounds.x >= first.bounds.x + first.bounds.width, "items must not overlap")
    }
}
