package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.NumberInputNode
import org.dreamfinity.dsgl.core.dom.elements.TextNode
import org.dreamfinity.dsgl.core.dom.layout.Border
import org.dreamfinity.dsgl.core.dom.layout.Insets
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.event.MouseClickEvent
import org.dreamfinity.dsgl.core.event.dispatchClick
import org.dreamfinity.dsgl.core.hooks.DomainHookRenderBuild
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.StyleApplicationScope
import org.dreamfinity.dsgl.core.style.StyleEngine
import org.dreamfinity.dsgl.core.style.StyleProperty
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InspectorElementsPanelTests {
    private val ctx =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    @Test
    fun `tree pane lists the root and its children with the root expanded by default`() {
        val build = buildPanel(sampleScene())

        build.rebuildIfDirty()

        val keys = collectKeys(build.root)
        assertTrue(keys.contains("row:"))
        assertTrue(keys.contains("row:0"))
        assertFalse(keys.contains("row:0/0"))
    }

    @Test
    fun `expanding a child reveals its children`() {
        val build = buildPanel(sampleScene())
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        clickKey(build, "exp:0")
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        assertNotNull(findNode(build.root, "row:0/0"))
    }

    @Test
    fun `selecting a node renders its box-model numbers`() {
        val build = buildPanel(sampleScene())
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        clickElement(build, "lbl:0")
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        assertEquals(1L, (findNode(build.root, "margin-top") as NumberInputNode).value)
        assertEquals(4L, (findNode(build.root, "margin-left") as NumberInputNode).value)
        assertEquals(5L, (findNode(build.root, "padding-top") as NumberInputNode).value)
        assertEquals(2L, (findNode(build.root, "border-right") as NumberInputNode).value)
        assertEquals("82 x 34", findText(build.root, "content-size").text)
    }

    @Test
    fun `box model shows a hint when nothing is selected`() {
        val build = buildPanel(sampleScene())

        build.rebuildIfDirty()

        assertNotNull(findNode(build.root, "dsgl-inspector-boxmodel-empty"))
        assertNull(findNode(build.root, "content-size"))
    }

    @AfterTest
    fun cleanup() {
        StyleEngine.clearAllInspectorOverrides()
        StyleEngine.clearCache()
        FocusManager.clearFocus()
    }

    @Test
    fun `narrow tree pane preserves indentation and overflows for horizontal scroll`() {
        val build = buildPanel(sampleScene(), rootSize = NARROW)
        build.rebuildIfDirty()
        build.tree.render(ctx, NARROW, NARROW)

        val childRow = findNode(build.root, "row:0") ?: error("child row missing")
        val indent = findNode(build.root, "ind:0") ?: error("indent cell missing")
        val pane = findNode(build.root, "dsgl-inspector-tree-pane") ?: error("tree pane missing")
        assertEquals(INDENT_PX, indent.bounds.width)
        assertTrue(childRow.bounds.width > pane.bounds.width, "row should overflow the narrow pane for horizontal scroll")
    }

    @Test
    fun `a color style row renders a clickable swatch that opens the color picker`() {
        val scene = sampleScene()
        val target =
            scene.root
                ?.children
                ?.first() ?: error("sample child missing")
        StyleEngine.setInspectorOverrideLiteral(target, StyleProperty.FOREGROUND_COLOR, "#FF3366CC")
        var opened: StyleProperty? = null
        val build = buildPanel(scene) { opened = it }
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        clickElement(build, "lbl:0")
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        val swatchKey = "style-color-swatch:${StyleProperty.FOREGROUND_COLOR.key}"
        val swatch = findNode(build.root, swatchKey) as? ContainerNode ?: error("color swatch should render")
        assertEquals(0xFF3366CC.toInt(), swatch.backgroundColor)
        clickElement(build, swatchKey)
        assertEquals(StyleProperty.FOREGROUND_COLOR, opened)
    }

    @Test
    fun `the details column shows both sub-tabs with styles selected by default`() {
        val build = buildPanel(sampleScene())

        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        val keys = collectKeys(build.root)
        assertTrue(keys.contains("dsgl-inspector-subtab-styles"))
        assertTrue(keys.contains("dsgl-inspector-subtab-computed"))
        assertNull(findNode(build.root, "dsgl-inspector-computed"), "Styles is the default pane")
    }

    @Test
    fun `clicking the computed sub-tab swaps the pane and keeps the box model`() {
        val build = panelWithSelection()
        assertNotNull(findNode(build.root, "dsgl-inspector-styles"), "styles pane renders before the switch")

        clickKey(build, "dsgl-inspector-subtab-computed")
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        assertNotNull(findNode(build.root, "dsgl-inspector-computed"))
        assertNull(findNode(build.root, "dsgl-inspector-styles"), "the panes are mutually exclusive")
        assertNotNull(findNode(build.root, "margin-top"), "the box model stays pinned above the strip")
    }

    @Test
    fun `clicking back returns to the styles pane`() {
        val build = panelWithSelection()
        clickKey(build, "dsgl-inspector-subtab-computed")
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)
        assertNotNull(findNode(build.root, "dsgl-inspector-computed"), "must actually leave Styles first")

        clickKey(build, "dsgl-inspector-subtab-styles")
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        assertNotNull(findNode(build.root, "dsgl-inspector-styles"))
        assertNull(findNode(build.root, "dsgl-inspector-computed"))
    }

    @Test
    fun `the computed pane prompts for a selection and then lists rows`() {
        val scene = sampleScene()
        val target =
            scene.root
                ?.children
                ?.first() ?: error("sample child missing")
        StyleEngine.setInspectorOverrideLiteral(target, StyleProperty.WIDTH, "42px").getOrThrow()
        val build = buildPanel(scene)
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)
        clickKey(build, "dsgl-inspector-subtab-computed")
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        assertEquals(
            "Select a node to see its computed values.",
            findText(build.root, "dsgl-inspector-computed-empty").text,
        )
        assertNull(findNode(build.root, "dsgl-inspector-computed-filter"), "no node, no controls")

        clickElement(build, "lbl:0")
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        assertNull(findNode(build.root, "dsgl-inspector-computed-empty"), "the prompt is replaced by real rows")
        assertNotNull(findNode(build.root, "dsgl-inspector-computed-filter"))
        assertNotNull(findNode(build.root, "dsgl-inspector-computed-showall"))
        assertNotNull(
            findNode(build.root, "computed-row:${StyleProperty.WIDTH.key}"),
            "a property with an override is not at its default, so it shows without show-all",
        )
    }

    @Test
    fun `the details column carries no vertical splitter`() {
        // Removed deliberately: a resizable box/detail split needs a stored ratio and a cursor-to-ratio conversion,
        // and that conversion silently goes wrong as soon as a fixed-height child such as the sub-tab strip is added.
        val build = buildPanel(sampleScene())

        build.rebuildIfDirty()

        assertNull(findNode(build.root, "dsgl-inspector-splitter-v"))
        assertNotNull(findNode(build.root, "dsgl-inspector-splitter-h"), "the tree/details splitter stays")
    }

    @Test
    fun `the details column gives the box model, the strip and the detail pane real height`() {
        // The box pane lost flexGrow and flexBasis when the resizable split was removed, so it now relies on natural
        // height plus flexShrink. This pins that none of the three children collapse and that they fit the column.
        val build = panelWithSelection()

        val column = findNode(build.root, "dsgl-inspector-details") ?: error("details column missing")
        val box = findNode(build.root, "dsgl-inspector-box-pane") ?: error("box pane missing")
        val strip = findNode(build.root, "dsgl-inspector-subtab-bar") ?: error("sub-tab strip missing")
        val pane = findNode(build.root, "dsgl-inspector-details-pane") ?: error("detail pane missing")

        assertTrue(box.bounds.height > 0, "box pane collapsed to ${box.bounds.height}")
        assertTrue(strip.bounds.height > 0, "sub-tab strip collapsed to ${strip.bounds.height}")

        // "height > 0" is NOT enough here - the detail pane has content of its own, so it measures non-zero even
        // when it is not absorbing the free space. The property that actually matters is that it reaches the bottom
        // of the column, which is what flexGrow buys and what a plain content-sized pane would not do.
        assertEquals(
            column.bounds.y + column.bounds.height,
            pane.bounds.y + pane.bounds.height,
            "the detail pane must absorb the space left under the box model and the strip",
        )
    }

    @Test
    fun `a short panel still leaves the sub-tab strip and the detail pane reachable`() {
        val build = buildPanel(sampleScene(), rootSize = SHORT)
        build.rebuildIfDirty()
        build.tree.render(ctx, SHORT, SHORT)
        clickElement(build, "lbl:0")
        build.rebuildIfDirty()
        build.tree.render(ctx, SHORT, SHORT)

        val strip = findNode(build.root, "dsgl-inspector-subtab-bar") ?: error("sub-tab strip missing")
        val pane = findNode(build.root, "dsgl-inspector-details-pane") ?: error("detail pane missing")

        assertTrue(strip.bounds.height > 0, "the strip must survive a short panel, got ${strip.bounds.height}")
        assertTrue(pane.bounds.height > 0, "the detail pane must survive a short panel, got ${pane.bounds.height}")
    }

    @Test
    fun `leaving the computed tab drops focus that lived in the pane being replaced`() {
        // The filter box is the inspector's first focusable node inside a swappable pane, so switching away detaches
        // a node FocusManager points at.
        //
        // Two different mechanisms cover this, and this test sees only the second. In-game the press blurs first:
        // a sub-tab button is a ButtonNode, which is not focusable, so EventBus's updateFocusFromTarget resolves no
        // focusable ancestor and clears focus before the handler runs. `clickKey` here uses dispatchClick, which
        // never posts through EventBus - so what clears focus in this test is DomTree.reconcileWith's
        // retainFocusWithin, which drops focus whose node is gone from the reconciled tree.
        val build = panelWithSelection()
        clickKey(build, "dsgl-inspector-subtab-computed")
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        val filter = findNode(build.root, "dsgl-inspector-computed-filter") ?: error("filter box missing")
        FocusManager.requestFocus(filter)
        assertTrue(FocusManager.isFocused(filter), "seed: the filter must actually hold focus")

        clickKey(build, "dsgl-inspector-subtab-styles")
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        assertNull(findNode(build.root, "dsgl-inspector-computed-filter"), "the filter is gone from the tree")
        assertFalse(FocusManager.isFocused(filter), "so focus must not still point at it")
    }

    @Test
    fun `focus elsewhere survives a sub-tab switch`() {
        // The counterpart to the test above: a box-model input sits above the strip and is not part of the swapped
        // subtree, so reconciliation finds it again by key and focus stays on it. Together these two pin that the
        // blur is scoped to what actually left the tree.
        val build = panelWithSelection()
        val marginTop = findNode(build.root, "margin-top") ?: error("box model input missing")
        FocusManager.requestFocus(marginTop)

        clickKey(build, "dsgl-inspector-subtab-computed")
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        assertTrue(FocusManager.isFocused(marginTop), "the box model is not part of the swapped subtree")
    }

    private fun panelWithSelection(): DomainHookRenderBuild {
        val build = buildPanel(sampleScene())
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)
        clickElement(build, "lbl:0")
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)
        return build
    }

    private fun sampleScene(): InspectorScene {
        val appRoot =
            ContainerNode(stackLayout = false, key = "app-root").apply {
                bounds = Rect(0, 0, 200, 120)
            }
        val child =
            ContainerNode(stackLayout = false, key = "app-child").apply {
                bounds = Rect(10, 10, 100, 50)
                margin = Insets(1, 2, 3, 4)
                padding = Insets(5, 6, 7, 8)
                border = Border.all(2, 0xFF000000.toInt())
            }
        child.applyParent(appRoot)
        ContainerNode(stackLayout = false, key = "grandchild").applyParent(child)
        return InspectorScene().apply {
            root = appRoot
            layoutRevision = 1L
        }
    }

    private fun buildPanel(scene: InspectorScene, rootSize: Int = VIEWPORT, onOpenColorPicker: (StyleProperty) -> Unit = {}): DomainHookRenderBuild {
        val viewState = InspectorViewState()
        val layout = InspectorLayoutState()
        val build =
            DomainHookRenderBuild(
                rootFactory = {
                    ContainerNode(stackLayout = false, key = "panel-root").apply {
                        applyStyle {
                            display = Display.Flex
                            flexDirection = FlexDirection.Column
                            width = rootSize.px
                            height = rootSize.px
                        }
                    }
                },
                styleScope = StyleApplicationScope.System,
                buildBlock = { declarativeInspectorShell(scene, viewState, layout, onOpenColorPicker) },
            )
        viewState.onChanged = { build.markDirty() }
        layout.onChanged = { build.markDirty() }
        return build
    }

    private fun clickKey(build: DomainHookRenderBuild, key: String) {
        val node = findNode(build.root, key) ?: error("node $key missing")
        val rect = node.bounds
        dispatchClick(
            build.root,
            MouseClickEvent(rect.x + rect.width / 2, rect.y + rect.height / 2, MouseButton.LEFT),
        )
    }

    private fun clickElement(build: DomainHookRenderBuild, key: String) {
        val node = findNode(build.root, key) ?: error("node $key missing")
        val rect = node.bounds
        EventBus.post(
            MouseClickEvent(rect.x + rect.width / 2, rect.y + rect.height / 2, MouseButton.LEFT).apply {
                target = node
            },
        )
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
        private const val NARROW: Int = 160
        private const val SHORT: Int = 200
        private const val INDENT_PX: Int = 16
    }
}
