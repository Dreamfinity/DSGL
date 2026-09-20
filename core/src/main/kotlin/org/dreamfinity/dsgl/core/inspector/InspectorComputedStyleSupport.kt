package org.dreamfinity.dsgl.core.inspector

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.style.*

/**
 * A property value as the inspector should display it, plus the sentinel it was resolved from, if any.
 */
internal data class StyleDisplayValue(
    val text: String,
    val resolvedFrom: String? = null,
)

internal object InspectorComputedStyleSupport {
    const val AUTO_LITERAL: String = "auto"

    fun literalFromComputed(style: ComputedStyle, property: StyleProperty): String =
        when (property) {
            StyleProperty.MARGIN -> spacingLiteral(style.margin)
            StyleProperty.PADDING -> spacingLiteral(style.padding)
            StyleProperty.BACKGROUND_COLOR -> style.backgroundColor?.let(::colorLabel) ?: "none"
            StyleProperty.BACKGROUND_IMAGE -> style.backgroundImage ?: "none"
            StyleProperty.BORDER_COLOR -> colorLabel(style.borderColor)
            StyleProperty.BORDER_WIDTH -> spacingLiteral(style.borderWidth)
            StyleProperty.BORDER_RADIUS -> style.borderRadius.toCssLiteral()
            StyleProperty.FOREGROUND_COLOR -> colorLabel(style.foregroundColor)
            StyleProperty.FONT_ID -> style.fontId ?: "minecraft"
            StyleProperty.FONT_SIZE ->
                style.fontSizeValue?.toCssLiteral() ?: (
                    style.fontSize?.let(::pxLiteral)
                        ?: AUTO_LITERAL
                )
            StyleProperty.LINE_HEIGHT ->
                when (val lineHeightValue = style.lineHeight) {
                    is LineHeightValue.Length -> lineHeightValue.value.toCssLiteral()
                    LineHeightValue.Normal -> "normal"
                }

            StyleProperty.FONT_WEIGHT ->
                style.fontWeight.name
                    .lowercase()
            StyleProperty.FONT_STYLE ->
                style.fontStyle.name
                    .lowercase()
            StyleProperty.TEXT_DECORATION ->
                when (style.textDecoration) {
                    TextDecoration.None -> "none"
                    TextDecoration.Underline -> "underline"
                    TextDecoration.Strikethrough -> "strikethrough"
                    TextDecoration.UnderlineStrikethrough -> "underline-strikethrough"
                }

            StyleProperty.OBFUSCATED -> style.obfuscated.toString()
            StyleProperty.WIDTH -> style.width?.toCssLiteral() ?: "auto"
            StyleProperty.HEIGHT -> style.height?.toCssLiteral() ?: "auto"
            StyleProperty.MIN_WIDTH -> style.minWidth?.toCssLiteral() ?: "auto"
            StyleProperty.MIN_HEIGHT -> style.minHeight?.toCssLiteral() ?: "auto"
            StyleProperty.MAX_WIDTH -> style.maxWidth?.toCssLiteral() ?: "auto"
            StyleProperty.MAX_HEIGHT -> style.maxHeight?.toCssLiteral() ?: "auto"
            StyleProperty.ALIGN ->
                style.align.name
                    .lowercase()
            StyleProperty.DISPLAY ->
                style.display.name
                    .lowercase()
            StyleProperty.POSITION ->
                style.position.name
                    .lowercase()
            StyleProperty.LEFT -> style.left?.toCssLiteral() ?: "auto"
            StyleProperty.TOP -> style.top?.toCssLiteral() ?: "auto"
            StyleProperty.RIGHT -> style.right?.toCssLiteral() ?: "auto"
            StyleProperty.BOTTOM -> style.bottom?.toCssLiteral() ?: "auto"
            StyleProperty.Z_INDEX -> style.zIndex.toString()
            StyleProperty.OVERFLOW ->
                if (style.overflowX == style.overflowY) {
                    style.overflowX.name
                        .lowercase()
                } else {
                    "${style.overflowX.name.lowercase()} ${style.overflowY.name.lowercase()}"
                }
            StyleProperty.OVERFLOW_X ->
                style.overflowX.name
                    .lowercase()
            StyleProperty.OVERFLOW_Y ->
                style.overflowY.name
                    .lowercase()
            StyleProperty.FLEX_DIRECTION ->
                style.flexDirection.name
                    .lowercase()
            StyleProperty.JUSTIFY_CONTENT ->
                style.justifyContent.name
                    .replace(Regex("([a-z])([A-Z])"), "$1-$2")
                    .lowercase()

            StyleProperty.ALIGN_ITEMS ->
                style.alignItems.name
                    .lowercase()
            StyleProperty.JUSTIFY_ITEMS ->
                style.justifyItems.name
                    .lowercase()
            StyleProperty.GAP -> style.gap.toCssLiteral()
            StyleProperty.FLEX_GROW -> formatFloatLiteral(style.flexGrow)
            StyleProperty.FLEX_SHRINK -> formatFloatLiteral(style.flexShrink)
            StyleProperty.FLEX_BASIS -> style.flexBasis?.toCssLiteral() ?: "auto"
            StyleProperty.GRID_COLUMNS -> style.gridColumns.toString()
            StyleProperty.GRID_ROWS -> style.gridRows?.toString() ?: "auto"
            StyleProperty.GRID_AUTO_FLOW ->
                style.gridAutoFlow.name
                    .lowercase()
            StyleProperty.GRID_COLUMN_SPAN -> style.gridColumnSpan.toString()
            StyleProperty.GRID_ROW_SPAN -> style.gridRowSpan.toString()
            StyleProperty.TEXT_WRAP -> if (style.textWrap == TextWrap.Wrap) "wrap" else "nowrap"
            StyleProperty.TEXT_FORMATTING ->
                when (style.textFormatting) {
                    TextFormatting.None -> "none"
                    TextFormatting.Minecraft -> "minecraft"
                }

            StyleProperty.TRANSFORM ->
                buildString {
                    append("translate(")
                    append(style.transform.translateX)
                    append(",")
                    append(style.transform.translateY)
                    append(") scale(")
                    append(style.transform.scaleX)
                    append(",")
                    append(style.transform.scaleY)
                    append(") rotate(")
                    append(style.transform.rotateDeg)
                    append("deg)")
                }

            StyleProperty.TRANSFORM_ORIGIN -> "${style.transformOrigin.originX} ${style.transformOrigin.originY}"
            StyleProperty.OPACITY -> formatFloatLiteral(style.opacity)
        }

