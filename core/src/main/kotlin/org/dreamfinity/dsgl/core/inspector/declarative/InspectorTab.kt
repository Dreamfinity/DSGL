package org.dreamfinity.dsgl.core.inspector.declarative

internal enum class InspectorTab(
    val label: String,
    val placeholder: String,
) {
    Elements("Elements", "DOM tree, styles, and box model."),
    Components("Components", "Component tree, props, and hook state."),
    Profiler("Profiler", "Re-render highlights and render timings."),
}
