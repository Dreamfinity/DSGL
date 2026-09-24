package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.elements.*
import org.dreamfinity.dsgl.core.dom.layout.*
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.inspector.*
import org.dreamfinity.dsgl.core.style.*

internal fun UiScope.inspectorElementsPanel(
    scene: InspectorScene,
    selectedPath: String?,
    expandedPaths: Set<String>,
    onSelect: (String) -> Unit,
    onToggle: (String) -> Unit,
    onHover: (String?) -> Unit,
    onOpenColorPicker: (StyleProperty) -> Unit,
    layout: InspectorLayoutState,
    detailsTab: DetailsTabContext,
) {
    val rowContext = TreeRowContext(selectedPath, expandedPaths, onSelect, onToggle, onHover)
    val selectedNode = scene.root?.let { resolveNodeByPath(it, selectedPath) }
    div({
        key = "dsgl-inspector-elements"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            flexGrow = 1f
            minHeight = 0.px
            gap = SECTION_GAP.px
        }
    }) {
        div({
            key = "dsgl-inspector-split-row"
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                flexGrow = 1f
                minHeight = 0.px
            }
        }) {
            div({
                key = "dsgl-inspector-tree-col"
                style = {
                    display = Display.Flex
                    flexDirection = FlexDirection.Column
                    flexGrow = layout.treeRatio
                    flexShrink = 1f
                    flexBasis = 0.px
                    padding = 4.px
                }
            }) {
                inspectorTreePane(scene, rowContext)
            }
            splitter("dsgl-inspector-splitter-h")
            inspectorDetailsColumn(selectedNode, layout, detailsTab, onOpenColorPicker, scene.editSession)
        }
        inspectorBreadcrumbs(scene, selectedPath, onSelect)
    }
}

/**
 * Box model on top, then the sub-tab strip, then whichever detail pane it selects.
 *
 * There is deliberately no ratio and no gutter here. The box model takes its natural height and scrolls when the
 * panel is short; the detail pane absorbs the rest. A resizable split would need a stored ratio and a cursor-to-ratio
 * conversion, and that conversion has to know how much space is actually divisible - which silently stops being true
 * the moment a fixed-height child like the strip is added.
 */
private fun UiScope.inspectorDetailsColumn(
    selectedNode: DOMNode?,
    layout: InspectorLayoutState,
    detailsTab: DetailsTabContext,
    onOpenColorPicker: (StyleProperty) -> Unit,
    editSession: InspectorEditSession,
) {
    div({
        key = "dsgl-inspector-details"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            flexGrow = 1f - layout.treeRatio
            flexShrink = 1f
            flexBasis = 0.px
            minHeight = 0.px
        }
    }) {
        div({
            key = "dsgl-inspector-box-pane"
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Column
                flexShrink = 1f
                overflow = Overflow.Auto
                padding = 4.px
            }
        }) {
            boxModelSection(selectedNode, editSession)
        }
        inspectorSubTabStrip(detailsTab)
        div({
            key = DETAILS_PANE_KEY
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Column
                alignItems = AlignItems.Start
                flexGrow = 1f
                flexShrink = 1f
                flexBasis = 0.px
                overflow = Overflow.Auto
                padding = 4.px
            }
        }) {
            when (detailsTab.selected) {
                InspectorDetailsTab.Styles -> inspectorStylesSection(selectedNode, onOpenColorPicker)
                InspectorDetailsTab.Computed -> inspectorComputedSection(selectedNode, detailsTab.computed)
            }
        }
    }
}

private fun UiScope.splitter(nodeKey: String) {
    div({
        key = nodeKey
        style = {
            backgroundColor = SPLITTER_BG
            flexGrow = 0f
            flexShrink = 0f
            width = SPLITTER_THICKNESS.px
        }
    })
}

