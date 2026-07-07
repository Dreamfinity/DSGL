package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.hooks.ComponentSnapshot

/**
 * Flattens the component snapshot into the rows currently visible in the Components tree, honouring the
 * expanded set. Nesting is reconstructed from [ComponentSnapshot.parentPath] (the runtime keeps a flat
 * map, not a real tree), mirroring the DOM-tree navigation in [visibleTreeRows]. Roots are components whose
 * parent is absent from the snapshot (true roots and orphans both surface here); a collapsed component's
 * descendants are hidden until it is expanded.
 */
internal fun visibleComponentRows(
    components: List<ComponentSnapshot>,
    expandedPaths: Set<String>,
): List<VisibleComponentRow> {
    val childrenByParent = LinkedHashMap<String?, MutableList<ComponentSnapshot>>()
    components.forEach { component ->
        childrenByParent.getOrPut(component.parentPath) { ArrayList() }.add(component)
    }
    val knownPaths = components.mapTo(HashSet()) { it.path }
    val visited = HashSet<String>()
    val rows = ArrayList<VisibleComponentRow>(components.size)
    components
        .filter { it.parentPath == null || it.parentPath !in knownPaths }
        .forEach { root -> appendVisibleRows(root, childrenByParent, expandedPaths, visited, rows) }
    return rows
}

private fun appendVisibleRows(
    component: ComponentSnapshot,
    childrenByParent: Map<String?, List<ComponentSnapshot>>,
    expandedPaths: Set<String>,
    visited: MutableSet<String>,
    out: MutableList<VisibleComponentRow>,
) {
    if (!visited.add(component.path)) return
    val children = childrenByParent[component.path].orEmpty()
    out.add(VisibleComponentRow(component, component.depth, children.isNotEmpty()))
    if (component.path in expandedPaths) {
        children.forEach { child -> appendVisibleRows(child, childrenByParent, expandedPaths, visited, out) }
    }
}

/**
 * The ancestor component paths that must be expanded for [path] to be visible, walking up the
 * [ComponentSnapshot.parentPath] chain (excludes [path] itself).
 */
internal fun ancestorComponentPaths(components: List<ComponentSnapshot>, path: String): Set<String> {
    val parentByPath = components.associate { it.path to it.parentPath }
    val result = LinkedHashSet<String>()
    var current = parentByPath[path]
    while (current != null && result.add(current)) {
        current = parentByPath[current]
    }
    return result
}
