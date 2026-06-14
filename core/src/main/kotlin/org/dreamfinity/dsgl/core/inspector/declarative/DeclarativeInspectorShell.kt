package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.button
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.dsl.text
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.TextWrap

internal fun UiScope.declarativeInspectorShell(
    scene: InspectorScene,
    viewState: InspectorViewState,
    layout: InspectorLayoutState,
) {
    var activeTab by useState(InspectorTab.Elements)
    div({
        key = "dsgl-inspector-tabbar"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            gap = TAB_GAP.px
        }
    }) {
        InspectorTab.entries.forEach { tab ->
            inspectorTabButton(tab, selected = tab == activeTab) { activeTab = tab }
        }
    }
    div({
        key = "dsgl-inspector-tab-content"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            flexGrow = 1f
            minHeight = 0.px
            gap = CONTENT_GAP.px
        }
    }) {
        when (activeTab) {
            InspectorTab.Elements ->
                inspectorElementsPanel(
                    scene = scene,
                    selectedPath = viewState.selectedPath,
                    expandedPaths = viewState.expandedPaths,
                    onSelect = { viewState.selectedPath = it },
                    onToggle = { viewState.toggleExpanded(it) },
                    layout = layout,
                )
            InspectorTab.Components ->
                inspectorComponentsPanel(
                    scene = scene,
                    selectedComponentPath = viewState.selectedComponentPath,
                    onSelectComponent = { viewState.selectedComponentPath = it },
                )
            InspectorTab.Profiler ->
                text(activeTab.placeholder, {
                    key = "dsgl-inspector-tab-content-text"
                    style = {
                        color = CONTENT_TEXT_COLOR
                        fontSize = CONTENT_FONT.px
                        textWrap = TextWrap.Wrap
                    }
                })
        }
    }
}

private fun UiScope.inspectorTabButton(tab: InspectorTab, selected: Boolean, onSelect: () -> Unit) {
    button(tab.label, {
        key = "dsgl-inspector-tab-${tab.name.lowercase()}"
        id = "dsgl-inspector-tab-${tab.name.lowercase()}"
        style = {
            backgroundColor = if (selected) TAB_ACTIVE_BG else TAB_INACTIVE_BG
            color = if (selected) TAB_ACTIVE_TEXT else TAB_INACTIVE_TEXT
            color
            border {
                width = 1.px
                color = if (selected) TAB_ACTIVE_BORDER else TAB_INACTIVE_BORDER
            }
            fontSize = TAB_FONT.px
            padding(TAB_PADDING_H.px, TAB_PADDING_V.px)
        }
    }) {
        onClick { onSelect() }
    }
}

private const val TAB_GAP: Int = 4
private const val TAB_FONT: Int = 24
private const val TAB_PADDING_H: Int = 8
private const val TAB_PADDING_V: Int = 4
private const val CONTENT_GAP: Int = 4
private const val CONTENT_FONT: Int = 24
private const val TAB_ACTIVE_BG: Int = 0xFF2E3A49.toInt()
private const val TAB_INACTIVE_BG: Int = 0xFF1B2531.toInt()
private const val TAB_ACTIVE_BORDER: Int = 0xFF5E738C.toInt()
private const val TAB_INACTIVE_BORDER: Int = 0xFF3F4A57.toInt()
private const val TAB_ACTIVE_TEXT: Int = 0xFFE6EDF6.toInt()
private const val TAB_INACTIVE_TEXT: Int = 0xFF9FB0C2.toInt()
private const val CONTENT_TEXT_COLOR: Int = 0xFFB9C6D6.toInt()
