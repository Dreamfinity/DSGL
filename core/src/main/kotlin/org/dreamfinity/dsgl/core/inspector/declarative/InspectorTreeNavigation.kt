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

internal fun resolveNodeByPath(root: DOMNode, path: String?): DOMNode? {
    if (path == null) return null
    if (path.isEmpty()) return root
    var current = root
    for (token in path.split('/')) {
        val index = token.toIntOrNull() ?: return null
        current = current.children.getOrNull(index) ?: return null
    }
    return current
}

internal fun pathFromNode(root: DOMNode, target: DOMNode): String? {
    if (root === target) return ""
    return searchNodePath(root, target, "")
}

private fun searchNodePath(node: DOMNode, target: DOMNode, prefix: String): String? {
    node.children.forEachIndexed { index, child ->
        val childPath = if (prefix.isEmpty()) index.toString() else "$prefix/$index"
        if (child === target) return childPath
        searchNodePath(child, target, childPath)?.let { return it }
    }
    return null
}

internal fun ancestorPathsToReveal(path: String): Set<String> {
    val tokens = path.split('/').filter { it.isNotEmpty() }
    val result = LinkedHashSet<String>()
    result.add("")
    var acc = ""
    for (index in 0 until tokens.size - 1) {
        acc = if (acc.isEmpty()) tokens[index] else "$acc/${tokens[index]}"
        result.add(acc)
    }
    return result
}