private fun UiScope.inspectorTreePane(scene: InspectorScene, context: TreeRowContext) {
    div({
        key = "dsgl-inspector-tree-pane"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            alignItems = AlignItems.Start
            gap = ROW_GAP.px
            flexGrow = 1f
            flexShrink = 1f
            flexBasis = 0.px
            overflow = Overflow.Auto
        }
    }) {
        val root = scene.root
        if (root == null) {
            hintText("dsgl-inspector-tree-empty", "No inspected tree.")
        } else {
            visibleTreeRows(root, context.expandedPaths).forEach { row ->
                inspectorTreeRow(row.node, row.path, row.depth, context)
            }
        }
    }
}

private fun UiScope.inspectorTreeRow(
    node: DOMNode,
    path: String,
    depth: Int,
    context: TreeRowContext,
) {
    val expanded = context.expandedPaths.contains(path)
    val hasChildren = node.children.isNotEmpty()
    val selected = path == context.selectedPath
    div({
        key = "row:$path"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            alignItems = AlignItems.Center
            gap = ROW_INNER_GAP.px
            minWidth = 100.percent
        }
    }) {
        if (depth > 0) {
            div({
                key = "ind:$path"
                style = {
                    width = (depth * INDENT_PX).px
                    flexShrink = 0f
                }
            })
        }
        if (hasChildren) {
            button(if (expanded) EXPANDED_GLYPH else COLLAPSED_GLYPH, {
                key = "exp:$path"
                style = {
                    flexShrink = 0f
                    backgroundColor = EXPANDER_BG
                    color = ROW_TEXT_COLOR
                    fontSize = ROW_FONT.px
                    padding(EXPANDER_PAD_H.px, EXPANDER_PAD_V.px)
                }
            }) {
                onClick { context.onToggle(path) }
            }
        } else {
            div({
                key = "twig:$path"
                style = {
                    width = TWISTY_PX.px
                    flexShrink = 0f
                }
            })
        }
        div({
            key = "lbl:$path"
            onMouseClick = { context.onSelect(path) }
            onMouseEnter = { context.onHover(path) }
            onMouseLeave = { context.onHover(null) }
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                alignItems = AlignItems.Center
                flexGrow = 1f
                flexShrink = 0f
                backgroundColor = if (selected) SELECTED_BG else ROW_BG
                padding(ROW_PAD_H.px, ROW_PAD_V.px)
            }
        }) {
            text(InspectorPresentationSupport.nodeLabel(node), {
                key = "lbltxt:$path"
                style = {
                    color = if (selected) SELECTED_TEXT_COLOR else ROW_TEXT_COLOR
                    fontSize = ROW_FONT.px
                    textWrap = TextWrap.NoWrap
                }
            })
        }
    }
}

private fun UiScope.boxModelSection(node: DOMNode?, editSession: InspectorEditSession) {
    div({
        key = "dsgl-inspector-boxmodel"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            justifyContent = JustifyContent.Start
            alignItems = AlignItems.Center
            gap = SECTION_GAP.px
        }
    }) {
        if (node == null) {
            hintText("dsgl-inspector-boxmodel-empty", "Select a node to inspect its box model.")
        } else {
            text(InspectorPresentationSupport.nodeLabel(node), {
                key = "dsgl-inspector-boxmodel-label"
                style = {
                    color = 0xFFFFFFFF.toInt()
                    fontSize = ROW_FONT.px
                    textWrap = TextWrap.NoWrap
                }
            })
            div({
                key = "dsgl-inspector-boxmodel-wrap"
                style = {
                    display = Display.Flex
                    flexDirection = FlexDirection.Row
                    justifyContent = JustifyContent.Start
                    alignItems = AlignItems.Center
                }
            }) {
                boxModelDiagram(InspectorGeometrySupport.computeBoxes(node), node, editSession)
            }
        }
    }
}

