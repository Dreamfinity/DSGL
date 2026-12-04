package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.hooks.ComponentHookRuntime
import org.dreamfinity.dsgl.core.portal.InspectedSurfaceRoot

internal class InspectorScene {
    var root: DOMNode? = null
    var layoutRevision: Long = 0L
    var hookRuntime: ComponentHookRuntime? = null

    /** Entry-owned so an open edit survives the rebuilds that replace every field's handlers mid-edit. */
    val editSession: InspectorEditSession = InspectorEditSession()

    /** Surfaces besides the application root that the host offers for browsing. */
    var surfaces: List<InspectedSurfaceRoot> = emptyList()

    /** [surfaces]' shape at the last rebuild; see `surfaceShapeOf`. */
    var surfaceShape: List<DOMNode> = emptyList()

    /** The inspector override revision the readouts were last rebuilt for; see `refreshAfterOverrideEdit`. */
    var overridesRevision: Long = Long.MIN_VALUE

    /** Every tree the inspector browses, the application root first. */
    fun trees(): List<InspectedTree> = inspectedTrees(root, surfaces)
}
