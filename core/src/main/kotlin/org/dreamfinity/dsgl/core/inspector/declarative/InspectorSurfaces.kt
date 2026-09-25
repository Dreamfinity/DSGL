package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.event.collectHoverChain
import org.dreamfinity.dsgl.core.inspector.InspectorPresentationSupport
import org.dreamfinity.dsgl.core.portal.InspectedSurfaceRoot
import org.dreamfinity.dsgl.core.portal.ScreenDomainSurface
import org.dreamfinity.dsgl.core.portal.ScreenDomainSurfaces

/** `""` for the application root, so its paths are unchanged; `"<domain>-<role>:"` for every other surface. */
internal fun surfaceRootPath(surface: ScreenDomainSurface): String {
    if (surface == ScreenDomainSurfaces.ApplicationRoot) return ""
    return "${surface.domain.name.lowercase()}-${surface.role.name.lowercase()}$SURFACE_PATH_SEPARATOR"
}

/** The application root first, then the other surfaces bottom-up, in paint order. */
internal fun inspectedTrees(appRoot: DOMNode?, surfaces: List<InspectedSurfaceRoot>): List<InspectedTree> {
    val trees = ArrayList<InspectedTree>(1 + surfaces.size)
    appRoot?.let { trees.add(InspectedTree(ScreenDomainSurfaces.ApplicationRoot, it)) }
    surfaces
        .sortedBy { ScreenDomainSurfaces.paintOrder.indexOf(it.surface) }
        .forEach { trees.add(InspectedTree(it.surface, it.root)) }
    return trees
}

/** Resolves a node path in whichever tree its root sentinel names. An unknown surface resolves to nothing. */
internal fun resolveInspectedPath(trees: List<InspectedTree>, path: String?): DOMNode? {
    if (path == null) return null
    val (rootPath, indexPath) = splitSurfacePath(path)
    val tree = trees.firstOrNull { it.rootPath == rootPath } ?: return null
    return resolveNodeByPath(tree.root, indexPath)
}

/**
 * The topmost content node under a point, across every tree, with its path.
 *
 * Trees are asked in input-priority order - the surface that would receive a press first is asked first - so an
 * open modal wins over the application node behind it. Scaffold nodes are transparent: the pick sees through them to
 * the content they hold, or on to the surface below.
 */
internal fun pickInspectedNode(trees: List<InspectedTree>, x: Int, y: Int): InspectedNode? =
    trees
        .sortedBy { ScreenDomainSurfaces.inputPriority.indexOf(it.surface) }
        .firstNotNullOfOrNull { tree ->
            val hit = collectHoverChain(tree.root, x, y) { !it.isSurfaceScaffold }.lastOrNull()
            hit?.let { node -> pathFromNode(tree.root, node, tree.rootPath)?.let { InspectedNode(it, node) } }
        }

/** The rows of every tree, in order - so keyboard stepping runs from the application root into the other surfaces. */
internal fun inspectedTreeRows(trees: List<InspectedTree>, expandedPaths: Set<String>): List<VisibleTreeRow> =
    trees.flatMap { visibleTreeRows(it.root, expandedPaths, it.rootPath) }

/** A surface root reads as its surface - `[application-portal]` - everywhere else the node's own label. */
internal fun inspectorRowLabel(path: String, node: DOMNode): String {
    val (rootPath, indexPath) = splitSurfacePath(path)
    if (rootPath.isEmpty() || indexPath.isNotEmpty()) return InspectorPresentationSupport.nodeLabel(node)
    return "[${rootPath.dropLast(1)}]"
}

/**
 * Each surface root followed by its direct children, compared by identity to notice a surface changing shape.
 *
 * The inspector otherwise rebuilds only when the application root's layout changes. A modal mounting or unmounting,
 * or the floating window opening, changes the application portal's direct children without necessarily touching that.
 */
internal fun surfaceShapeOf(surfaces: List<InspectedSurfaceRoot>): List<DOMNode> =
    surfaces.flatMap { listOf(it.root) + it.root.children }

/** Whether [surfaces] still have [shape], checked in place: this runs every frame, so it allocates nothing. */
internal fun surfaceShapeMatches(surfaces: List<InspectedSurfaceRoot>, shape: List<DOMNode>): Boolean {
    var index = 0
    for (surfaceIndex in surfaces.indices) {
        val root = surfaces[surfaceIndex].root
        if (shape.getOrNull(index++) !== root) return false
        for (childIndex in root.children.indices) {
            if (shape.getOrNull(index++) !== root.children[childIndex]) return false
        }
    }
    return index == shape.size
}
