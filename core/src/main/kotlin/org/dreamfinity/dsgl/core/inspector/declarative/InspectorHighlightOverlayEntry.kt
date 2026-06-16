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
            highlightProvider = { resolveSelectedBoxes() },
            key = "dsgl-inspector-highlight-overlay",
        )

    override fun sync(frame: SystemPortalFrameContext) {
        inspectedRoot = frame.inspectedRoot
        state.active = inspectorController.active
    }

    private fun resolveSelectedBoxes(): InspectorNodeBoxes? {
        val root = inspectedRoot ?: return null
        val selected = resolveNodeByPath(root, viewState.selectedPath) ?: return null
        return InspectorGeometrySupport.computeHighlightBoxes(selected)
    }

    private companion object {
        private const val OVERLAY_ORDER: Int = 50
    }
}
