package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.inspector.InspectorController
import org.dreamfinity.dsgl.core.inspector.InspectorGeometrySupport
import org.dreamfinity.dsgl.core.inspector.InspectorNodeBoxes
import org.dreamfinity.dsgl.core.portal.InspectedSurfaceRoot
import org.dreamfinity.dsgl.core.portal.system.SystemPortalEntry
import org.dreamfinity.dsgl.core.portal.system.SystemPortalEntryId
import org.dreamfinity.dsgl.core.portal.system.SystemPortalEntryState
import org.dreamfinity.dsgl.core.portal.system.SystemPortalFrameContext
import org.dreamfinity.dsgl.core.portal.system.SystemPortalLane

/**
 * Paints the selected element's box-model highlight over the application surface for the declarative
 * inspector. It is a non-interactive System-portal entry mounted below the inspector panel (lower
 * [SystemPortalEntryState.order]) so the highlight draws over the app but under the panel chrome, and
 * input always falls through (all handlers keep their no-op defaults). It reads the live application
 * root from the frame and the current selection from the shared [InspectorViewState].
 */
internal class InspectorHighlightOverlayEntry(
    private val inspectorController: InspectorController,
    private val viewState: InspectorViewState,
) : SystemPortalEntry {
    override val state: SystemPortalEntryState =
        SystemPortalEntryState(
            id = SystemPortalEntryId.InspectorHighlight,
            order = OVERLAY_ORDER,
            lane = SystemPortalLane.PanelContent,
        )
    private var inspectedRoot: DOMNode? = null
    private var inspectedSurfaces: List<InspectedSurfaceRoot> = emptyList()
    private var trees: List<InspectedTree> = emptyList()
    override val node: DOMNode =
        InspectorHighlightOverlayNode(
            highlightProvider = { resolveHighlight() },
            key = "dsgl-inspector-highlight-overlay",
        )

    override fun sync(frame: SystemPortalFrameContext) {
        // Runs every frame and on every input event, open or not, so the trees are rebuilt only when a root changes.
        if (frame.inspectedRoot !== inspectedRoot || !sameRoots(frame.inspectedSurfaces, inspectedSurfaces)) {
            inspectedRoot = frame.inspectedRoot
            inspectedSurfaces = frame.inspectedSurfaces
            trees = inspectedTrees(inspectedRoot, inspectedSurfaces)
        }
        state.active = inspectorController.active
    }

    private fun resolveHighlight(): InspectorHighlightBoxes? {
        if (trees.isEmpty()) return null
        val componentsTab = viewState.activeTab == InspectorTab.Components
        val selected = if (componentsTab) null else boxesForPath(viewState.selectedPath)
        val hovered = boxesForPath(viewState.hoveredPath)
        val component =
            if (componentsTab) viewState.selectedComponentId?.let { componentOwnedUnionRect(trees, it) } else null
        if (selected == null && hovered == null && component == null) return null
        return InspectorHighlightBoxes(selected = selected, hovered = hovered, component = component)
    }

    private fun boxesForPath(path: String?): InspectorNodeBoxes? =
        resolveInspectedPath(trees, path)?.let { InspectorGeometrySupport.computeHighlightBoxes(it) }

    private companion object {
        private const val OVERLAY_ORDER: Int = 50
    }
}

private fun sameRoots(a: List<InspectedSurfaceRoot>, b: List<InspectedSurfaceRoot>): Boolean {
    if (a.size != b.size) return false
    for (index in a.indices) {
        if (a[index].surface != b[index].surface || a[index].root !== b[index].root) return false
    }
    return true
}
