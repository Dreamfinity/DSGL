package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.inspector.InspectorController
import org.dreamfinity.dsgl.core.inspector.InspectorGeometrySupport
import org.dreamfinity.dsgl.core.inspector.InspectorNodeBoxes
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
    override val node: DOMNode =
        InspectorHighlightOverlayNode(
            highlightProvider = { resolveHighlight() },
            key = "dsgl-inspector-highlight-overlay",
        )

    override fun sync(frame: SystemPortalFrameContext) {
        inspectedRoot = frame.inspectedRoot
        state.active = inspectorController.active
    }

    private fun resolveHighlight(): InspectorHighlightBoxes? {
        val root = inspectedRoot ?: return null
        val componentsTab = viewState.activeTab == InspectorTab.Components
        val selected = if (componentsTab) null else boxesForPath(root, viewState.selectedPath)
        val hovered = boxesForPath(root, viewState.hoveredPath)
        val component =
            if (componentsTab) viewState.selectedComponentId?.let { componentOwnedUnionRect(root, it) } else null
        if (selected == null && hovered == null && component == null) return null
        return InspectorHighlightBoxes(selected = selected, hovered = hovered, component = component)
    }

    private fun boxesForPath(root: DOMNode, path: String?): InspectorNodeBoxes? =
        resolveNodeByPath(root, path)?.let { InspectorGeometrySupport.computeHighlightBoxes(it) }

    private companion object {
        private const val OVERLAY_ORDER: Int = 50
    }
}
