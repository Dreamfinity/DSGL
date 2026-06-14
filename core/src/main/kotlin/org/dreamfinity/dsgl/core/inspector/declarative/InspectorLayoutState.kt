package org.dreamfinity.dsgl.core.inspector.declarative

internal enum class InspectorSplitter { Tree, Details }

internal class InspectorLayoutState {
    var onChanged: (() -> Unit)? = null

    var treeRatio: Float = DEFAULT_TREE_RATIO
        set(value) {
            val clamped = value.coerceIn(MIN_RATIO, MAX_RATIO)
            if (clamped != field) {
                field = clamped
                onChanged?.invoke()
            }
        }

    var detailsBoxRatio: Float = DEFAULT_BOX_RATIO
        set(value) {
            val clamped = value.coerceIn(MIN_RATIO, MAX_RATIO)
            if (clamped != field) {
                field = clamped
                onChanged?.invoke()
            }
        }

    var activeSplitter: InspectorSplitter? = null
        private set

    val dragging: Boolean
        get() = activeSplitter != null

    fun beginDrag(splitter: InspectorSplitter) {
        activeSplitter = splitter
    }

    fun endDrag() {
        activeSplitter = null
    }

    private companion object {
        const val MIN_RATIO: Float = 0.2f
        const val MAX_RATIO: Float = 0.8f
        const val DEFAULT_TREE_RATIO: Float = 0.45f
        const val DEFAULT_BOX_RATIO: Float = 0.5f
    }
}
