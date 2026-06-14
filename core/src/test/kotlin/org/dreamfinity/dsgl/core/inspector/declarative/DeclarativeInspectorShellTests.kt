package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.TextNode
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.event.MouseClickEvent
import org.dreamfinity.dsgl.core.event.dispatchClick
import org.dreamfinity.dsgl.core.hooks.DomainHookRenderBuild
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.StyleApplicationScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DeclarativeInspectorShellTests {
    private val ctx =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    @Test
    fun `shell renders the three tabs and the elements panel by default`() {
        val build = newShellBuild()

        build.rebuildIfDirty()

        val keys = collectKeys(build.root)
        assertTrue(keys.contains("dsgl-inspector-tab-elements"))
        assertTrue(keys.contains("dsgl-inspector-tab-components"))
        assertTrue(keys.contains("dsgl-inspector-tab-profiler"))
        assertTrue(keys.contains("dsgl-inspector-elements"))
        assertFalse(keys.contains("dsgl-inspector-tab-content-text"))
    }

    @Test
    fun `the elements panel reconciles in place across a rebuild`() {
        val build = newShellBuild()
        build.rebuildIfDirty()
        val before = findNode(build.root, "dsgl-inspector-elements") ?: error("elements panel missing")

        build.markDirty()
        build.rebuildIfDirty()

        val after = findNode(build.root, "dsgl-inspector-elements")
        assertSame(before, after)
    }

    @Test
    fun `switching to a non-elements tab shows its placeholder`() {
        val build = newShellBuild()
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        val componentsTab =
            findNode(build.root, "dsgl-inspector-tab-components") ?: error("components tab missing")
        val rect = componentsTab.bounds
        dispatchClick(
            build.root,
            MouseClickEvent(rect.x + rect.width / 2, rect.y + rect.height / 2, MouseButton.LEFT),
        )

        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        val content = findText(build.root, "dsgl-inspector-tab-content-text")
        assertEquals(InspectorTab.Components.placeholder, content.text)
        assertNull(findNode(build.root, "dsgl-inspector-elements"))
    }

    private fun newShellBuild(): DomainHookRenderBuild {
        val appRoot =
            ContainerNode(stackLayout = false, key = "app-root").apply {
                bounds = Rect(0, 0, 200, 100)
            }
        ContainerNode(stackLayout = false, key = "app-child").applyParent(appRoot)
        val scene =
            InspectorScene().apply {
                root = appRoot
                layoutRevision = 1L
            }
        val viewState = InspectorViewState()
        val layout = InspectorLayoutState()
        val build =
            DomainHookRenderBuild(
                rootFactory = {
                    ContainerNode(stackLayout = false, key = "dsgl-inspector-hook-root").apply {
                        applyStyle {
                            display = Display.Flex
                            flexDirection = FlexDirection.Column
                            width = VIEWPORT.px
                            height = VIEWPORT.px
                        }
                    }
                },
                styleScope = StyleApplicationScope.System,
                buildBlock = { declarativeInspectorShell(scene, viewState, layout) },
            )
        viewState.onChanged = { build.markDirty() }
        layout.onChanged = { build.markDirty() }
        return build
    }

    private fun collectKeys(node: DOMNode, out: MutableSet<Any?> = mutableSetOf()): Set<Any?> {
        out.add(node.key)
        node.children.forEach { collectKeys(it, out) }
        return out
    }

    private fun findNode(node: DOMNode, key: Any?): DOMNode? {
        if (node.key == key) return node
        node.children.forEach { child ->
            findNode(child, key)?.let { return it }
        }
        return null
    }

    private fun findText(node: DOMNode, key: Any?): TextNode = findNode(node, key) as? TextNode ?: error("text node $key not found")

    private companion object {
        private const val VIEWPORT: Int = 400
    }
}
