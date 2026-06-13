package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode

internal fun visibleTreeRows(root: DOMNode, expandedPaths: Set<String>): List<VisibleTreeRow> {
    val rows = ArrayList<VisibleTreeRow>()
    collectVisibleRows(root, "", 0, expandedPaths, rows)
    return rows
}

private fun collectVisibleRows(
    node: DOMNode,
    path: String,
    depth: Int,
    expandedPaths: Set<String>,
    out: MutableList<VisibleTreeRow>,
) {
    out.add(VisibleTreeRow(path, node, depth))
    if (path in expandedPaths) {
        node.children.forEachIndexed { index, child ->
            val childPath = if (path.isEmpty()) index.toString() else "$path/$index"
            collectVisibleRows(child, childPath, depth + 1, expandedPaths, out)
        }
    }
}

internal fun stepSelection(paths: List<String>, current: String?, delta: Int): String? {
    if (paths.isEmpty()) return current
    val index = paths.indexOf(current)
    val next = if (index < 0) 0 else (index + delta).coerceIn(0, paths.lastIndex)
    return paths[next]
}
