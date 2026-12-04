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
import org.dreamfinity.dsgl.core.hooks.HookRenderSessionMode
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.StyleApplicationScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class InspectorProfilerPanelTests {
    private val ctx =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    @Test
    fun `profiler tab lists components with their render counts`() {
        val scene = InspectorScene().apply { hookRuntime = runtimeWithCounter() }
        val build = buildPanel(scene)

        openProfilerTab(build)

        assertNotNull(findNode(build.root, "dsgl-inspector-profiler"))
        assertNotNull(findNode(build.root, "dsgl-inspector-profiler-summary"))
        assertNotNull(findNode(build.root, "prof-row:root"))
        assertEquals("x1", findText(build.root, "prof-count:root").text)
    }

    @Test
    fun `profiler tab hints when there is no component runtime`() {
        val build = buildPanel(InspectorScene())

        openProfilerTab(build)

        assertNotNull(findNode(build.root, "dsgl-inspector-profiler-empty"))
    }

    private fun openProfilerTab(build: DomainHookRenderBuild) {
        build.rebuildIfDirty()
        build.tree.render(ctx, VIEWPORT, VIEWPORT)
        val tab = findNode(build.root, "dsgl-inspector-tab-profiler") ?: error("profiler tab missing")
        val rect = tab.bounds
        dispatchClick(
            build.root,
            MouseClickEvent(rect.x + rect.width / 2, rect.y + rect.height / 2, MouseButton.LEFT),
        )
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

    private fun buildPanel(scene: InspectorScene): DomainHookRenderBuild {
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
        return build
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
