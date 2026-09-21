package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.elements.InputType
import org.dreamfinity.dsgl.core.dom.elements.SingleLineInputNode
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.dsl.input
import org.dreamfinity.dsgl.core.dsl.text
import org.dreamfinity.dsgl.core.dsl.toggle
import org.dreamfinity.dsgl.core.inspector.InspectorComputedStyleSupport
import org.dreamfinity.dsgl.core.inspector.InspectorEditorRegistry
import org.dreamfinity.dsgl.core.style.AlignItems
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.JustifyContent
import org.dreamfinity.dsgl.core.style.StyleEngine
import org.dreamfinity.dsgl.core.style.StyleInspection
import org.dreamfinity.dsgl.core.style.StyleProperty
import org.dreamfinity.dsgl.core.style.StyleSourceKind
import org.dreamfinity.dsgl.core.style.TextWrap

/**
 * Every property's final value, whether or not anything declared it.
 *
 * Read-only by decision #10: the swatch here renders a colour but, unlike the one in the Styles pane, does not open
 * the picker.
 */
internal fun UiScope.inspectorComputedSection(node: DOMNode?, state: ComputedPaneContext) {
    div({
        key = "dsgl-inspector-computed"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = COMPUTED_ROW_GAP.px
        }
    }) {
        if (node == null) {
            computedHint("dsgl-inspector-computed-empty", "Select a node to see its computed values.")
            return@div
        }
        computedControls(state)

        val rows = inspectorComputedRows(StyleEngine.inspect(node), state.filter, state.showAll)
        if (rows.isEmpty()) {
            computedHint("dsgl-inspector-computed-none", emptyRowsMessage(state))
        } else {
            rows.forEach { computedRow(it) }
        }
    }
}

/**
 * Sibling of `inspectorStyleRows` without its `Default` filter.
 *
 * `StyleEngine.inspect` pre-seeds every property at `Default`, so the whole list is already available - the only
 * decisions here are whether to keep at-default rows and whether the name matches the filter.
 */
internal fun inspectorComputedRows(
    inspection: StyleInspection,
    filter: String,
    showAll: Boolean,
): List<StyleRowEntry> {
    val needle = filter.trim().lowercase()
    return StyleProperty.entries.mapNotNull { property ->
        val kind = inspection.propertySources[property]?.kind ?: StyleSourceKind.Default
        when {
            !showAll && kind == StyleSourceKind.Default -> null
            needle.isNotEmpty() &&
                !property.key
                    .lowercase()
                    .contains(needle)
            -> null
            else -> {
                val display = InspectorComputedStyleSupport.displayFromComputed(inspection.computed, property)
                StyleRowEntry(
                    key = property.key,
                    value = display.text,
                    kind = kind,
                    property = property,
                    resolvedFrom = display.resolvedFrom,
                    source = inspection.propertySources[property]?.source,
                )
            }
        }
    }
}

private fun UiScope.computedControls(state: ComputedPaneContext) {
    div({
        key = "dsgl-inspector-computed-controls"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            alignItems = AlignItems.Center
            flexShrink = 0f
            gap = COMPUTED_CONTROL_GAP.px
        }
    }) {
        val filter =
            input(InputType.Text(value = state.filter, placeholder = "Filter"), {
                key = "dsgl-inspector-computed-filter"
                onInput = { event -> state.onFilterChange(event.parsedValue as? String ?: "") }
                style = {
                    backgroundColor = COMPUTED_FILTER_BG
                    color = COMPUTED_VALUE_COLOR
                    fontSize = COMPUTED_FONT.px
                }
            })
        (filter as? SingleLineInputNode)?.minContentWidth = COMPUTED_FILTER_MIN_WIDTH

        text("Non-default", {
            key = "dsgl-inspector-computed-showall-off-label"
            style = {
                color = COMPUTED_HINT_COLOR
                fontSize = COMPUTED_TAG_FONT.px
                textWrap = TextWrap.NoWrap
            }
        })
        toggle({
            key = "dsgl-inspector-computed-showall"
            checked = state.showAll
            onValueChange = { event -> state.onShowAllChange(event.parsedValue as? Boolean ?: false) }
        })
        text("All", {
            key = "dsgl-inspector-computed-showall-label"
            style = {
                color = COMPUTED_HINT_COLOR
                fontSize = COMPUTED_TAG_FONT.px
                textWrap = TextWrap.NoWrap
            }
        })
    }
}

