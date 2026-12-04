package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.DsglWindow
import org.dreamfinity.dsgl.core.dnd.DragDropMonitorCallbacks
import org.dreamfinity.dsgl.core.dnd.useDragDropMonitor
import org.dreamfinity.dsgl.core.dnd.useDraggable
import org.dreamfinity.dsgl.core.dnd.useDroppable
import org.dreamfinity.dsgl.core.dnd.useSortable
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.TextNode
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.dsl.UiComponent
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.dsl.text
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.event.MouseClickEvent
import org.dreamfinity.dsgl.core.event.dispatchClick
import org.dreamfinity.dsgl.core.hooks.ComponentSnapshot
import org.dreamfinity.dsgl.core.hooks.DomainHookRenderBuild
import org.dreamfinity.dsgl.core.hooks.hideFrameworkComponents
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.StyleApplicationScope
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The Components tab tells declared components from stack-walked ones and from the frames DSGL's own hooks open.
 *
 * Every drag-and-drop hook opens a component frame of its own, so a sortable list used to show several DSGL rows per
 * item, indistinguishable from the application's. They are now marked, and hidden until asked for.
 */
class InspectorComponentsFrameworkTests {
    private val window = ProbeWindow()

    @AfterTest
    fun cleanup() {
        // The toggle is focusable, and clicking it focuses it; focus is process-global.
        FocusManager.clearFocus()
        window.disposeHookRuntime()
    }

    @Test
    fun `hiding framework rows re-points their children at the nearest visible ancestor`() {
        val components =
            listOf(
                snapshot("root", parent = null, depth = 0),
                snapshot("root.app", parent = "root", depth = 1),
                snapshot("root.app.dnd", parent = "root.app", depth = 2, framework = true),
                snapshot("root.app.dnd.card", parent = "root.app.dnd", depth = 3),
                snapshot("root.app.dnd.card.inner", parent = "root.app.dnd.card", depth = 4, framework = true),
                snapshot("root.app.dnd.card.inner.leaf", parent = "root.app.dnd.card.inner", depth = 5),
            )

        val visible = hideFrameworkComponents(components)

        assertEquals(listOf("root", "root.app", "root.app.dnd.card", "root.app.dnd.card.inner.leaf"), visible.map { it.path })
        val card = visible.single { it.path == "root.app.dnd.card" }
        assertEquals("root.app", card.parentPath, "not an orphan shown as a root")
        assertEquals(2, card.depth)
        val leaf = visible.single { it.path == "root.app.dnd.card.inner.leaf" }
        assertEquals("root.app.dnd.card", leaf.parentPath)
        assertEquals(3, leaf.depth, "one level up for each hidden ancestor, not only the nearest")
    }

    @Test
    fun `a tree without framework rows is returned as it is`() {
        val components = listOf(snapshot("root", parent = null, depth = 0), snapshot("root.a", parent = "root", depth = 1))

        assertSame(components, hideFrameworkComponents(components))
    }

    @Test
    fun `drag-and-drop frames are marked framework, and nothing else is`() {
        window.renderCommitted()

        val components = window.components()
        val framework =
            components
                .filter { it.framework }
                .map { it.label.substringBefore('[') }
                .toSet()
        assertEquals(setOf("useDraggable", "useDroppable", "useSortableBinding", "useDragDropMonitor"), framework)
        assertFalse(components.single { it.label == "laneCard" }.framework, "the component that called them is the app's")
        assertFalse(components.single { it.parentPath == null }.framework)
    }

    @Test
    fun `a stack-walked hook helper is marked inferred, and a declared component is not`() {
        window.renderCommitted()

        val components = window.components()
        assertEquals(listOf("InferredCounter"), components.filter { it.inferred }.map { it.label })
        assertFalse(components.single { it.label == "laneCard" }.inferred)
    }

    @Test
    fun `a component's render count is the profiler's count for the same path`() {
        window.renderCommitted()
        window.renderCommitted()

        val card = window.components().single { it.label == "laneCard" }
        val profiled =
            window
                .runtime()
                .inspectRenderProfile()
                .components
                .single { it.path == card.path }
        assertEquals(2L, card.renderCount)
        assertEquals(profiled.renderCount, card.renderCount)
    }

    @Test
    fun `the components tab hides framework rows until the toggle shows them, badged`() {
        window.renderCommitted()
        val components = window.components()
        val card = components.single { it.label == "laneCard" }
        val helper = components.single { it.inferred }
        val draggable = components.single { it.label == "useDraggable[drag.a]" }
        val harness = panelFor(expanded = components.map { it.path }.toSet())

        assertNotNull(findNode(harness.build.root, "comp-row:${card.path}"))
        assertNull(findNode(harness.build.root, "comp-row:${draggable.path}"), "hidden by default")
        assertEquals("inferred", findText(harness.build.root, "comp-badge:${helper.path}").text)
        assertNull(findNode(harness.build.root, "comp-badge:${card.path}"), "a declared component has no badge")

        clickTarget(harness.build, "dsgl-inspector-components-framework")
        harness.build.rebuildIfDirty()
        harness.build.tree
            .render(ctx, VIEWPORT, VIEWPORT)

        assertTrue(harness.viewState.showFrameworkComponents, "the toggle drives the view state")
        assertNotNull(findNode(harness.build.root, "comp-row:${draggable.path}"))
        assertEquals("dsgl", findText(harness.build.root, "comp-badge:${draggable.path}").text)
    }

