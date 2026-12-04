package org.dreamfinity.dsgl.mcForge1710.demo.sections.colorpicker

import org.dreamfinity.dsgl.core.colorpicker.*
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.hooks.useEffect
import org.dreamfinity.dsgl.core.hooks.useMemo
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

private const val MODE_SELECTED_BACKGROUND = 0xFF3E5877

private val COLOR_FORMAT_MODES =
    listOf(
        ColorFormatMode.HEX,
        ColorFormatMode.RGB,
        ColorFormatMode.HSL,
        ColorFormatMode.HSB,
    )

/**
 * Every value and callback the demo body needs. A data class rather than a parameter list so `LongParameterList`
 * (`ignoreDataClasses: true`) stays satisfied - the section owns thirteen pieces of live state.
 */
private data class ColorPickerDemoProps(
    val inlineValue: RgbaColor,
    val inlineMode: ColorFormatMode,
    val popupValue: RgbaColor,
    val popupSecondValue: RgbaColor,
    val sharedA: RgbaColor,
    val sharedB: RgbaColor,
    val lastCommit: String,
    val alphaEnabled: Boolean,
    val manager: ColorPickerPopupManager,
    val onInlineChange: (RgbaColor) -> Unit,
    val onPopupChange: (RgbaColor) -> Unit,
    val onPopupSecondChange: (RgbaColor) -> Unit,
    val onSharedApply: (String, RgbaColor) -> Unit,
    val onCommitted: (RgbaColor) -> Unit,
)