private fun UiScope.computedRow(entry: StyleRowEntry) {
    div({
        key = "computed-row:${entry.key}"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            alignItems = AlignItems.Center
            justifyContent = JustifyContent.SpaceBetween
            gap = COMPUTED_ROW_INNER_GAP.px
            minWidth = COMPUTED_ROW_MIN_WIDTH.px
        }
    }) {
        div({
            key = "computed-name-group:${entry.key}"
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                alignItems = AlignItems.Center
                gap = COMPUTED_SWATCH_GAP.px
            }
        }) {
            text("${entry.key}: ${entry.value}", {
                key = "computed-name:${entry.key}"
                style = {
                    color = COMPUTED_VALUE_COLOR
                    fontSize = COMPUTED_FONT.px
                    textWrap = TextWrap.NoWrap
                }
            })
            if (InspectorEditorRegistry.isColorProperty(entry.property) && isSwatchableColor(entry.value)) {
                // Read-only: no onMouseClick, unlike the Styles pane's swatch.
                div({
                    key = "computed-swatch:${entry.key}"
                    style = {
                        width = COMPUTED_SWATCH_SIZE.px
                        height = COMPUTED_SWATCH_SIZE.px
                        flexShrink = 0f
                        backgroundColor = swatchColor(entry.value)
                        border {
                            width = 1.px
                            color = COMPUTED_SWATCH_BORDER
                        }
                    }
                })
            }
        }
        text(computedKindLabel(entry.kind), {
            key = "computed-kind:${entry.key}"
            style = {
                color = COMPUTED_HINT_COLOR
                fontSize = COMPUTED_TAG_FONT.px
                textWrap = TextWrap.NoWrap
            }
        })
    }
}

/**
 * Why the list came back empty.
 *
 * "No match" is wrong when no filter is set - with show-all off, a node that declares nothing simply has no
 * non-default rows, and the useful thing to say is how to see them.
 */
private fun emptyRowsMessage(state: ComputedPaneContext): String =
    when {
        state.filter.isNotBlank() -> "No property matches this filter."
        !state.showAll -> "Nothing is set on this node. Turn on \"all\" to see every computed value."
        else -> "No computed values."
    }

private fun UiScope.computedHint(nodeKey: String, message: String) {
    text(message, {
        key = nodeKey
        style = {
            color = COMPUTED_HINT_COLOR
            fontSize = COMPUTED_FONT.px
            textWrap = TextWrap.Wrap
        }
    })
}

private fun computedKindLabel(kind: StyleSourceKind): String =
    when (kind) {
        StyleSourceKind.Default -> "default"
        StyleSourceKind.Inherited -> "inherited"
        StyleSourceKind.Selector -> "css"
        StyleSourceKind.Inline -> "inline"
        StyleSourceKind.InspectorOverride -> "override"
    }

private const val COMPUTED_ROW_GAP: Int = 2
private const val COMPUTED_ROW_INNER_GAP: Int = 8
private const val COMPUTED_ROW_MIN_WIDTH: Int = 220
private const val COMPUTED_CONTROL_GAP: Int = 6
private const val COMPUTED_SWATCH_GAP: Int = 6
private const val COMPUTED_SWATCH_SIZE: Int = 16
private const val COMPUTED_FILTER_MIN_WIDTH: Int = 96
private const val COMPUTED_FONT: Int = 24
private const val COMPUTED_TAG_FONT: Int = 24
private const val COMPUTED_HINT_COLOR: Int = 0xFF8A98A8.toInt()
private const val COMPUTED_VALUE_COLOR: Int = 0xFFC2CEDB.toInt()
private const val COMPUTED_FILTER_BG: Int = 0xFF1B2531.toInt()
private const val COMPUTED_SWATCH_BORDER: Int = 0xFF0C0C0D.toInt()
