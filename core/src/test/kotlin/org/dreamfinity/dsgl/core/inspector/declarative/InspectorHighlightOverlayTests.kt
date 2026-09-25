package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.hooks.ComponentInstanceId
import org.dreamfinity.dsgl.core.inspector.InspectorController
import org.dreamfinity.dsgl.core.portal.InspectedSurfaceRoot
import org.dreamfinity.dsgl.core.portal.ScreenDomainSurfaces
import org.dreamfinity.dsgl.core.portal.system.SystemPortalFrameContext
import org.dreamfinity.dsgl.core.render.RenderCommand
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class InspectorHighlightOverlayTests {
    private val ctx =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    @Test
    fun `overlay paints box-model rects for the selected node`() {
        val appRoot = appRootWithChild()
        val entry = activeOverlay(InspectorViewState().apply { selectedPath = "0" }, appRoot)

        assertTrue(entry.state.active)
        val commands = paintOverlay(entry)
        assertTrue(commands.isNotEmpty())
        assertTrue(commands.all { it is RenderCommand.DrawRect })
        assertTrue(
            commands.any { it is RenderCommand.DrawRect && it.x == 50 && it.y == 50 && it.width == 80 && it.height == 40 },
        )
    }

    @Test
    fun `overlay paints nothing when no node is selected or hovered`() {
        val entry = activeOverlay(InspectorViewState(), appRootWithChild())

        assertTrue(paintOverlay(entry).isEmpty())
    }

    @Test
    fun `overlay paints a hover highlight for the hovered node`() {
        val entry = activeOverlay(InspectorViewState().apply { hoveredPath = "0" }, appRootWithChild())

        val commands = paintOverlay(entry)
        assertTrue(commands.isNotEmpty())
        assertTrue(commands.all { it is RenderCommand.DrawRect })
    }

    @Test
    fun `component highlight covers the selected component's owned region on the components tab`() {
        val appRoot = appRootWithChild()
        val componentId = ComponentInstanceId.root(Any()).child("Panel", explicitKey = null, positionalIndex = 0)
        appRoot.children
            .first()
            .ownerComponent = componentId
        val viewState =
            InspectorViewState().apply {
                activeTab = InspectorTab.Components
                selectedComponentId = componentId
            }
        val entry = activeOverlay(viewState, appRoot)

        val commands = paintOverlay(entry)
        assertTrue(commands.isNotEmpty())
        assertTrue(commands.all { it is RenderCommand.DrawRect })
        assertTrue(
            commands.any { it is RenderCommand.DrawRect && it.x == 50 && it.y == 50 && it.width == 80 && it.height == 40 },
        )
    }

    @Test
    fun `overlay paints a selected node that lives in the application portal`() {
        val appRoot = appRootWithChild()
        val portalRoot = portalRootWithChild()
        val viewState = InspectorViewState().apply { selectedPath = "application-portal:0" }
        val entry = activeOverlay(viewState, appRoot, listOf(portalSurface(portalRoot)))

        val commands = paintOverlay(entry)

        assertTrue(
            commands.any { it is RenderCommand.DrawRect && it.x == 20 && it.y == 120 && it.width == 30 && it.height == 30 },
            "the portal node's box is drawn, where only an application-root node could be before",
        )
    }

    @Test
    fun `overlay follows a portal root that is replaced between frames`() {
        // The overlay keeps its trees across frames and rebuilds them only when a root changes - so a new root under
        // the same surface has to count as a change, or the highlight would stay on the old tree.
        val appRoot = appRootWithChild()
        val viewState = InspectorViewState().apply { selectedPath = "application-portal:0" }
        val entry = activeOverlay(viewState, appRoot, listOf(portalSurface(portalRootWithChild())))
        val replacement = ContainerNode(stackLayout = false, key = "portal-root-2").apply { bounds = Rect(0, 0, VIEWPORT, VIEWPORT) }
        ContainerNode(stackLayout = false, key = "portal-child-2")
            .apply { bounds = Rect(200, 300, 30, 30) }
            .applyParent(replacement)

        entry.sync(frame(appRoot).copy(inspectedSurfaces = listOf(portalSurface(replacement))))
        val commands = paintOverlay(entry)

        assertTrue(commands.any { it is RenderCommand.DrawRect && it.x == 200 && it.y == 300 }, "the new root's node")
        assertFalse(commands.any { it is RenderCommand.DrawRect && it.x == 20 && it.y == 120 }, "not the old one")
    }

    @Test
    fun `component highlight spans what the component renders in the application root and the portal`() {
        // A component that opens a modal renders into both trees; its highlight has to cover both.
        val appRoot = appRootWithChild()
        val portalRoot = portalRootWithChild()
        val componentId = ComponentInstanceId.root(Any()).child("Dialog", explicitKey = null, positionalIndex = 0)
        appRoot.children
            .first()
            .ownerComponent = componentId
        portalRoot.children
            .first()
            .ownerComponent = componentId
        val viewState =
            InspectorViewState().apply {
                activeTab = InspectorTab.Components
                selectedComponentId = componentId
            }
        val entry = activeOverlay(viewState, appRoot, listOf(portalSurface(portalRoot)))

        val commands = paintOverlay(entry)

        assertTrue(
            commands.any { it is RenderCommand.DrawRect && it.x == 20 && it.y == 50 && it.width == 110 && it.height == 100 },
            "the union of the app node (50,50 80x40) and the portal node (20,120 30x30)",
        )
    }

    @Test
    fun `no component highlight on the components tab without a selection`() {
        val viewState = InspectorViewState().apply { activeTab = InspectorTab.Components }
        val entry = activeOverlay(viewState, appRootWithChild())

        assertTrue(paintOverlay(entry).isEmpty())
    }

    @Test
    fun `overlay is inactive while the inspector is closed`() {
        val viewState = InspectorViewState().apply { selectedPath = "0" }
        val entry = InspectorHighlightOverlayEntry(InspectorController(), viewState)

        entry.sync(frame(appRootWithChild()))

        assertFalse(entry.state.active)
    }

    @Test
    fun `render-command signature changes when the selected geometry moves`() {
        val appRoot = appRootWithChild()
        val child = appRoot.children.first()
        val entry = activeOverlay(InspectorViewState().apply { selectedPath = "0" }, appRoot)

        entry.node.render(ctx, 0, 0, VIEWPORT, VIEWPORT)
        val before = entry.node.renderCommandsSignature(0L)
        child.bounds = Rect(70, 70, 80, 40)
        entry.node.render(ctx, 0, 0, VIEWPORT, VIEWPORT)
        val after = entry.node.renderCommandsSignature(0L)

        assertNotEquals(before, after)
    }

    private fun appRootWithChild(): DOMNode {
        val appRoot = ContainerNode(stackLayout = false, key = "app-root").apply { bounds = Rect(0, 0, VIEWPORT, VIEWPORT) }
        ContainerNode(stackLayout = false, key = "child")
            .apply { bounds = Rect(50, 50, 80, 40) }
            .applyParent(appRoot)
        return appRoot
    }

    private fun portalRootWithChild(): DOMNode {
        val portalRoot = ContainerNode(stackLayout = false, key = "portal-root").apply { bounds = Rect(0, 0, VIEWPORT, VIEWPORT) }
        ContainerNode(stackLayout = false, key = "portal-child")
            .apply { bounds = Rect(20, 120, 30, 30) }
            .applyParent(portalRoot)
        return portalRoot
    }

    private fun portalSurface(root: DOMNode): InspectedSurfaceRoot = InspectedSurfaceRoot(ScreenDomainSurfaces.ApplicationPortal, root)

    private fun activeOverlay(
        viewState: InspectorViewState,
        appRoot: DOMNode,
        surfaces: List<InspectedSurfaceRoot> = emptyList(),
    ): InspectorHighlightOverlayEntry {
        val controller = InspectorController().apply { toggle() }
        val entry = InspectorHighlightOverlayEntry(controller, viewState)
        entry.sync(frame(appRoot).copy(inspectedSurfaces = surfaces))
        return entry
    }

    private fun paintOverlay(entry: InspectorHighlightOverlayEntry): List<RenderCommand> {
        entry.node.render(ctx, 0, 0, VIEWPORT, VIEWPORT)
        val out = mutableListOf<RenderCommand>()
        entry.node.buildRenderCommands(ctx, out)
        return out
    }

    private fun frame(root: DOMNode): SystemPortalFrameContext =
        SystemPortalFrameContext(
            inspectedRoot = root,
            inspectedLayoutRevision = 0L,
            inspectedHookOwner = null,
            cursorX = 0,
            cursorY = 0,
            inspectorPointerCaptured = false,
        )

    private companion object {
        private const val VIEWPORT: Int = 200
    }
}
