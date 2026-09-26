package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.button
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.dsl.text
import org.dreamfinity.dsgl.core.dsl.toggle
import org.dreamfinity.dsgl.core.hooks.ComponentSnapshot
import org.dreamfinity.dsgl.core.hooks.HookCellSnapshot
import org.dreamfinity.dsgl.core.hooks.hideFrameworkComponents
import org.dreamfinity.dsgl.core.style.AlignItems
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.JustifyContent
import org.dreamfinity.dsgl.core.style.Overflow
import org.dreamfinity.dsgl.core.style.TextWrap

internal fun UiScope.inspectorComponentsPanel(
    scene: InspectorScene,
    selectedComponentPath: String?,
    expandedComponentPaths: Set<String>,
    onSelectComponent: (ComponentSnapshot) -> Unit,
    onToggleComponent: (String) -> Unit,
    onRevealElements: (ComponentSnapshot) -> Unit,
    showFramework: Boolean = false,
    onShowFrameworkChange: (Boolean) -> Unit = {},
) {
    val components =
        scene.hookRuntime
            ?.inspectComponentTree()
            ?.components
            ?.let { all -> if (showFramework) all else hideFrameworkComponents(all) }
    val selected = components?.firstOrNull { it.path == selectedComponentPath }
    div({
        key = "dsgl-inspector-components"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            flexGrow = 1f
            minHeight = 0.px
            gap = SECTION_GAP.px
        }
    }) {
        div({
            key = "dsgl-inspector-component-tree-column"
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Column
                gap = ROW_GAP.px
                flexGrow = TREE_GROW
                flexShrink = 1f
                flexBasis = 0.px
                minHeight = 0.px
            }
        }) {
            frameworkToggleRow(showFramework, onShowFrameworkChange)
            componentTreePane(
                components,
                expandedComponentPaths,
                selectedComponentPath,
                onSelectComponent,
                onToggleComponent,
            )
        }
        componentDetailsPane(selected, onRevealElements)
    }
}

/**
 * Shows or hides the DSGL frames. Hiding them while one is selected moves the selection to the nearest row still shown,
 * so the tab keeps a selection it can display.
 */
internal fun showFrameworkComponents(scene: InspectorScene, viewState: InspectorViewState, show: Boolean) {
    viewState.showFrameworkComponents = show
    if (show) return
    val components =
        scene.hookRuntime
            ?.inspectComponentTree()
            ?.components ?: return
    val byPath = components.associateBy { it.path }
    var selected = byPath[viewState.selectedComponentPath] ?: return
    while (selected.framework) {
        selected = byPath[selected.parentPath] ?: return viewState.selectComponent(null, null)
    }
    viewState.selectComponent(selected.path, selected.instanceId)
}

private fun UiScope.frameworkToggleRow(showFramework: Boolean, onChange: (Boolean) -> Unit) {
    div({
        key = "dsgl-inspector-components-toolbar"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            alignItems = AlignItems.Center
            flexShrink = 0f
            gap = ROW_INNER_GAP.px
        }
    }) {
        toggle({
            key = "dsgl-inspector-components-framework"
            checked = showFramework
            onValueChange = { event -> onChange(event.parsedValue as? Boolean ?: false) }
        })
        text(FRAMEWORK_TOGGLE_LABEL, {
            key = "dsgl-inspector-components-framework-label"
            style = {
                color = HINT_COLOR
                fontSize = BADGE_FONT.px
                textWrap = TextWrap.NoWrap
            }
        })
    }
}

private fun UiScope.componentTreePane(
    components: List<ComponentSnapshot>?,
    expandedPaths: Set<String>,
    selectedPath: String?,
    onSelect: (ComponentSnapshot) -> Unit,
    onToggle: (String) -> Unit,
) {
    div({
        key = "dsgl-inspector-component-tree-pane"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            alignItems = AlignItems.Start
            gap = ROW_GAP.px
            flexGrow = 1f
            flexShrink = 1f
            flexBasis = 0.px
            minHeight = 0.px
            overflow = Overflow.Auto
            padding = 4.px
        }
    }) {
        if (components.isNullOrEmpty()) {
            hint("dsgl-inspector-component-tree-empty", "No component runtime.")
        } else {
            visibleComponentRows(components, expandedPaths).forEach { row ->
                componentTreeRow(row, expandedPaths, selectedPath, onSelect, onToggle)
            }
        }
    }
}

