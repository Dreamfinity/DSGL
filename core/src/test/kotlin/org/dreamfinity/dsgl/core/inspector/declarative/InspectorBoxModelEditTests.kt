package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.NumberInputNode
import org.dreamfinity.dsgl.core.dom.layout.Border
import org.dreamfinity.dsgl.core.dom.layout.Insets
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.hooks.DomainHookRenderBuild
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.CssLength
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.LengthInsets
import org.dreamfinity.dsgl.core.style.StyleApplicationScope
import org.dreamfinity.dsgl.core.style.StyleEngine
import org.dreamfinity.dsgl.core.style.StyleProperty
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InspectorBoxModelEditTests {
    private val ctx =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    @AfterTest
    fun clearOverrides() {
        StyleEngine.clearAllInspectorOverrides()
    }

    @Test
    fun `editing one border side changes only that side`() {
        val node = ContainerNode(stackLayout = false, key = "n").apply { border = Border.all(2, 0xFF000000.toInt()) }
        val literal =
            spacingShorthandWith(
                Insets(node.border.top, node.border.right, node.border.bottom, node.border.left),
                BoxSide.Left,
                9,
            )
        StyleEngine.setInspectorOverrideLiteral(node, StyleProperty.BORDER_WIDTH, literal).getOrThrow()
        StyleEngine.applyStylesRecursively(node, StyleApplicationScope.Application)

        val computed = StyleEngine.inspect(node).computed
        assertEquals(CssLength.px(9f), computed.borderWidth.left)
        assertEquals(CssLength.px(2f), computed.borderWidth.top)
        assertEquals(CssLength.px(2f), computed.borderWidth.right)
        assertEquals(CssLength.px(2f), computed.borderWidth.bottom)
    }

    @Test
    fun `a single border-width value still applies to all four sides`() {
        val node = ContainerNode(stackLayout = false, key = "n")
        StyleEngine.setInspectorOverrideLiteral(node, StyleProperty.BORDER_WIDTH, "5px").getOrThrow()
        StyleEngine.applyStylesRecursively(node, StyleApplicationScope.Application)

        assertEquals(
            LengthInsets.all(CssLength.px(5f)),
            StyleEngine
                .inspect(node)
                .computed.borderWidth,
        )
    }

    @Test
    fun `a negative border-width override is rejected`() {
        val node = ContainerNode(stackLayout = false, key = "n")
        val result = StyleEngine.setInspectorOverrideLiteral(node, StyleProperty.BORDER_WIDTH, "-1px 2px 3px 4px")
        assertTrue(result.isFailure)
    }

    @Test
    fun `spacingShorthandWith replaces one side and keeps the others`() {
        val insets = Insets(top = 1, right = 2, bottom = 3, left = 4)
        assertEquals("9px 2px 3px 4px", spacingShorthandWith(insets, BoxSide.Top, 9))
        assertEquals("1px 9px 3px 4px", spacingShorthandWith(insets, BoxSide.Right, 9))
        assertEquals("1px 2px 9px 4px", spacingShorthandWith(insets, BoxSide.Bottom, 9))
        assertEquals("1px 2px 3px 9px", spacingShorthandWith(insets, BoxSide.Left, 9))
    }

    @Test
    fun `all box-model sides render as editable number inputs`() {
        val appRoot = ContainerNode(stackLayout = false, key = "app-root").apply { bounds = Rect(0, 0, 200, 200) }
        ContainerNode(stackLayout = false, key = "child")
            .apply {
                bounds = Rect(10, 10, 80, 40)
                margin = Insets(top = 5, right = 6, bottom = 7, left = 8)
            }.applyParent(appRoot)
        val scene = InspectorScene().apply { root = appRoot }
        val viewState = InspectorViewState().apply { selectedPath = "0" }
        val build = buildShell(scene, viewState)

        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        val marginTop = findNode(build.root, "margin-top")
        assertTrue(marginTop is NumberInputNode)
        assertEquals(5L, (marginTop as NumberInputNode).value)
        assertTrue(findNode(build.root, "border-top") is NumberInputNode)
        assertTrue(findNode(build.root, "padding-top") is NumberInputNode)
    }

    @Test
    fun `box model keeps a minimum width instead of shrinking to a narrow pane`() {
        val appRoot = ContainerNode(stackLayout = false, key = "app-root").apply { bounds = Rect(0, 0, 200, 200) }
        ContainerNode(stackLayout = false, key = "child")
            .apply { bounds = Rect(10, 10, 80, 40) }
            .applyParent(appRoot)
        val scene = InspectorScene().apply { root = appRoot }
        val build = buildShell(scene, InspectorViewState().apply { selectedPath = "0" })

        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        // Mirrors the private BOX_MODEL_MIN_WIDTH in InspectorElementsPanel; the box pane in this shell is
        // narrower than the box model, so a shrink-to-fit would drop well below this floor.
        val boxModelMinWidth = 280
        val marginLayer = findNode(build.root, "margin-layer") ?: error("box model missing")
        assertTrue(
            marginLayer.bounds.width >= boxModelMinWidth,
            "box model must not shrink below its min width, was ${marginLayer.bounds.width}",
        )
    }

    @Test
    fun `box model overflowing a narrow pane makes the box pane horizontally scrollable`() {
        val appRoot = ContainerNode(stackLayout = false, key = "app-root").apply { bounds = Rect(0, 0, 200, 200) }
        ContainerNode(stackLayout = false, key = "child")
            .apply { bounds = Rect(10, 10, 80, 40) }
            .applyParent(appRoot)
        val scene = InspectorScene().apply { root = appRoot }
        val build = buildShell(scene, InspectorViewState().apply { selectedPath = "0" })

        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        val boxPane = findNode(build.root, "dsgl-inspector-box-pane") ?: error("box pane missing")
        assertTrue(
            boxPane.scrollContainerState().maxScrollX > 0,
            "the box pane must scroll horizontally when the box model is wider than the pane",
        )
    }

    @Test
    fun `margin and padding side slots share a uniform width`() {
        val appRoot = ContainerNode(stackLayout = false, key = "app-root").apply { bounds = Rect(0, 0, 200, 200) }
        ContainerNode(stackLayout = false, key = "child")
            .apply {
                bounds = Rect(10, 10, 80, 40)
                margin = Insets(top = 20000000, right = 0, bottom = 0, left = 0)
            }.applyParent(appRoot)
        val scene = InspectorScene().apply { root = appRoot }
        val build = buildShell(scene, InspectorViewState().apply { selectedPath = "0" })

        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        val marginSlot = findNode(build.root, "margin-top-slot") ?: error("margin slot missing")
        val paddingSlot = findNode(build.root, "padding-top-slot") ?: error("padding slot missing")
        assertEquals(marginSlot.bounds.width, paddingSlot.bounds.width)
    }

    @Test
    fun `an editable side input keeps its styled background while focused`() {
        val appRoot = ContainerNode(stackLayout = false, key = "app-root").apply { bounds = Rect(0, 0, 200, 200) }
        ContainerNode(stackLayout = false, key = "child")
            .apply { bounds = Rect(10, 10, 80, 40) }
            .applyParent(appRoot)
        val scene = InspectorScene().apply { root = appRoot }
        val build = buildShell(scene, InspectorViewState().apply { selectedPath = "0" })

        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        val input = findNode(build.root, "margin-left") as NumberInputNode
        assertEquals(input.backgroundColor, input.focusedBackgroundColor)
    }

    private fun buildShell(scene: InspectorScene, viewState: InspectorViewState): DomainHookRenderBuild {
        val layout = InspectorLayoutState()
        val build =
            DomainHookRenderBuild(
                rootFactory = {
                    ContainerNode(stackLayout = false, key = "shell-root").apply {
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

    private fun findNode(node: DOMNode, key: Any?): DOMNode? {
        if (node.key == key) return node
        node.children.forEach { child ->
            findNode(child, key)?.let { return it }
        }
        return null
    }

    private companion object {
        private const val VIEWPORT: Int = 400
    }
}
