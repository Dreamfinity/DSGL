package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode

/**
 * Separates a surface's root sentinel from the index path below it.
 *
 * A node path is `rootPath + indexPath`. The application root's `rootPath` is `""`, so its paths read exactly as they
 * always have (`""`, `"0"`, `"0/1"`); every other surface's ends in this separator (`"application-portal:"`). Index
 * paths contain only digits and `/`, so the first separator always splits a path cleanly - and a surface path can
 * never be mistaken for an application-root index path.
 */
internal const val SURFACE_PATH_SEPARATOR: Char = ':'

/** Splits a node path into its surface root sentinel and the index path below it. */
internal fun splitSurfacePath(path: String): Pair<String, String> {
    val separator = path.indexOf(SURFACE_PATH_SEPARATOR)
    if (separator < 0) return "" to path
    return path.substring(0, separator + 1) to path.substring(separator + 1)
}

/** The path of [parent]'s child at [segment]: directly after a root sentinel there is no `/`. */
internal fun childPath(parent: String, segment: String): String =
    if (parent.isEmpty() || parent.last() == SURFACE_PATH_SEPARATOR) "$parent$segment" else "$parent/$segment"

internal fun visibleTreeRows(root: DOMNode, expandedPaths: Set<String>, rootPath: String = ""): List<VisibleTreeRow> {
    val rows = ArrayList<VisibleTreeRow>()
    collectVisibleRows(root, rootPath, 0, expandedPaths, rows)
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
            collectVisibleRows(child, childPath(path, index.toString()), depth + 1, expandedPaths, out)
        }
    }
}

internal fun stepSelection(paths: List<String>, current: String?, delta: Int): String? {
    if (paths.isEmpty()) return current
    val index = paths.indexOf(current)
    val next = if (index < 0) 0 else (index + delta).coerceIn(0, paths.lastIndex)
    return paths[next]
}

/** Resolves an *index* path below [root]. A surface-prefixed path never resolves here: its first token is not a number. */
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

internal fun pathFromNode(root: DOMNode, target: DOMNode, rootPath: String = ""): String? {
    if (root === target) return rootPath
    return searchNodePath(root, target, rootPath)
}

private fun searchNodePath(node: DOMNode, target: DOMNode, prefix: String): String? {
    node.children.forEachIndexed { index, child ->
        val path = childPath(prefix, index.toString())
        if (child === target) return path
        searchNodePath(child, target, path)?.let { return it }
    }
    return null
}

/** The rows that must be expanded to show [path]: its surface root and every proper ancestor below it. */
internal fun ancestorPathsToReveal(path: String): Set<String> {
    val (rootPath, indexPath) = splitSurfacePath(path)
    val tokens = indexPath.split('/').filter { it.isNotEmpty() }
    val result = LinkedHashSet<String>()
    result.add(rootPath)
    var acc = rootPath
    for (index in 0 until tokens.size - 1) {
        acc = childPath(acc, tokens[index])
        result.add(acc)
    }
    return result
}