    /**
     * What a row should SHOW, which is not always the literal it should EDIT.
     *
     * `font-size: auto` means nothing in the cascade set it, but the text still renders at a definite size - so the
     * row shows that size and tags where it came from, rather than showing a keyword the reader cannot act on.
     * [literalFromComputed] stays the edit literal: it round-trips through `validateLiteralForProperty`, and this
     * does not.
     *
     * Width and height are deliberately left as `auto`. Their resolved value is decided by layout and lives on the
     * node as layout output, which this layer cannot see.
     */
    fun displayFromComputed(style: ComputedStyle, property: StyleProperty): StyleDisplayValue {
        val literal = literalFromComputed(style, property)
        if (property == StyleProperty.FONT_SIZE && literal == AUTO_LITERAL) {
            return StyleDisplayValue(text = pxLiteral(DOMNode.DEFAULT_FONT_SIZE_PX), resolvedFrom = AUTO_LITERAL)
        }
        return StyleDisplayValue(text = literal)
    }

    fun pxLiteral(value: Int): String = "${value}px"

    fun formatFloatLiteral(value: Float): String {
        val rounded = ((value * 100f).toInt()) / 100f
        return if (rounded % 1f == 0f) rounded.toInt().toString() else rounded.toString()
    }

    private fun spacingLiteral(value: LengthInsets): String {
        val top = value.top.toCssLiteral()
        val right = value.right.toCssLiteral()
        val bottom = value.bottom.toCssLiteral()
        val left = value.left.toCssLiteral()
        return "$top $right $bottom $left"
    }

    private fun colorLabel(color: Int): String {
        val hex =
            color
                .toUInt()
                .toString(16)
                .uppercase()
                .padStart(8, '0')
        return "#$hex"
    }
}