    @Test
    fun `hiding DSGL frames moves a selection on one to the component that called it`() {
        window.renderCommitted()
        val components = window.components()
        val card = components.single { it.label == "laneCard" }
        val draggable = components.single { it.label == "useDraggable[drag.a]" }
        val harness = panelFor(expanded = components.map { it.path }.toSet())
        clickTarget(harness.build, "dsgl-inspector-components-framework")
        harness.viewState.selectComponent(draggable.path, draggable.instanceId)
        harness.build.rebuildIfDirty()
        harness.build.tree
            .render(ctx, VIEWPORT, VIEWPORT)

        clickTarget(harness.build, "dsgl-inspector-components-framework")
        harness.build.rebuildIfDirty()
        harness.build.tree
            .render(ctx, VIEWPORT, VIEWPORT)

        assertEquals(card.path, harness.viewState.selectedComponentPath, "not left on a row no longer shown")
        assertEquals("laneCard", findText(harness.build.root, "dsgl-inspector-component-header").text)
    }

    @Test
    fun `a selected component shows its render count`() {
        window.renderCommitted()
        window.renderCommitted()
        val card = window.components().single { it.label == "laneCard" }
        val harness = panelFor(expanded = setOf(card.parentPath!!))

        harness.viewState.selectedComponentPath = card.path
        harness.build.rebuildIfDirty()
        harness.build.tree
            .render(ctx, VIEWPORT, VIEWPORT)

        assertEquals("renders 2", findText(harness.build.root, "dsgl-inspector-component-renders").text)
    }

    private fun snapshot(
        path: String,
        parent: String?,
        depth: Int,
        framework: Boolean = false,
    ): ComponentSnapshot =
        ComponentSnapshot(
            path = path,
            parentPath = parent,
            label = path.substringAfterLast('.'),
            depth = depth,
            hooks = emptyList(),
            framework = framework,
        )

    private fun panelFor(expanded: Set<String>): PanelHarness {
        val scene = InspectorScene().apply { hookRuntime = window.runtime() }
        val viewState = InspectorViewState()
        val build =
            DomainHookRenderBuild(
                rootFactory = {
                    ContainerNode(stackLayout = false, key = "framework-panel-root").apply {
                        applyStyle {
                            display = Display.Flex
                            flexDirection = FlexDirection.Column
                            width = VIEWPORT.px
                            height = VIEWPORT.px
                        }
                    }
                },
                styleScope = StyleApplicationScope.System,
                buildBlock = { declarativeInspectorShell(scene, viewState, InspectorLayoutState()) {} },
            )
        viewState.onChanged = { build.markDirty() }
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)
        click(build, "dsgl-inspector-tab-components")
        viewState.componentExpandedPaths = expanded
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)
        return PanelHarness(build, viewState)
    }

    private fun click(build: DomainHookRenderBuild, key: String) {
        val node = findNode(build.root, key) ?: error("node $key missing")
        val rect = node.bounds
        dispatchClick(build.root, MouseClickEvent(rect.x + rect.width / 2, rect.y + rect.height / 2, MouseButton.LEFT))
    }

    /** A toggle is not a button, so the hit-testing click cannot reach it; post the click at it directly. */
    private fun clickTarget(build: DomainHookRenderBuild, key: String) {
        val node = findNode(build.root, key) ?: error("node $key missing")
        val rect = node.bounds
        EventBus.post(
            MouseClickEvent(rect.x + rect.width / 2, rect.y + rect.height / 2, MouseButton.LEFT).apply { target = node },
        )
    }

    private fun findNode(node: DOMNode, key: Any?): DOMNode? {
        if (node.key == key) return node
        return node.children.firstNotNullOfOrNull { findNode(it, key) }
    }

    private fun findText(node: DOMNode, key: Any?): TextNode = findNode(node, key) as? TextNode ?: error("text node $key missing")

    private class PanelHarness(
        val build: DomainHookRenderBuild,
        val viewState: InspectorViewState,
    )

    private class ProbeWindow : DsglWindow() {
        override fun render(): DomTree =
            ui {
                laneCard("a")
                inferredCounter()
            }

        fun runtime() = hookRuntime()

        fun components(): List<ComponentSnapshot> = hookRuntime().inspectComponentTree().components

        fun renderCommitted() {
            beginRenderBuild()
            var rendered = false
            try {
                render()
                rendered = true
            } finally {
                endRenderBuild()
                if (rendered) commitRenderBuild() else discardRenderBuild()
            }
        }
    }

    private val ctx: UiMeasureContext =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    private companion object {
        const val VIEWPORT: Int = 600
    }
}

@UiComponent
private fun UiScope.laneCard(id: String) {
    useDraggable(id = "drag.$id", nodeKey = "drag.$id")
    useDroppable(id = "drop.$id", nodeKey = "drop.$id")
    useSortable(id = "sort.$id", nodeKey = "sort.$id", containerId = "lane.$id", items = listOf("sort.$id"))
    useDragDropMonitor(DragDropMonitorCallbacks())
    div({ key = "card.$id" })
}

private fun UiScope.inferredCounter() {
    val count by useState(0)
    text("count=$count")
}
