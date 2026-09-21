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
        div({
            key = "style-origin-group:${entry.key}"
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                alignItems = AlignItems.Center
                flexShrink = 0f
                gap = STYLE_SWATCH_GAP.px
            }
        }) {
            concreteSource(entry.source)?.let { source ->
                text(source, {
                    key = "style-source:${entry.key}"
                    style = {
                        color = STYLE_HINT_COLOR
                        fontSize = STYLE_TAG_FONT.px
                        textWrap = TextWrap.NoWrap
                    }
                })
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
}

/**
 * The source as the pane should show it, or null when it only restates what the kind tag already says.
 *
 * Two jobs. First, suppression: `StyleEngine.inspect` records a bare origin word for every kind except a stylesheet
 * rule, so rendering it unconditionally beside the kind tag would print `inherited  inherited`. An `!important`
 * suffix does not match a bare word, so those stay visible - the wanted behaviour, not an accident.
 *
 * Second, shortening: `StylesheetManager` sets `StyleRule.fileName` to the file's **full path**, which would run a
 * row far past the pane. Only the file name is shown. The full path stays in the data for anything that needs to
 * find the file again.
 */
internal fun concreteSource(source: String?): String? {
    val trimmed = source?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed in REDUNDANT_SOURCES) return null
    val separator = trimmed.indexOf(SOURCE_FILE_SEPARATOR)
    if (separator < 0) return trimmed

    val selector = trimmed.substring(0, separator)
    val remainder = trimmed.substring(separator + SOURCE_FILE_SEPARATOR.length)
    val suffix = IMPORTANT_SUFFIX.takeIf { remainder.endsWith(it) }.orEmpty()
    val path = remainder.removeSuffix(suffix)
    val fileName = path.substringAfterLast('/').substringAfterLast(WINDOWS_PATH_SEPARATOR)
    return "$selector$SOURCE_FILE_SEPARATOR$fileName$suffix"
}

private const val SOURCE_FILE_SEPARATOR: String = " @ "
private const val IMPORTANT_SUFFIX: String = " !important"
private const val WINDOWS_PATH_SEPARATOR: Char = '\\'
private val REDUNDANT_SOURCES: Set<String> = setOf("default", "inherited", "inline", "inspector", "unknown")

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

internal fun swatchColor(literal: String): Int =
    runCatching { parseColor(literal) }.getOrNull() ?: STYLE_SWATCH_FALLBACK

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
                source = inspection.propertySources[property]?.source,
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
private const val STYLE_FONT: Int = 24
private const val STYLE_TAG_FONT: Int = 24
private const val STYLE_HINT_COLOR: Int = 0xFF8A98A8.toInt()
private const val STYLE_VALUE_COLOR: Int = 0xFFC2CEDB.toInt()
private const val STYLE_KIND_INLINE: Int = 0xFF7FD1A0.toInt()
private const val STYLE_KIND_OVERRIDE: Int = 0xFFE0A86B.toInt()
private const val STYLE_KIND_SELECTOR: Int = 0xFF8FB7E0.toInt()
private const val STYLE_KIND_INHERITED: Int = 0xFF9FB0C2.toInt()
private const val STYLE_KIND_DEFAULT: Int = 0xFF6B7785.toInt()