private fun UiScope.componentTreeRow(
    row: VisibleComponentRow,
    expandedPaths: Set<String>,
    selectedPath: String?,
    onSelect: (ComponentSnapshot) -> Unit,
    onToggle: (String) -> Unit,
) {
    val component = row.component
    val selected = component.path == selectedPath
    val expanded = component.path in expandedPaths
    div({
        key = "comp-row:${component.path}"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            alignItems = AlignItems.Center
            gap = ROW_INNER_GAP.px
            minWidth = 100.percent
        }
    }) {
        if (row.depth > 0) {
            div({
                key = "comp-ind:${component.path}"
                style = {
                    width = (row.depth * INDENT_PX).px
                    flexShrink = 0f
                }
            })
        }
        componentTwisty(row, expanded, onToggle)
        div({
            key = "comp-lbl:${component.path}"
            onMouseClick = { onSelect(component) }
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                alignItems = AlignItems.Center
                flexGrow = 1f
                flexShrink = 0f
                gap = ROW_INNER_GAP.px
                backgroundColor = if (selected) SELECTED_BG else ROW_BG
                padding(ROW_PAD_H.px, ROW_PAD_V.px)
            }
        }) {
            text(component.label, {
                key = "comp-lbltxt:${component.path}"
                style = {
                    color = if (selected) SELECTED_TEXT_COLOR else ROW_TEXT_COLOR
                    fontSize = ROW_FONT.px
                    textWrap = TextWrap.NoWrap
                }
            })
            componentBadge(component)
        }
    }
}

/** A dim tag after the label: `dsgl` for a frame DSGL's own hooks opened, `inferred` for a stack-walked one. */
private fun UiScope.componentBadge(component: ComponentSnapshot) {
    val badge =
        when {
            component.framework -> FRAMEWORK_BADGE
            component.inferred -> INFERRED_BADGE
            else -> return
        }
    text(badge, {
        key = "comp-badge:${component.path}"
        style = {
            color = BADGE_COLOR
            fontSize = BADGE_FONT.px
            textWrap = TextWrap.NoWrap
        }
    })
}

private fun UiScope.componentTwisty(row: VisibleComponentRow, expanded: Boolean, onToggle: (String) -> Unit) {
    if (row.hasChildren) {
        button(if (expanded) EXPANDED_GLYPH else COLLAPSED_GLYPH, {
            key = "comp-exp:${row.component.path}"
            style = {
                flexShrink = 0f
                backgroundColor = EXPANDER_BG
                color = ROW_TEXT_COLOR
                fontSize = ROW_FONT.px
                padding(EXPANDER_PAD_H.px, EXPANDER_PAD_V.px)
            }
        }) {
            onClick { onToggle(row.component.path) }
        }
    } else {
        div({
            key = "comp-twig:${row.component.path}"
            style = {
                width = TWISTY_PX.px
                flexShrink = 0f
            }
        })
    }
}

private fun UiScope.componentDetailsPane(component: ComponentSnapshot?, onRevealElements: (ComponentSnapshot) -> Unit) {
    div({
        key = "dsgl-inspector-component-details"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = ROW_GAP.px
            flexGrow = DETAILS_GROW
            flexShrink = 1f
            flexBasis = 0.px
            minHeight = 0.px
            overflow = Overflow.Auto
            padding = 4.px
        }
    }) {
        if (component == null) {
            hint("dsgl-inspector-component-details-empty", "Select a component to inspect its hooks.")
        } else {
            componentDetailsHeader(component, onRevealElements)
            text(HOOKS_SECTION_LABEL, {
                key = "dsgl-inspector-component-hooks-label"
                style = {
                    color = SECTION_LABEL_COLOR
                    fontSize = ROW_FONT.px
                    textWrap = TextWrap.NoWrap
                }
            })
            if (component.hooks.isEmpty()) {
                hint("dsgl-inspector-component-hooks-empty", "No hook state.")
            } else {
                component.hooks.forEach { hook -> hookRow(hook) }
            }
        }
    }
}

