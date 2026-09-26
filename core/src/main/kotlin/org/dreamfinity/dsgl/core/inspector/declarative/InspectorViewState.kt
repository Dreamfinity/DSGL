package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.hooks.ComponentInstanceId

internal class InspectorViewState {
    var onChanged: (() -> Unit)? = null

    var activeTab: InspectorTab = InspectorTab.Elements
        set(value) {
            if (value != field) {
                field = value
                hoveredPath = null
                onChanged?.invoke()
            }
        }

    var detailsTab: InspectorDetailsTab = InspectorDetailsTab.Styles
        set(value) {
            if (value != field) {
                field = value
                onChanged?.invoke()
            }
        }

    var computedFilter: String = ""
        set(value) {
            if (value != field) {
                field = value
                onChanged?.invoke()
            }
        }

    var computedShowAll: Boolean = false
        set(value) {
            if (value != field) {
                field = value
                onChanged?.invoke()
            }
        }

    /** Whether the Components tab lists the frames DSGL's own hooks open; off, their children move up a level. */
    var showFrameworkComponents: Boolean = false
        set(value) {
            if (value != field) {
                field = value
                onChanged?.invoke()
            }
        }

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

    var componentExpandedPaths: Set<String> = setOf(ROOT_COMPONENT_PATH)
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

    /**
     * A selection the Elements tree should scroll into view. It stays pending until that row has been built and laid
     * out: a pick or a reveal expands collapsed ancestors, so the row only exists after the next rebuild. Dropped once
     * the selection moves elsewhere.
     */
    var scrollTargetPath: String? = null

    var selectedComponentId: ComponentInstanceId? = null

    fun selectComponent(path: String?, id: ComponentInstanceId?) {
        selectedComponentId = id
        selectedComponentPath = path
    }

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

    fun toggleComponentExpanded(path: String) {
        componentExpandedPaths =
            if (path in componentExpandedPaths) componentExpandedPaths - path else componentExpandedPaths + path
    }

    private companion object {
        const val ROOT_COMPONENT_PATH: String = "root"
    }
}
