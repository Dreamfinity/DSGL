package org.dreamfinity.dsgl.core.inspector.declarative

internal enum class InspectorDetailsTab(
    val label: String,
) {
    Styles("Styles"),
    Computed("Computed"),
}

/**
 * The details column's sub-tab selection and its setter, bundled the way [TreeRowContext] bundles the tree-row
 * callbacks - passing the two separately would take `inspectorElementsPanel` to detekt's ten-parameter threshold.
 */
internal class DetailsTabContext(
    val selected: InspectorDetailsTab,
    val onSelect: (InspectorDetailsTab) -> Unit,
)