@UiComponent
fun UiScope.colorPickerSection() {
    var colorInlineValue by useState(RgbaColor(0.28f, 0.52f, 0.88f, 1f))
    var colorInlineMode by useState(ColorFormatMode.HEX)
    var colorPopupValue by useState(RgbaColor(0.82f, 0.31f, 0.41f, 0.9f))
    var colorPopupSecondValue by useState(RgbaColor(0.29f, 0.73f, 0.46f, 1f))
    var colorSharedA by useState(RgbaColor(0.91f, 0.73f, 0.19f, 1f))
    var colorSharedB by useState(RgbaColor(0.45f, 0.41f, 0.96f, 0.8f))
    var colorPickerLastCommit by useState("none")
    var colorPickerAlphaEnabled by useState(true)
    val sharedColorPickerManager by useMemo { ColorPickerPopupManager() }

    useEffect(sharedColorPickerManager) {
        onDispose { sharedColorPickerManager.close() }
    }

    div({
        key = "section.color-picker"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        colorPickerIntro()
        colorPickerModeControls(
            alphaOn = colorPickerAlphaEnabled,
            formatMode = colorInlineMode,
            onToggleAlpha = { colorPickerAlphaEnabled = !colorPickerAlphaEnabled },
            onSelectMode = { next -> colorInlineMode = next },
        )
        colorPickerWorkspace(
            ColorPickerDemoProps(
                inlineValue = colorInlineValue,
                inlineMode = colorInlineMode,
                popupValue = colorPopupValue,
                popupSecondValue = colorPopupSecondValue,
                sharedA = colorSharedA,
                sharedB = colorSharedB,
                lastCommit = colorPickerLastCommit,
                alphaEnabled = colorPickerAlphaEnabled,
                manager = sharedColorPickerManager,
                onInlineChange = { next -> colorInlineValue = next },
                onPopupChange = { next -> colorPopupValue = next },
                onPopupSecondChange = { next -> colorPopupSecondValue = next },
                onSharedApply = { target, color ->
                    if (target == "A") colorSharedA = color else colorSharedB = color
                },
                onCommitted = { color -> colorPickerLastCommit = colorLabel(color) },
            ),
        )
    }
}

@UiComponent
private fun UiScope.colorPickerIntro() {
    text("Reusable color picker: inline + popup pane + shared popup manager")
    text(
        "Pipette samples current rendered game window surface. Copy/paste accepts hex/rgb/hsl/hsb.",
        { style = { color = DEMO_MUTED } },
    )
    text(
        "Inline picker follows app styling. Inspector picker (F12) is rendered in isolated system portal styles.",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
private fun UiScope.colorPickerModeControls(
    alphaOn: Boolean,
    formatMode: ColorFormatMode,
    onToggleAlpha: () -> Unit,
    onSelectMode: (ColorFormatMode) -> Unit,
) {
    div({
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button(if (alphaOn) "Alpha ON" else "Alpha OFF", {
            onMouseClick = { onToggleAlpha() }
        })
        COLOR_FORMAT_MODES.forEach { candidate ->
            button(candidate.name, {
                style = {
                    backgroundColor = if (formatMode == candidate) MODE_SELECTED_BACKGROUND.toInt() else null
                }
                onMouseClick = { onSelectMode(candidate) }
            })
        }
    }
}

@UiComponent
private fun UiScope.colorPickerWorkspace(props: ColorPickerDemoProps) {
    div({
        style = {
            gap = 6.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        colorPickerInline(
            color = props.inlineValue,
            formatMode = props.inlineMode,
            alphaOn = props.alphaEnabled,
            onValueChange = props.onInlineChange,
            onCommit = props.onCommitted,
        )
        colorPickerPopupColumn(props)
    }
}

@UiComponent
private fun UiScope.colorPickerPopupColumn(props: ColorPickerDemoProps) {
    div({
        style = {
            gap = 4.px
            flexGrow = 1f
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        text("Popup wrapper fields")
        colorPopupField(
            nodeKey = "demo.color.popup.primary",
            color = props.popupValue,
            formatMode = ColorFormatMode.HEX,
            alphaOn = props.alphaEnabled,
            onValueChange = props.onPopupChange,
            onCommit = props.onCommitted,
        )
        colorPopupField(
            nodeKey = "demo.color.popup.secondary",
            color = props.popupSecondValue,
            formatMode = ColorFormatMode.RGB,
            alphaOn = props.alphaEnabled,
            onValueChange = props.onPopupSecondChange,
            onCommit = props.onCommitted,
        )
        colorPickerSharedSection(props)
        colorPickerStatus(props.lastCommit, props.sharedA, props.sharedB)
    }
}

@UiComponent
private fun UiScope.colorPickerInline(
    color: RgbaColor,
    formatMode: ColorFormatMode,
    alphaOn: Boolean,
    onValueChange: (RgbaColor) -> Unit,
    onCommit: (RgbaColor) -> Unit,
) {
    div({ style = { display = Display.Inline } }) {
        colorPicker({
            key = "demo.color.inline"
            value = color
            mode = formatMode
            alphaEnabled = alphaOn
            closeOnSelect = false
            style = {}
            onPreviewColor = { onValueChange(it) }
            onChangeColor = { onValueChange(it) }
            onCommitColor = {
                onValueChange(it)
                onCommit(it)
            }
        })
    }
}

@UiComponent
private fun UiScope.colorPopupField(
    nodeKey: String,
    color: RgbaColor,
    formatMode: ColorFormatMode,
    alphaOn: Boolean,
    onValueChange: (RgbaColor) -> Unit,
    onCommit: (RgbaColor) -> Unit,
) {
    colorPickerPopup({
        key = nodeKey
        value = color
        mode = formatMode
        alphaEnabled = alphaOn
        popupCloseOnOutsideClick = false
        closeOnSelect = false
        onPreviewColor = { onValueChange(it) }
        onChangeColor = { onValueChange(it) }
        onCommitColor = {
            onValueChange(it)
            onCommit(it)
        }
        style = { width = 100.percent }
    })
}

@UiComponent
private fun UiScope.colorPickerSharedSection(props: ColorPickerDemoProps) {
    text("Shared manager retarget demo")
    sharedSwatchButton("A", props.sharedA, props)
    sharedSwatchButton("B", props.sharedB, props)
}

private fun UiScope.sharedSwatchButton(target: String, current: RgbaColor, props: ColorPickerDemoProps) {
    button("Edit $target (${colorLabel(current)})", {
        style = { width = 100.percent }
        onMouseDown = { event ->
            openSharedColorPicker(
                manager = props.manager,
                target = target,
                mouseX = event.mouseX,
                mouseY = event.mouseY,
                current = if (target == "A") props.sharedA else props.sharedB,
                formatMode = props.inlineMode,
                alphaOn = props.alphaEnabled,
                onApply = { color -> props.onSharedApply(target, color) },
                onCommitted = props.onCommitted,
            )
        }
    })
}

@UiComponent
private fun UiScope.colorPickerStatus(lastCommit: String, sharedA: RgbaColor, sharedB: RgbaColor) {
    text("Last commit: $lastCommit", { style = { color = DEMO_MUTED } })
    text("A=${colorLabel(sharedA)}", { style = { color = DEMO_MUTED } })
    text("B=${colorLabel(sharedB)}", { style = { color = DEMO_MUTED } })
}

/**
 * Retargets the one shared [ColorPickerPopupManager] at whichever swatch was clicked. Not a `UiScope` extension and
 * emits no DOM - it only drives the manager, so it stays outside the component tree.
 */
private fun openSharedColorPicker(
    manager: ColorPickerPopupManager,
    target: String,
    mouseX: Int,
    mouseY: Int,
    current: RgbaColor,
    formatMode: ColorFormatMode,
    alphaOn: Boolean,
    onApply: (RgbaColor) -> Unit,
    onCommitted: (RgbaColor) -> Unit,
) {
    manager.open(
        anchorRect = Rect(mouseX, mouseY, 1, 1),
        title = "Shared Picker [$target]",
        state =
            ColorPickerState(
                color = current,
                previous = current,
                mode = formatMode,
                alphaEnabled = alphaOn,
                closeOnSelect = false,
            ),
        closeOnOutsideClick = false,
        onPreview = { color -> onApply(color) },
        onChange = { color -> onApply(color) },
        onCommit = { color ->
            onApply(color)
            onCommitted(color)
        },
    )
}

private fun colorLabel(color: RgbaColor): String =
    ColorTextCodec.format(color, ColorFormatMode.HEX, includeAlpha = true)
