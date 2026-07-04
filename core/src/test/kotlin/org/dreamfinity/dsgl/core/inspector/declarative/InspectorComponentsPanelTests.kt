package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.TextNode
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.event.MouseClickEvent
import org.dreamfinity.dsgl.core.event.dispatchClick
import org.dreamfinity.dsgl.core.hooks.ComponentHookRuntime
import org.dreamfinity.dsgl.core.hooks.DomainHookRenderBuild
import org.dreamfinity.dsgl.core.hooks.HookEntryKind
import org.dreamfinity.dsgl.core.hooks.HookOwner
import org.dreamfinity.dsgl.core.hooks.HookRenderSessionMode
import org.dreamfinity.dsgl.core.portal.system.SystemPortalFrameContext
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.StyleApplicationScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class InspectorComponentsPanelTests {
    private val ctx =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    @Test
    fun `components tab lists the component tree and a selected component shows its hook state`() {
        val scene = InspectorScene().apply { hookRuntime = runtimeWithCounter() }
        val harness = buildPanel(scene)
        val build = harness.build

        openComponentsTab(build)

        assertNotNull(findNode(build.root, "comp-row:root"))
        val counter =
            scene.hookRuntime!!
                .inspectComponentTree()
                .components
                .first { it.depth == 1 }
        assertNotNull(findNode(build.root, "comp-row:${counter.path}"))
        assertNull(findNode(build.root, "hook-value:count"))

        harness.viewState.selectedComponentPath = counter.path
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        assertEquals("count", findText(build.root, "hook-name:count").text)
        assertEquals("7", findText(build.root, "hook-value:count").text)
        assertEquals("state", findText(build.root, "hook-kind:count").text)
    }

    @Test
    fun `components tab shows a hint when there is no component runtime`() {
        val harness = buildPanel(InspectorScene())
        val build = harness.build

        openComponentsTab(build)

        assertNotNull(findNode(build.root, "dsgl-inspector-component-tree-empty"))
    }

    @Test
    fun `updateInspectedScene reads the inspected runtime from the frame hook owner`() {
        val scene = InspectorScene()
        val build = buildPanel(scene).build
        val runtime = runtimeWithCounter()
        val owner =
            object : HookOwner() {
                override fun hookRuntime(): ComponentHookRuntime = runtime

                override fun onHookStateChanged() = Unit
            }

        updateInspectedScene(scene, build, frameWithOwner(owner))

        assertSame(runtime, scene.hookRuntime)
        assertNotNull(
            scene.hookRuntime
                ?.inspectComponentTree()
                ?.components
                ?.firstOrNull { it.depth == 1 },
        )

        updateInspectedScene(scene, build, frameWithOwner(null))

        assertNull(scene.hookRuntime)
    }

    @Test
    fun `components details pane hints to pick a component when nothing is selected`() {
        val scene = InspectorScene().apply { hookRuntime = runtimeWithCounter() }
        val build = buildPanel(scene).build

        openComponentsTab(build)

        assertNotNull(findNode(build.root, "dsgl-inspector-component-details-empty"))
    }

    @Test
    fun `components details pane reports no hook state for a hook-less component`() {
        val scene = InspectorScene().apply { hookRuntime = runtimeWithCounter() }
        val harness = buildPanel(scene)
        val build = harness.build

        openComponentsTab(build)
        harness.viewState.selectedComponentPath = "root"
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)

        assertNotNull(findNode(build.root, "dsgl-inspector-component-hooks-empty"))
    }

    private fun frameWithOwner(owner: HookOwner?): SystemPortalFrameContext =
        SystemPortalFrameContext(
            inspectedRoot = null,
            inspectedLayoutRevision = 0L,
            inspectedHookOwner = owner,
            cursorX = 0,
            cursorY = 0,
            inspectorPointerCaptured = false,
        )

    private fun openComponentsTab(build: DomainHookRenderBuild) {
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)
        clickButton(build, "dsgl-inspector-tab-components")
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)
    }

    private fun runtimeWithCounter(): ComponentHookRuntime {
        val runtime = ComponentHookRuntime()
        val owner = Any()
        runtime.beginRender(owner, HookRenderSessionMode.Normal)
        try {
            runtime.withComponentInstance("counter", key = "a") {
                runtime.resolveNamedEntry(HookEntryKind.State, "count") { 7 }
            }
        } finally {
            runtime.endRender()
        }
        return runtime
    }

    private fun buildPanel(scene: InspectorScene): PanelHarness {
        val viewState = InspectorViewState()
        val layout = InspectorLayoutState()
        val build =
            DomainHookRenderBuild(
                rootFactory = {
                    ContainerNode(stackLayout = false, key = "panel-root").apply {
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
        return PanelHarness(build, viewState)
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

    private fun findText(node: DOMNode, key: Any?): TextNode = findNode(node, key) as? TextNode ?: error("text node $key not found")

    private class PanelHarness(
        val build: DomainHookRenderBuild,
        val viewState: InspectorViewState,
    )

    private companion object {
        private const val VIEWPORT: Int = 400
    }
}
