package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.dsl.text
import org.dreamfinity.dsgl.core.style.AlignItems
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.Overflow
import org.dreamfinity.dsgl.core.style.TextWrap

internal fun UiScope.inspectorBreadcrumbs(scene: InspectorScene, selectedPath: String?, onSelect: (String) -> Unit) {
    val trees = scene.trees()
    div({
        key = "dsgl-inspector-breadcrumbs"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            alignItems = AlignItems.Center
            flexShrink = 0f
            gap = CRUMB_GAP.px
            backgroundColor = CRUMB_BAR_BG
            minHeight = 2.em
            padding(CRUMB_PAD_H.px, CRUMB_PAD_V.px)
            overflowX = Overflow.Auto
        }
    }) {
        if (trees.isEmpty() || selectedPath == null) {
            text(CRUMB_EMPTY, {
                key = "dsgl-inspector-breadcrumb-empty"
                style = {
                    color = CRUMB_HINT_COLOR
                    fontSize = CRUMB_FONT.px
                    textWrap = TextWrap.NoWrap
                }
            })
        } else {
            breadcrumbPaths(selectedPath).forEachIndexed { index, path ->
                val node = resolveInspectedPath(trees, path) ?: return@forEachIndexed
                if (index > 0) {
                    text(CRUMB_SEPARATOR, {
                        key = "crumb-sep:$path"
                        style = {
                            color = CRUMB_SEP_COLOR
                            fontSize = CRUMB_FONT.px
                            textWrap = TextWrap.NoWrap
                        }
                    })
                }
                crumb(path, node, onSelect)
            }
        }
    }
}

private fun UiScope.crumb(path: String, node: DOMNode, onSelect: (String) -> Unit) {
    div({
        key = "crumb:$path"
        onMouseClick = { onSelect(path) }
        style = {
            display = Display.Flex
            alignItems = AlignItems.Center
            padding(CRUMB_ITEM_PAD_H.px, CRUMB_ITEM_PAD_V.px)
        }
    }) {
        text(inspectorRowLabel(path, node), {
            key = "crumb-text:$path"
            style = {
                color = CRUMB_TEXT_COLOR
                fontSize = CRUMB_FONT.px
                textWrap = TextWrap.NoWrap
            }
        })
    }
}

/** Every path from [selectedPath]'s surface root down to [selectedPath] itself. */
internal fun breadcrumbPaths(selectedPath: String): List<String> {
    val (rootPath, indexPath) = splitSurfacePath(selectedPath)
    val result = ArrayList<String>()
    result.add(rootPath)
    if (indexPath.isNotEmpty()) {
        var accumulated = rootPath
        indexPath.split('/').forEach { segment ->
            accumulated = childPath(accumulated, segment)
            result.add(accumulated)
        }
    }
    return result
}

private const val CRUMB_EMPTY: String = "—"
private const val CRUMB_SEPARATOR: String = ">"
private const val CRUMB_GAP: Int = 2
private const val CRUMB_FONT: Int = 24
private const val CRUMB_PAD_H: Int = 6
private const val CRUMB_PAD_V: Int = 4
private const val CRUMB_ITEM_PAD_H: Int = 4
private const val CRUMB_ITEM_PAD_V: Int = 2
private const val CRUMB_BAR_BG: Int = 0x33141A22
private const val CRUMB_TEXT_COLOR: Int = 0xFF9FB7D8.toInt()
private const val CRUMB_SEP_COLOR: Int = 0xFF6B7785.toInt()
private const val CRUMB_HINT_COLOR: Int = 0xFF6B7785.toInt()
