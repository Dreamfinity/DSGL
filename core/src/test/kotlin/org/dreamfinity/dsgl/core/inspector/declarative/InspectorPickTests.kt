package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.event.MouseClickEvent
import org.dreamfinity.dsgl.core.event.dispatchClick
import org.dreamfinity.dsgl.core.hooks.ComponentInstanceId
import org.dreamfinity.dsgl.core.hooks.DomainHookRenderBuild
import org.dreamfinity.dsgl.core.inspector.InspectorController
import org.dreamfinity.dsgl.core.portal.system.SystemPortalFrameContext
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

class InspectorPickTests {
    private val ctx =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    @Test
    fun `pathFromNode round-trips with resolveNodeByPath`() {
        val root = ContainerNode(stackLayout = false, key = "r")
        val a = ContainerNode(stackLayout = false, key = "a").also { it.applyParent(root) }
        val b = ContainerNode(stackLayout = false, key = "b").also { it.applyParent(root) }
        val nested = ContainerNode(stackLayout = false, key = "a0").also { it.applyParent(a) }

        listOf(root to "", a to "0", b to "1", nested to "0/0").forEach { (node, expected) ->
            val path = pathFromNode(root, node)
            assertEquals(expected, path)
            assertSame(node, resolveNodeByPath(root, path))
        }
    }

    @Test
    fun `ancestorPathsToReveal returns the proper-ancestor prefixes`() {
        assertEquals(setOf(""), ancestorPathsToReveal(""))
        assertEquals(setOf(""), ancestorPathsToReveal("0"))
        assertEquals(setOf("", "0"), ancestorPathsToReveal("0/0"))
        assertEquals(setOf("", "0", "0/2"), ancestorPathsToReveal("0/2/1"))
    }

    @Test
    fun `performInspectorPick selects the deepest hit node, expands its ancestors, and disarms`() {
        val (root, _, grandChild) = nestedTree()
        val viewState = InspectorViewState().apply { pickActive = true }
        val scene = InspectorScene().apply { this.root = root }

        val picked = performInspectorPick(scene, viewState, 70, 70)

        assertTrue(picked)
        assertSame(grandChild, resolveNodeByPath(root, viewState.selectedPath))
        assertEquals("0/0", viewState.selectedPath)
        assertFalse(viewState.pickActive)
        assertTrue(viewState.expandedPaths.containsAll(setOf("", "0")))
    }

    @Test
    fun `performInspectorPick maps the hit node to its owning component`() {
        val (root, _, grandChild) = nestedTree()
        val owner = ComponentInstanceId.root(Any()).child("Counter", explicitKey = null, positionalIndex = 0)
        grandChild.ownerComponent = owner
        val viewState = InspectorViewState().apply { pickActive = true }

        performInspectorPick(InspectorScene().apply { this.root = root }, viewState, 70, 70)

        assertEquals(owner.debugPath(), viewState.selectedComponentPath)
    }

    @Test
    fun `performInspectorPick on empty space keeps the selection and stays armed`() {
        val (root, _, _) = nestedTree()
        val viewState = InspectorViewState().apply { pickActive = true }

        val picked = performInspectorPick(InspectorScene().apply { this.root = root }, viewState, 1000, 1000)

        assertFalse(picked)
        assertNull(viewState.selectedPath)
        assertTrue(viewState.pickActive)
    }

    @Test
    fun `hoveredPathAt resolves the deepest app node under the cursor and null outside`() {
        val (root, _, _) = nestedTree()
        val scene = InspectorScene().apply { this.root = root }

        assertEquals("0/0", hoveredPathAt(scene, 70, 70))
        assertNull(hoveredPathAt(scene, 1000, 1000))
    }

    @Test
    fun `the pick button toggles pick mode`() {
        val viewState = InspectorViewState()
        val build = buildShell(viewState)
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        clickButton(build, "dsgl-inspector-pick")

        assertTrue(viewState.pickActive)
    }

    @Test
    fun `pick consumes the down and only the matching left up`() {
        val entry = DeclarativeInspectorPortalEntry(InspectorController())
        entry.state.active = true
        entry.viewState.pickActive = true

        assertTrue(entry.handleMouseDown(5, 5, MouseButton.LEFT))
        assertFalse(entry.handleMouseUp(5, 5, MouseButton.MIDDLE))
        assertTrue(entry.handleMouseUp(5, 5, MouseButton.LEFT))
    }

    @Test
    fun `a pick-consumed down does not leak into a later up after the inspector closes`() {
        val entry = DeclarativeInspectorPortalEntry(InspectorController())
        entry.state.active = true
        entry.viewState.pickActive = true
        entry.handleMouseDown(5, 5, MouseButton.LEFT)

        entry.sync(emptyFrame())
        entry.state.active = true

        assertFalse(entry.handleMouseUp(5, 5, MouseButton.LEFT))
    }

    @Test
    fun `closing the inspector clears pick and hover state`() {
        val entry = DeclarativeInspectorPortalEntry(InspectorController())
        entry.viewState.pickActive = true
        entry.viewState.hoveredPath = "0"

        entry.sync(emptyFrame())

        assertFalse(entry.viewState.pickActive)
        assertNull(entry.viewState.hoveredPath)
    }

    private fun emptyFrame(): SystemPortalFrameContext =
        SystemPortalFrameContext(
            inspectedRoot = null,
            inspectedLayoutRevision = 0L,
            inspectedHookOwner = null,
            cursorX = 0,
            cursorY = 0,
            inspectorPointerCaptured = false,
        )

    private fun nestedTree(): Triple<DOMNode, DOMNode, DOMNode> {
        val root = ContainerNode(stackLayout = false, key = "app-root").apply { bounds = Rect(0, 0, 200, 200) }
        val child = ContainerNode(stackLayout = false, key = "child").apply { bounds = Rect(50, 50, 80, 40) }
        child.applyParent(root)
        val grandChild = ContainerNode(stackLayout = false, key = "grand").apply { bounds = Rect(60, 60, 40, 20) }
        grandChild.applyParent(child)
        return Triple(root, child, grandChild)
    }

    private fun buildShell(viewState: InspectorViewState): DomainHookRenderBuild {
        val scene = InspectorScene()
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
                buildBlock = { declarativeInspectorShell(scene, viewState, layout) {} },
            )
        viewState.onChanged = { build.markDirty() }
        layout.onChanged = { build.markDirty() }
        return build
    }

    private fun clickButton(build: DomainHookRenderBuild, key: String) {
        val node = findNode(build.root, key) ?: error("node $key missing")
        val rect = node.bounds
        dispatchClick(
            build.root,
            MouseClickEvent(rect.x + rect.width / 2, rect.y + rect.height / 2, MouseButton.LEFT),
        )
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
