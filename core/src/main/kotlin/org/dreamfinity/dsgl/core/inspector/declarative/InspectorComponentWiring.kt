package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.hooks.ComponentInstanceId
import org.dreamfinity.dsgl.core.inspector.InspectorGeometrySupport

/*
 * The component -> DOM reverse bridge. Every DOM node carries its owning component
 * (DOMNode.ownerComponent, stamped in UiScope.add); these helpers walk the live application tree to answer
 * "which on-screen region does this component render?" for the Components tab's element wiring. Ownership is
 * matched structurally via ComponentInstanceId.isSameOrDescendantOf (a node owned by a descendant component
 * still belongs to the region), never by string-prefixing the debug path.
 */

/** The union of the used border rects of every DOM node owned by [componentId] or a descendant, or null. */
internal fun componentOwnedUnionRect(root: DOMNode, componentId: ComponentInstanceId): Rect? {
    var union: Rect? = null
    forEachOwnedNode(root, componentId) { node ->
        val border = InspectorGeometrySupport.computeHighlightBoxes(node).border
        if (border.width > 0 && border.height > 0) {
            union = union?.let { unionRect(it, border) } ?: border
        }
    }
    return union
}

/** The shallowest (pre-order) DOM node owned by [componentId] or a descendant, used to reveal it in Elements. */
internal fun primaryOwnedNode(root: DOMNode, componentId: ComponentInstanceId): DOMNode? {
    if (isOwnedBy(root, componentId)) return root
    root.children.forEach { child ->
        primaryOwnedNode(child, componentId)?.let { return it }
    }
    return null
}

/** [componentOwnedUnionRect] across every tree: a component can render into the application root and a portal. */
internal fun componentOwnedUnionRect(trees: List<InspectedTree>, componentId: ComponentInstanceId): Rect? {
    var union: Rect? = null
    trees.forEach { tree ->
        componentOwnedUnionRect(tree.root, componentId)?.let { rect ->
            union =
                union?.let { unionRect(it, rect) } ?: rect
        }
    }
    return union
}

/** [primaryOwnedNode] across every tree, with its path. Trees are in display order, so the application root wins. */
internal fun primaryOwnedInspectedNode(trees: List<InspectedTree>, componentId: ComponentInstanceId): InspectedNode? =
    trees.firstNotNullOfOrNull { tree ->
        val owned = primaryOwnedNode(tree.root, componentId)
        owned?.let { node -> pathFromNode(tree.root, node, tree.rootPath)?.let { InspectedNode(it, node) } }
    }

private fun forEachOwnedNode(node: DOMNode, componentId: ComponentInstanceId, action: (DOMNode) -> Unit) {
    if (isOwnedBy(node, componentId)) action(node)
    node.children.forEach { child -> forEachOwnedNode(child, componentId, action) }
}

private fun isOwnedBy(node: DOMNode, componentId: ComponentInstanceId): Boolean =
    node.ownerComponent?.isSameOrDescendantOf(componentId) == true

private fun unionRect(a: Rect, b: Rect): Rect {
    val x = minOf(a.x, b.x)
    val y = minOf(a.y, b.y)
    val right = maxOf(a.x + a.width, b.x + b.width)
    val bottom = maxOf(a.y + a.height, b.y + b.height)
    return Rect(x, y, right - x, bottom - y)
}
