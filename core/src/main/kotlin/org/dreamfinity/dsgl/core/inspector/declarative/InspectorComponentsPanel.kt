package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.dsl.text
import org.dreamfinity.dsgl.core.hooks.ComponentSnapshot
import org.dreamfinity.dsgl.core.hooks.HookCellSnapshot
import org.dreamfinity.dsgl.core.style.AlignItems
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.Overflow
import org.dreamfinity.dsgl.core.style.TextWrap

internal fun UiScope.inspectorComponentsPanel(
    scene: InspectorScene,
    selectedComponentPath: String?,
    onSelectComponent: (String) -> Unit,
) {
    val components =
        scene.hookRuntime
            ?.inspectComponentTree()
            ?.components
    val selected = components?.firstOrNull { it.path == selectedComponentPath }
    div({
        key = "dsgl-inspector-components"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            flexGrow = 1f
            gap = SECTION_GAP.px
        }
    }) {
        componentTreePane(components, selectedComponentPath, onSelectComponent)
        componentDetailsPane(selected)
    }
}

private fun UiScope.componentTreePane(
    components: List<ComponentSnapshot>?,
    selectedPath: String?,
    onSelect: (String) -> Unit,
) {
    div({
        key = "dsgl-inspector-component-tree-pane"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = ROW_GAP.px
            flexGrow = TREE_GROW
            flexShrink = 1f
            flexBasis = 0.px
            overflow = Overflow.Auto
            padding = 4.px
        }
    }) {
        if (components.isNullOrEmpty()) {
            hint("dsgl-inspector-component-tree-empty", "No component runtime.")
        } else {
            components.forEach { component ->
                componentTreeRow(component, selectedPath, onSelect)
            }
        }
    }
}

private fun UiScope.componentTreeRow(component: ComponentSnapshot, selectedPath: String?, onSelect: (String) -> Unit) {
    val selected = component.path == selectedPath
    div({
        key = "comp-row:${component.path}"
        onMouseClick = { onSelect(component.path) }
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            alignItems = AlignItems.Center
            backgroundColor = if (selected) SELECTED_BG else ROW_BG
            padding(ROW_PAD_H.px, ROW_PAD_V.px)
        }
    }) {
        if (component.depth > 0) {
            div({
                key = "comp-ind:${component.path}"
                style = { width = (component.depth * INDENT_PX).px }
            })
        }
        text(component.label, {
            key = "comp-lbl:${component.path}"
            style = {
                color = if (selected) SELECTED_TEXT_COLOR else ROW_TEXT_COLOR
                fontSize = ROW_FONT.px
                textWrap = TextWrap.NoWrap
            }
        })
    }
}

private fun UiScope.componentDetailsPane(component: ComponentSnapshot?) {
    div({
        key = "dsgl-inspector-component-details"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = ROW_GAP.px
            flexGrow = DETAILS_GROW
            flexShrink = 1f
            flexBasis = 0.px
            overflow = Overflow.Auto
            padding = 4.px
        }
    }) {
        if (component == null) {
            hint("dsgl-inspector-component-details-empty", "Select a component to inspect its hooks.")
        } else {
            text(component.label, {
                key = "dsgl-inspector-component-header"
                style = {
                    color = HEADER_COLOR
                    fontSize = ROW_FONT.px
                    textWrap = TextWrap.NoWrap
                }
            })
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
private const val SECTION_GAP: Int = 8
private const val ROW_GAP: Int = 2
private const val ROW_FONT: Int = 24
private const val ROW_PAD_H: Int = 6
private const val ROW_PAD_V: Int = 2
private const val INDENT_PX: Int = 16
private const val HOOK_GAP: Int = 8
private const val TREE_GROW: Float = 0.4f
private const val DETAILS_GROW: Float = 0.6f
private const val ROW_BG: Int = 0x00000000
private const val SELECTED_BG: Int = 0xFF2E4A66.toInt()
private const val ROW_TEXT_COLOR: Int = 0xFFC2CEDB.toInt()
private const val SELECTED_TEXT_COLOR: Int = 0xFFFFFFFF.toInt()
private const val HINT_COLOR: Int = 0xFF8A98A8.toInt()
private const val HOOK_NAME_COLOR: Int = 0xFFC8D2DE.toInt()
private const val HOOK_VALUE_COLOR: Int = 0xFFE6EDF6.toInt()
private const val HOOK_KIND_COLOR: Int = 0xFF7E93A8.toInt()
private const val HEADER_COLOR: Int = 0xFFFFFFFF.toInt()
private const val SECTION_LABEL_COLOR: Int = 0xFF7E93A8.toInt()