private fun UiScope.boxModelDiagram(boxes: InspectorNodeBoxes, node: DOMNode, editSession: InspectorEditSession) {
    boxLayer(
        name = "margin",
        sides = BoxSides(node.margin.top, node.margin.right, node.margin.bottom, node.margin.left),
        background = MARGIN_BG,
        keyPrefix = "margin",
        edit = BoxModelEdit(node, StyleProperty.MARGIN, MARGIN_BG, editSession),
        rootMinWidth = BOX_MODEL_MIN_WIDTH,
    ) {
        boxLayer(
            name = "border",
            sides = BoxSides(node.border.top, node.border.right, node.border.bottom, node.border.left),
            background = TRANSPARENT,
            keyPrefix = "border",
            edit = BoxModelEdit(node, StyleProperty.BORDER_WIDTH, TRANSPARENT, editSession),
        ) {
            boxLayer(
                name = "padding",
                sides = BoxSides(node.padding.top, node.padding.right, node.padding.bottom, node.padding.left),
                background = PADDING_BG,
                keyPrefix = "padding",
                edit = BoxModelEdit(node, StyleProperty.PADDING, PADDING_BG, editSession),
            ) {
                contentBox(boxes.content)
            }
        }
    }
}

private fun UiScope.boxLayer(
    name: String,
    sides: BoxSides,
    background: Int,
    keyPrefix: String,
    edit: BoxModelEdit,
    rootMinWidth: Int? = null,
    inner: UiScope.() -> Unit,
) {
    div({
        key = "$keyPrefix-layer"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            flexShrink = 0f
            backgroundColor = background
            padding(LAYER_PAD.px)
            gap = LAYER_GAP.px
            position = PositionMode.Relative
            if (rootMinWidth != null) {
                minWidth = rootMinWidth.px
            }
            border {
                width = BORDER_LINE_WIDTH.px
                color = BORDER_LINE_COLOR
            }
        }
    }) {
        text(name, {
            key = "$keyPrefix-name"
            style = {
                position = PositionMode.Absolute
                left = LABEL_INSET.px
                top = LABEL_INSET.px
                color = LABEL_COLOR
                backgroundColor = background
                fontSize = BOX_LABEL_FONT.px
                textWrap = TextWrap.NoWrap
            }
        })
        div({
            key = "$keyPrefix-top-row"
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                justifyContent = JustifyContent.Center
            }
        }) {
            sideSlot("$keyPrefix-top", sides.top, edit, BoxSide.Top)
        }
        div({
            key = "$keyPrefix-mid"
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                alignItems = AlignItems.Center
                justifyContent = JustifyContent.Center
                gap = LAYER_GAP.px
            }
        }) {
            sideSlot("$keyPrefix-left", sides.left, edit, BoxSide.Left)
            inner()
            sideSlot("$keyPrefix-right", sides.right, edit, BoxSide.Right)
        }
        div({
            key = "$keyPrefix-bottom-row"
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                justifyContent = JustifyContent.Center
            }
        }) {
            sideSlot("$keyPrefix-bottom", sides.bottom, edit, BoxSide.Bottom)
        }
    }
}

private fun UiScope.contentBox(content: Rect) {
    div({
        key = "content-box"
        style = {
            display = Display.Flex
            flexShrink = 0f
            alignItems = AlignItems.Center
            justifyContent = JustifyContent.Center
            backgroundColor = CONTENT_BG
            padding(CONTENT_PAD.px)
            minWidth = CONTENT_MIN_WIDTH.px
            border {
                width = BORDER_LINE_WIDTH.px
                color = BORDER_LINE_COLOR
            }
        }
    }) {
        text("${content.width} x ${content.height}", {
            key = "content-size"
            style = {
                color = NUMBER_COLOR
                fontSize = NUMBER_FONT.px
                textWrap = TextWrap.NoWrap
            }
        })
    }
}

private fun UiScope.sideSlot(
    nodeKey: String,
    value: Int,
    edit: BoxModelEdit,
    side: BoxSide,
) {
    div({
        key = "$nodeKey-slot"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            justifyContent = JustifyContent.Center
            alignItems = AlignItems.Center
            minWidth = SIDE_SLOT_WIDTH.px
            flexShrink = 0f
        }
    }) {
        editableSide(nodeKey, value, edit, side)
    }
}

