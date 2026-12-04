package org.dreamfinity.dsgl.core.inspector

import org.dreamfinity.dsgl.core.colorpicker.ColorFormatMode
import org.dreamfinity.dsgl.core.colorpicker.ColorPickerState
import org.dreamfinity.dsgl.core.colorpicker.ColorTextCodec
import org.dreamfinity.dsgl.core.colorpicker.RgbaColor
import org.dreamfinity.dsgl.core.colorpicker.internal.SystemColorPickerPanelManager
import org.dreamfinity.dsgl.core.colorpicker.internal.SystemColorPickerPortalService
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.style.StyleEngine
import org.dreamfinity.dsgl.core.style.StyleExpression
import org.dreamfinity.dsgl.core.style.StyleInspection
import org.dreamfinity.dsgl.core.style.StyleProperty
import org.dreamfinity.dsgl.core.style.parseColor

enum class InspectorPanelState {
    Expanded,
    Minimized,
}

/**
 * Owns the declarative inspector's shared, non-visual state: whether it is open ([active]), the
 * expanded/minimized [panelState], and the System-owned color-picker service used for editing
 * style-color properties. All rendering, input, selection, and box/style presentation live in the
 * declarative inspector (`core.inspector.declarative`), so this class is intentionally small.
 */
class InspectorController(
    colorPickerManager: SystemColorPickerPortalService = SystemColorPickerPanelManager(),
) {
    private var colorPickerManager: SystemColorPickerPortalService = colorPickerManager

    var active: Boolean = false
        private set
    var panelState: InspectorPanelState = InspectorPanelState.Expanded
        private set

    private var cachedStyle: SelectionStyleCache? = null

    fun toggle() {
        active = !active
        if (!active) deactivateInternal()
    }

    fun deactivate() {
        if (!active) return
        active = false
        deactivateInternal()
    }

    internal fun onPanelMinimizeTogglePressed() {
        if (!active) return
        panelState =
            if (panelState == InspectorPanelState.Minimized) {
                InspectorPanelState.Expanded
            } else {
                InspectorPanelState.Minimized
            }
    }

    fun installColorPickerPortalService(portalService: SystemColorPickerPortalService) {
        if (colorPickerManager === portalService) return
        colorPickerManager.close()
        colorPickerManager = portalService
    }

    internal fun isColorPickerOpen(): Boolean = colorPickerManager.isOpen()

    internal fun openColorPicker(selected: DOMNode, property: StyleProperty, anchorRect: Rect) {
        val literal = literalForEdit(selected, property)
        val parsedByStyle = runCatching { RgbaColor.fromArgbInt(parseColor(literal)) }.getOrNull()
        val parsedByCodec = ColorTextCodec.parse(literal)
        val initialColor = (parsedByStyle ?: parsedByCodec?.color ?: RgbaColor.WHITE).normalized()
        val initialMode = parsedByCodec?.detectedMode ?: ColorFormatMode.HEX
        colorPickerManager.open(
            anchorRect = anchorRect,
            title = "Edit ${property.key}",
            state =
                ColorPickerState(
                    color = initialColor,
                    previous = initialColor,
                    mode = initialMode,
                    alphaEnabled = true,
                    closeOnSelect = false,
                ),
            closeOnOutsideClick = false,
            onPreview = { color -> applyInspectorColorLiteral(selected, property, color) },
            onChange = { color -> applyInspectorColorLiteral(selected, property, color) },
            onCommit = { color -> applyInspectorColorLiteral(selected, property, color) },
        )
    }

    private fun applyInspectorColorLiteral(selected: DOMNode, property: StyleProperty, color: RgbaColor) {
        runCatching {
            val argb =
                color
                    .toArgbInt()
                    .toUInt()
                    .toString(16)
                    .uppercase()
                    .padStart(8, '0')
            StyleEngine.setInspectorOverrideLiteral(selected, property, "#$argb").getOrThrow()
            cachedStyle = null
        }
    }

    private fun literalForEdit(selected: DOMNode, property: StyleProperty): String {
        val override = StyleEngine.inspectorOverrideFor(selected, property)
        if (override != null) return expressionLabel(override)
        return InspectorComputedStyleSupport.literalFromComputed(selectionStyle(selected).computed, property)
    }

    private fun expressionLabel(expression: StyleExpression): String =
        when (expression) {
            is StyleExpression.Literal -> expression.value
            is StyleExpression.VariableRef -> "var(${expression.name})"
        }

    private fun selectionStyle(node: DOMNode): StyleInspection {
        val key = node.key
        val klass = node.javaClass
        val cached = cachedStyle
        if (cached != null && cached.key == key && cached.nodeClass == klass) {
            return cached.inspection
        }
        val inspection = StyleEngine.inspect(node)
        cachedStyle = SelectionStyleCache(key = key, nodeClass = klass, inspection = inspection)
        return inspection
    }

    private fun deactivateInternal() {
        panelState = InspectorPanelState.Expanded
        cachedStyle = null
        colorPickerManager.close()
    }

    private data class SelectionStyleCache(
        val key: Any?,
        val nodeClass: Class<out DOMNode>,
        val inspection: StyleInspection,
    )
}
