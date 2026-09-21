package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.button
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.StyleProperty

internal fun UiScope.declarativeInspectorShell(
    scene: InspectorScene,
    viewState: InspectorViewState,
    layout: InspectorLayoutState,
    onOpenColorPicker: (StyleProperty) -> Unit,
) {
    val activeTab = viewState.activeTab
    div({
        key = INSPECTOR_TAB_BAR_KEY
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            flexShrink = 0f
            gap = TAB_GAP.px
        }
    }) {
        inspectorPickButton(viewState.pickActive) {
            val next = !viewState.pickActive
            viewState.pickActive = next
            if (!next) viewState.hoveredPath = null
        }
        InspectorTab.entries.forEach { tab ->
            inspectorTabButton(tab, selected = tab == activeTab) { viewState.activeTab = tab }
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
                    onSelect = { selectElementAndSyncComponent(scene, viewState, it) },
                    onToggle = { viewState.toggleExpanded(it) },
                    onHover = { viewState.hoveredPath = it },
                    onOpenColorPicker = onOpenColorPicker,
                    layout = layout,
                    detailsTab =
                        DetailsTabContext(
                            selected = viewState.detailsTab,
                            onSelect = { selectDetailsTab(viewState, it) },
                            computed =
                                ComputedPaneContext(
                                    filter = viewState.computedFilter,
                                    showAll = viewState.computedShowAll,
                                    onFilterChange = { viewState.computedFilter = it },
                                    onShowAllChange = { viewState.computedShowAll = it },
                                ),
                        ),
                )
            InspectorTab.Components ->
                inspectorComponentsPanel(
                    scene = scene,
                    selectedComponentPath = viewState.selectedComponentPath,
                    expandedComponentPaths = viewState.componentExpandedPaths,
                    onSelectComponent = { viewState.selectComponent(it.path, it.instanceId) },
                    onToggleComponent = { viewState.toggleComponentExpanded(it) },
                    onRevealElements = { revealComponentInElements(scene, viewState, it) },
                )
            InspectorTab.Profiler ->
                inspectorProfilerPanel(scene)
        }
    }
}

/**
 * Switches the details sub-tab, dropping focus first when it sits in the pane about to be replaced.
 *
 * The Computed filter is the inspector's first focusable node inside a swappable pane, and a sub-tab button is not
 * focusable - `resolveFocusable` walks upward and finds nothing, so clicking one leaves focus where it was. Without
 * this, switching away detaches the input while `FocusManager` still points at it, and keystrokes go nowhere.
 *
 * Scoped on purpose. The general fix is to drive `FocusManager.retainFocus(root, updateRootReference = false)` for
 * the System domain, which is never done today; unguarded that would steal focus from application inputs on every
 * inspector rebuild, so it needs its own task.
 */
internal fun selectDetailsTab(viewState: InspectorViewState, tab: InspectorDetailsTab) {
    if (tab != viewState.detailsTab && focusIsInsideDetailsPane()) {
        FocusManager.clearFocus()
    }
    viewState.detailsTab = tab
}

private fun focusIsInsideDetailsPane(): Boolean {
    var current: DOMNode? = FocusManager.focusedNode()
    while (current != null) {
        if (current.key == DETAILS_PANE_KEY) return true
        current = current.parent
    }
    return false
}

private fun UiScope.inspectorPickButton(armed: Boolean, onToggle: () -> Unit) {
    button(PICK_LABEL, {
        key = "dsgl-inspector-pick"
        id = "dsgl-inspector-pick"
        style = {
            flexShrink = 0f
            backgroundColor = if (armed) PICK_ARMED_BG else TAB_INACTIVE_BG
            color = if (armed) TAB_ACTIVE_TEXT else TAB_INACTIVE_TEXT
            border {
                width = 1.px
                color = if (armed) PICK_ARMED_BORDER else TAB_INACTIVE_BORDER
            }
            fontSize = TAB_FONT.px
            padding(TAB_PADDING_H.px, TAB_PADDING_V.px)
        }
    }) {
        onClick { onToggle() }
    }
}

/**
 * The `Styles | Computed` strip inside the details column.
 *
 * Lives here rather than beside the details column because the whole tab palette below is file-private; sharing it
 * keeps one definition of what an inspector tab looks like. Built from [button] so it is reachable through real
 * hit-testing, exactly like the top-level bar.
 */
internal fun UiScope.inspectorSubTabStrip(context: DetailsTabContext) {
    div({
        key = "dsgl-inspector-subtab-bar"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            flexShrink = 0f
            gap = TAB_GAP.px
            padding = SUBTAB_PADDING.px
        }
    }) {
        InspectorDetailsTab.entries.forEach { tab ->
            inspectorSubTabButton(tab, selected = tab == context.selected) { context.onSelect(tab) }
        }
    }
}

private fun UiScope.inspectorSubTabButton(tab: InspectorDetailsTab, selected: Boolean, onSelect: () -> Unit) {
    button(tab.label, {
        key = "dsgl-inspector-subtab-${tab.name.lowercase()}"
        id = "dsgl-inspector-subtab-${tab.name.lowercase()}"
        style = {
            flexShrink = 0f
            backgroundColor = if (selected) TAB_ACTIVE_BG else TAB_INACTIVE_BG
            color = if (selected) TAB_ACTIVE_TEXT else TAB_INACTIVE_TEXT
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

private fun UiScope.inspectorTabButton(tab: InspectorTab, selected: Boolean, onSelect: () -> Unit) {
    button(tab.label, {
        key = "dsgl-inspector-tab-${tab.name.lowercase()}"
        id = "dsgl-inspector-tab-${tab.name.lowercase()}"
        style = {
            flexShrink = 0f
            backgroundColor = if (selected) TAB_ACTIVE_BG else TAB_INACTIVE_BG
            color = if (selected) TAB_ACTIVE_TEXT else TAB_INACTIVE_TEXT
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

internal const val INSPECTOR_TAB_BAR_KEY: String = "dsgl-inspector-tabbar"
private const val TAB_GAP: Int = 4
private const val TAB_FONT: Int = 24
private const val TAB_PADDING_H: Int = 8
private const val TAB_PADDING_V: Int = 4
private const val CONTENT_GAP: Int = 4
private const val SUBTAB_PADDING: Int = 4
internal const val DETAILS_PANE_KEY: String = "dsgl-inspector-details-pane"
private const val TAB_ACTIVE_BG: Int = 0xFF2E3A49.toInt()
private const val TAB_INACTIVE_BG: Int = 0xFF1B2531.toInt()
private const val TAB_ACTIVE_BORDER: Int = 0xFF5E738C.toInt()
private const val TAB_INACTIVE_BORDER: Int = 0xFF3F4A57.toInt()
private const val TAB_ACTIVE_TEXT: Int = 0xFFE6EDF6.toInt()
private const val TAB_INACTIVE_TEXT: Int = 0xFF9FB0C2.toInt()
private const val PICK_LABEL: String = "pick"
private const val PICK_ARMED_BG: Int = 0xFF3D6A8C.toInt()
private const val PICK_ARMED_BORDER: Int = 0xFF5E9BD6.toInt()
