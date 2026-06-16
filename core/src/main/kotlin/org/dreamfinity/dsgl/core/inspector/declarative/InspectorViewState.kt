package org.dreamfinity.dsgl.core.inspector.declarative

internal class InspectorViewState {
    var onChanged: (() -> Unit)? = null

    var selectedPath: String? = null
        set(value) {
            if (value != field) {
                field = value
                onChanged?.invoke()
            }
        }

    var expandedPaths: Set<String> = setOf("")
        set(value) {
            if (value != field) {
                field = value
                onChanged?.invoke()
            }
        }

    var selectedComponentPath: String? = null
        set(value) {
            if (value != field) {
                field = value
                onChanged?.invoke()
            }
        }

    var pickActive: Boolean = false
        set(value) {
            if (value != field) {
                field = value
                onChanged?.invoke()
            }
        }

    var hoveredPath: String? = null

    fun toggleExpanded(path: String) {
        if (path in expandedPaths) collapse(path) else expand(path)
    }

    fun expand(path: String) {
        if (path !in expandedPaths) {
            expandedPaths = expandedPaths + path
        }
    }

    fun collapse(path: String) {
        if (path in expandedPaths) {
            expandedPaths = expandedPaths - path
        }
    }
}
