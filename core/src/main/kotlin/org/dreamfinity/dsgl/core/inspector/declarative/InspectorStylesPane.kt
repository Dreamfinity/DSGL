package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.dsl.text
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
import org.dreamfinity.dsgl.core.style.parseColor

internal fun UiScope.inspectorStylesSection(node: DOMNode?, onOpenColorPicker: (StyleProperty) -> Unit) {
    if (node == null) return
    val rows = inspectorStyleRows(StyleEngine.inspect(node))
    div({
        key = "dsgl-inspector-styles"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = STYLE_ROW_GAP.px
        }
    }) {
        text("Styles", {
            key = "dsgl-inspector-styles-label"
            style = {
                color = STYLE_LABEL_COLOR
                fontSize = STYLE_HEADER_FONT.px
                textWrap = TextWrap.NoWrap
            }
        })
        if (rows.isEmpty()) {
            text("No authored styles.", {
                key = "dsgl-inspector-styles-empty"
                style = {
                    color = STYLE_HINT_COLOR
                    fontSize = STYLE_FONT.px
                    textWrap = TextWrap.Wrap
                }
            })
        } else {
            rows.forEach { styleRow(it, onOpenColorPicker) }
        }
    }
}

private fun UiScope.styleRow(entry: StyleRowEntry, onOpenColorPicker: (StyleProperty) -> Unit) {
    div({
        key = "style-row:${entry.key}"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            alignItems = AlignItems.Center
            justifyContent = JustifyContent.SpaceBetween
            gap = STYLE_ROW_INNER_GAP.px
            minWidth = STYLE_ROW_MIN_WIDTH.px
        }
    }) {
        div({
            key = "style-name-group:${entry.key}"
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                alignItems = AlignItems.Center
                gap = STYLE_SWATCH_GAP.px
            }
        }) {
            text("${entry.key}: ${entry.value}", {
                key = "style-name:${entry.key}"
                style = {
                    color = STYLE_VALUE_COLOR
                    fontSize = STYLE_FONT.px
                    textWrap = TextWrap.NoWrap
                }
            })
            entry.resolvedFrom?.let { sentinel ->
                text(sentinel, {
                    key = "style-resolved-from:${entry.key}"
                    style = {
                        color = STYLE_HINT_COLOR
                        fontSize = STYLE_TAG_FONT.px
                        textWrap = TextWrap.NoWrap
                    }
                })
            }
            if (InspectorEditorRegistry.isColorProperty(entry.property) && isSwatchableColor(entry.value)) {
                colorSwatch(entry, onOpenColorPicker)
            }
        }
        text(kindLabel(entry.kind), {
            key = "style-kind:${entry.key}"
            style = {
                color = kindColor(entry.kind)
                fontSize = STYLE_TAG_FONT.px
                textWrap = TextWrap.NoWrap
            }
        })
    }
}

private fun UiScope.colorSwatch(entry: StyleRowEntry, onOpenColorPicker: (StyleProperty) -> Unit) {
    div({
        key = "style-color-swatch:${entry.key}"
        onMouseClick = { onOpenColorPicker(entry.property) }
        style = {
            width = STYLE_SWATCH_SIZE.px
            height = STYLE_SWATCH_SIZE.px
            flexShrink = 0f
            backgroundColor = swatchColor(entry.value)
            border {
                width = 1.px
                color = STYLE_SWATCH_BORDER
            }
        }
    })
}

private fun swatchColor(literal: String): Int = runCatching { parseColor(literal) }.getOrNull() ?: STYLE_SWATCH_FALLBACK

/**
 * Whether a colour row should carry a swatch at all.
 *
 * `background-color: none` is a legal literal that is not a colour. Without this guard its row drew a swatch in the
 * fallback slate, which is indistinguishable from a real declared colour - and the swatch is clickable, so opening
 * the picker on it seeded opaque white and the first drag silently wrote `#FFFFFFFF` over the unset.
 */
internal fun isSwatchableColor(literal: String): Boolean = runCatching { parseColor(literal) }.isSuccess

internal fun inspectorStyleRows(inspection: StyleInspection): List<StyleRowEntry> =
    StyleProperty.entries.mapNotNull { property ->
        val kind = inspection.propertySources[property]?.kind ?: StyleSourceKind.Default
        if (kind == StyleSourceKind.Default) {
            null
        } else {
            val display = InspectorComputedStyleSupport.displayFromComputed(inspection.computed, property)
            StyleRowEntry(
                key = property.key,
                value = display.text,
                kind = kind,
                property = property,
                resolvedFrom = display.resolvedFrom,
            )
        }
    }

private fun kindLabel(kind: StyleSourceKind): String =
    when (kind) {
        StyleSourceKind.Default -> "default"
        StyleSourceKind.Inherited -> "inherited"
        StyleSourceKind.Selector -> "css"
        StyleSourceKind.Inline -> "inline"
        StyleSourceKind.InspectorOverride -> "override"
    }

private fun kindColor(kind: StyleSourceKind): Int =
    when (kind) {
        StyleSourceKind.Inline -> STYLE_KIND_INLINE
        StyleSourceKind.InspectorOverride -> STYLE_KIND_OVERRIDE
        StyleSourceKind.Selector -> STYLE_KIND_SELECTOR
        StyleSourceKind.Inherited -> STYLE_KIND_INHERITED
        StyleSourceKind.Default -> STYLE_KIND_DEFAULT
    }

private const val STYLE_ROW_GAP: Int = 2
private const val STYLE_ROW_INNER_GAP: Int = 8
private const val STYLE_ROW_MIN_WIDTH: Int = 220
private const val STYLE_SWATCH_GAP: Int = 6
private const val STYLE_SWATCH_SIZE: Int = 16
private const val STYLE_SWATCH_BORDER: Int = 0xFF0C0C0D.toInt()
private const val STYLE_SWATCH_FALLBACK: Int = 0xFF3F4A57.toInt()
private const val STYLE_HEADER_FONT: Int = 24
private const val STYLE_FONT: Int = 24
private const val STYLE_TAG_FONT: Int = 24
private const val STYLE_LABEL_COLOR: Int = 0xFFC8D2DE.toInt()
private const val STYLE_HINT_COLOR: Int = 0xFF8A98A8.toInt()
private const val STYLE_VALUE_COLOR: Int = 0xFFC2CEDB.toInt()
private const val STYLE_KIND_INLINE: Int = 0xFF7FD1A0.toInt()
private const val STYLE_KIND_OVERRIDE: Int = 0xFFE0A86B.toInt()
private const val STYLE_KIND_SELECTOR: Int = 0xFF8FB7E0.toInt()
private const val STYLE_KIND_INHERITED: Int = 0xFF9FB0C2.toInt()
private const val STYLE_KIND_DEFAULT: Int = 0xFF6B7785.toInt()