private fun UiScope.componentDetailsHeader(
    component: ComponentSnapshot,
    onRevealElements: (ComponentSnapshot) -> Unit,
) {
    div({
        key = "dsgl-inspector-component-header-row"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            alignItems = AlignItems.Center
            justifyContent = JustifyContent.SpaceBetween
            gap = HOOK_GAP.px
        }
    }) {
        text(component.label, {
            key = "dsgl-inspector-component-header"
            style = {
                color = HEADER_COLOR
                fontSize = ROW_FONT.px
                textWrap = TextWrap.NoWrap
            }
        })
        text("$RENDERS_LABEL ${component.renderCount}", {
            key = "dsgl-inspector-component-renders"
            style = {
                color = HINT_COLOR
                fontSize = BADGE_FONT.px
                textWrap = TextWrap.NoWrap
            }
        })
        button(REVEAL_LABEL, {
            key = "dsgl-inspector-component-reveal"
            style = {
                flexShrink = 0f
                backgroundColor = EXPANDER_BG
                color = ROW_TEXT_COLOR
                fontSize = ROW_FONT.px
                padding(EXPANDER_PAD_H.px, EXPANDER_PAD_V.px)
            }
        }) {
            onClick { onRevealElements(component) }
        }
    }
}

private fun UiScope.hookRow(hook: HookCellSnapshot) {
    div({
        key = "hook-row:${hook.name}"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            alignItems = AlignItems.Center
            gap = HOOK_GAP.px
        }
    }) {
        text(hook.name, {
            key = "hook-name:${hook.name}"
            style = {
                color = HOOK_NAME_COLOR
                fontSize = ROW_FONT.px
                textWrap = TextWrap.NoWrap
            }
        })
        text(hook.valuePreview, {
            key = "hook-value:${hook.name}"
            style = {
                color = HOOK_VALUE_COLOR
                fontSize = ROW_FONT.px
                textWrap = TextWrap.NoWrap
            }
        })
        text(hook.kind, {
            key = "hook-kind:${hook.name}"
            style = {
                color = HOOK_KIND_COLOR
                fontSize = ROW_FONT.px
                textWrap = TextWrap.NoWrap
            }
        })
    }
}

private fun UiScope.hint(nodeKey: String, message: String) {
    text(message, {
        key = nodeKey
        style = {
            color = HINT_COLOR
            fontSize = ROW_FONT.px
            textWrap = TextWrap.Wrap
        }
    })
}

private const val HOOKS_SECTION_LABEL: String = "hooks"
private const val FRAMEWORK_TOGGLE_LABEL: String = "DSGL frames"
private const val FRAMEWORK_BADGE: String = "dsgl"
private const val INFERRED_BADGE: String = "inferred"
private const val RENDERS_LABEL: String = "renders"
private const val BADGE_FONT: Int = 18
private const val BADGE_COLOR: Int = 0xFF7E93A8.toInt()
private const val REVEAL_LABEL: String = "elements"
private const val COLLAPSED_GLYPH: String = "+"
private const val EXPANDED_GLYPH: String = "-"
private const val SECTION_GAP: Int = 8
private const val ROW_GAP: Int = 2
private const val ROW_INNER_GAP: Int = 4
private const val ROW_FONT: Int = 24
private const val ROW_PAD_H: Int = 6
private const val ROW_PAD_V: Int = 2
private const val INDENT_PX: Int = 16
private const val TWISTY_PX: Int = 18
private const val EXPANDER_PAD_H: Int = 6
private const val EXPANDER_PAD_V: Int = 2
private const val HOOK_GAP: Int = 8
private const val TREE_GROW: Float = 0.4f
private const val DETAILS_GROW: Float = 0.6f
private const val ROW_BG: Int = 0x00000000
private const val EXPANDER_BG: Int = 0x33405A74
private const val SELECTED_BG: Int = 0xFF2E4A66.toInt()
private const val ROW_TEXT_COLOR: Int = 0xFFC2CEDB.toInt()
private const val SELECTED_TEXT_COLOR: Int = 0xFFFFFFFF.toInt()
private const val HINT_COLOR: Int = 0xFF8A98A8.toInt()
private const val HOOK_NAME_COLOR: Int = 0xFFC8D2DE.toInt()
private const val HOOK_VALUE_COLOR: Int = 0xFFE6EDF6.toInt()
private const val HOOK_KIND_COLOR: Int = 0xFF7E93A8.toInt()
private const val HEADER_COLOR: Int = 0xFFFFFFFF.toInt()
private const val SECTION_LABEL_COLOR: Int = 0xFF7E93A8.toInt()