private fun UiScope.editableSide(
    nodeKey: String,
    value: Int,
    edit: BoxModelEdit,
    side: BoxSide,
) {
    val input =
        input(InputType.Number(value = value.toLong()), {
            key = nodeKey
            bindInspectorEdit(
                session = edit.session,
                fieldKey = nodeKey,
                edit =
                    InspectorValueEdit(edit.node, edit.property) { text ->
                        text.toLongOrNull()?.let { boxOverrideLiteral(edit, side, it.toInt()) }
                    },
            )
            style = {
                backgroundColor = edit.background
                color = NUMBER_COLOR
                fontSize = NUMBER_FONT.px
            }
        })
    (input as? SingleLineInputNode)?.minContentWidth = SIDE_INPUT_MIN_WIDTH
}

/** The full shorthand for [edit]'s property with [side] set to [valuePx]; the session decides when to write it. */
private fun boxOverrideLiteral(edit: BoxModelEdit, side: BoxSide, valuePx: Int): String {
    val node = edit.node
    val insets =
        when (edit.property) {
            StyleProperty.PADDING -> node.padding
            StyleProperty.BORDER_WIDTH ->
                Insets(node.border.top, node.border.right, node.border.bottom, node.border.left)

            else -> node.margin
        }
    // Only margin allows negative values; padding and border-width are clamped to >= 0.
    val safeValue = if (edit.property == StyleProperty.MARGIN) valuePx else valuePx.coerceAtLeast(0)
    return spacingShorthandWith(insets, side, safeValue)
}

private fun UiScope.hintText(nodeKey: String, message: String) {
    text(message, {
        key = nodeKey
        style = {
            color = 0xffffffff.toInt()
            fontSize = ROW_FONT.px
            textWrap = TextWrap.Wrap
        }
    })
}

private class TreeRowContext(
    val selectedPath: String?,
    val expandedPaths: Set<String>,
    val onSelect: (String) -> Unit,
    val onToggle: (String) -> Unit,
    val onHover: (String?) -> Unit,
)

private class BoxSides(
    val top: Int,
    val right: Int,
    val bottom: Int,
    val left: Int,
)

private class BoxModelEdit(
    val node: DOMNode,
    val property: StyleProperty,
    val background: Int,
    val session: InspectorEditSession,
)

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
private const val SPLITTER_THICKNESS: Int = 2
private const val LAYER_PAD: Int = 6
private const val LAYER_GAP: Int = 4
private const val LABEL_INSET: Int = 2
private const val BORDER_LINE_WIDTH: Int = 1
private const val BORDER_LINE_COLOR: Int = 0xff000000.toInt()
private const val BOX_LABEL_FONT: Int = 13
private const val NUMBER_FONT: Int = 18
private const val SIDE_SLOT_WIDTH: Int = 44
private const val SIDE_INPUT_MIN_WIDTH: Int = 16
private const val CONTENT_PAD: Int = 8
private const val CONTENT_MIN_WIDTH: Int = 96
private const val BOX_MODEL_MIN_WIDTH: Int = 280
private const val SPLITTER_BG: Int = 0xFF3F4A57.toInt()
private const val ROW_BG: Int = 0x00000000
private const val EXPANDER_BG: Int = 0x33405A74
private const val SELECTED_BG: Int = 0xFF2E4A66.toInt()
private const val ROW_TEXT_COLOR: Int = 0xFFC2CEDB.toInt()
private const val SELECTED_TEXT_COLOR: Int = 0xFFFFFFFF.toInt()
private const val LABEL_COLOR: Int = 0xFF0C0C0D.toInt()
private const val NUMBER_COLOR: Int = 0xFF0C0C0D.toInt()
private const val TRANSPARENT: Int = 0xFFB6A573.toInt()
private const val MARGIN_BG: Int = 0xFFB08354.toInt()
private const val PADDING_BG: Int = 0xFF637E57.toInt()
private const val CONTENT_BG: Int = 0xFF577D9F.toInt()
