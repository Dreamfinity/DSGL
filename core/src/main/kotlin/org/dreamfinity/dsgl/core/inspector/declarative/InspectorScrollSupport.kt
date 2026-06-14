package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode

internal fun findNodeByKey(root: DOMNode, key: Any?): DOMNode? {
    if (root.key == key) return root
    root.children.forEach { child ->
        findNodeByKey(child, key)?.let { return it }
    }
    return null
}

internal fun scrollOffsetToReveal(
    rowTop: Int,
    rowHeight: Int,
    viewportTop: Int,
    viewportHeight: Int,
    currentScrollY: Int,
    maxScrollY: Int,
): Int {
    val rowInContent = rowTop - viewportTop + currentScrollY
    val target =
        when {
            rowInContent < currentScrollY -> rowInContent
            rowInContent + rowHeight > currentScrollY + viewportHeight -> rowInContent + rowHeight - viewportHeight
            else -> currentScrollY
        }
    return target.coerceIn(0, maxScrollY.coerceAtLeast(0))
}
