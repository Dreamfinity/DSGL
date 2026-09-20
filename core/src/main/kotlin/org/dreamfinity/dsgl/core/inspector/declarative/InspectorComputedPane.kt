package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.dsl.text
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.TextWrap

/**
 * The Computed sub-tab.
 *
 * Deliberately empty for now: this task builds the sub-tab strip and the switch, while the row list - every property
 * including the ones sitting at their default, with a filter box - is the next task. The pane exists so the strip has
 * something real to switch to rather than a blank region.
 */
internal fun UiScope.inspectorComputedSection(node: DOMNode?) {
    div({
        key = "dsgl-inspector-computed"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = COMPUTED_ROW_GAP.px
        }
    }) {
        val message =
            if (node == null) {
                "Select a node to see its computed values."
            } else {
                "Computed values are not available yet."
            }
        text(message, {
            key = "dsgl-inspector-computed-empty"
            style = {
                color = COMPUTED_HINT_COLOR
                fontSize = COMPUTED_FONT.px
                textWrap = TextWrap.Wrap
            }
        })
    }
}

private const val COMPUTED_ROW_GAP: Int = 2
private const val COMPUTED_FONT: Int = 24
private const val COMPUTED_HINT_COLOR: Int = 0xFF8A98A8.toInt()
