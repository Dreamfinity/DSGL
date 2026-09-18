package org.dreamfinity.dsgl.mcForge1710.demo.sections.mcfeatures

import org.dreamfinity.dsgl.core.DsglColors
import org.dreamfinity.dsgl.core.dom.elements.*
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.event.*
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.*
import org.dreamfinity.dsgl.mcForge1710.McItemStackRef
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED
import kotlin.math.roundToLong

private const val DEFAULT_ROT_Y = 160.0
private const val DEFAULT_ROT_X = -11.0
private const val SELECTED_SCALE_BACKGROUND = 0xFF2F556E
private const val YAW_STEP = 15.0
private const val PITCH_STEP = 10.0

private val guiScaleChoices = listOf(0 to "Auto", 1 to "1x", 2 to "2x", 3 to "3x", 4 to "4x")

data class McFeaturesSection(
    val viewportWidthPx: Int,
    val viewportHeightPx: Int,
    val mediaReady: Boolean,
    val resourceImageSource: String,
    val fileImageSource: String,
    val httpImageSource: String,
    val flatItemRef: McItemStackRef,
    val blockItemRef: McItemStackRef,
    val clippingScrollDemoText: String,
    val onClippingScrollDemoTextChange: (String) -> Unit,
    val currentGuiScale: () -> Int,
    val guiScaleLabel: (Int) -> String,
    val setGuiScale: (Int) -> Unit,
    val cycleGuiScale: (Int) -> Unit,
    val onLogHook: (String, Event, String?) -> Unit,
)

@UiComponent
fun UiScope.mcFeaturesSection(props: McFeaturesSection) {
    var itemRotY by useState(DEFAULT_ROT_Y)
    var itemRotX by useState(DEFAULT_ROT_X)

    val guiScaleValue = props.currentGuiScale()

    div({
        key = "section.mcFeatures"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        mcFeaturesHeader(props, guiScaleValue)
        mcGuiScaleControls(guiScaleValue, props.setGuiScale, props.cycleGuiScale)
        mcPixelBoard(props, itemRotY, itemRotX)
        mcImageSources(props)
        mcItemRow(props, itemRotY, itemRotX)
        mcRotationControls(
            rotY = itemRotY,
            rotX = itemRotX,
            onRotYChange = { next -> itemRotY = next },
            onRotXChange = { next -> itemRotX = next },
            onLogRotY = { event, label -> props.onLogHook(label, event, "rotY=${rotYLongOf(itemRotY)}") },
            onLogRotX = { event, label -> props.onLogHook(label, event, "rotX=${rotXLongOf(itemRotX)}") },
        )
        mcRotationButtons(
            onAdjustYaw = { delta -> itemRotY = normalizedYaw(itemRotY, delta) },
            onAdjustPitch = { delta ->
                itemRotX = clampedPitch(itemRotX, delta)
                // Not a no-op: the yaw slider tops out at exactly 360, and the pre-split `adjustItemRotation`
                // rewrote both axes, so any rotation step folded 360 back to 0. Keep that.
                itemRotY = normalizedYaw(itemRotY, 0.0)
            },
            onReset = {
                itemRotY = DEFAULT_ROT_Y
                itemRotX = DEFAULT_ROT_X
            },
        )
        mcRotationReadout(itemRotY, itemRotX)
    }
}

@UiComponent
private fun UiScope.mcFeaturesHeader(props: McFeaturesSection, guiScaleValue: Int) {
    text(
        "DSGL viewport=${props.viewportWidthPx}x${props.viewportHeightPx}px, guiScale=${
            props.guiScaleLabel(
                guiScaleValue,
            )
        }",
        { style = { color = DsglColors.WHITE } },
    )
    text(
        "Change guiScale below: vanilla UI changes, DSGL layout should stay pixel-stable.",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
private fun UiScope.mcGuiScaleControls(
    guiScaleValue: Int,
    onSetGuiScale: (Int) -> Unit,
    onCycleGuiScale: (Int) -> Unit,
) {
    div({
        key = "mc.guiScale.controls"
        style = {
            gap = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        guiScaleChoices.forEach { (scale, label) ->
            button(label, {
                style {
                    backgroundColor =
                        if (guiScaleValue == scale) SELECTED_SCALE_BACKGROUND.toInt() else DsglColors.BUTTON
                }
                onMouseClick = { onSetGuiScale(scale) }
            })
        }
        button("-", {
            onMouseClick = { onCycleGuiScale(-1) }
        })
        button("+", {
            onMouseClick = { onCycleGuiScale(1) }
        })
    }
}

@UiComponent
private fun UiScope.mcPixelBoard(props: McFeaturesSection, rotY: Double, rotX: Double) {
    text("Pixel board (1px borders) + nested layout + clipping + ItemStack positioning")
    div({
        key = "mc.pixel.board"
        style = {
            width = 100.percent
            maxWidth = 360.px
            padding = 4.px
            border {
                width = 1.px
                color = 0xFF5D6A76.toInt()
            }
            backgroundColor = 0xFF1A222A.toInt()
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        mcPixelGrid()
        mcPixelBoardContent(props, rotY, rotX)
    }
}

@UiComponent
private fun UiScope.mcPixelGrid() {
    for (row in 0 until 4) {
        div({
            style = {
                gap = 2.px
                display = Display.Flex
                flexDirection = FlexDirection.Row
            }
        }) {
            for (col in 0 until 8) {
                div({
                    style = {
                        width = 18.px
                        height = 10.px
                        border {
                            width = 1.px
                            color = 0xFF3F4B56.toInt()
                        }
                        backgroundColor =
                            if ((row + col) % 2 == 0) 0xFF1F2D38.toInt() else 0xFF243544.toInt()
                    }
                }) {}
            }
        }
    }
}

@UiComponent
private fun UiScope.mcPixelBoardContent(props: McFeaturesSection, rotY: Double, rotX: Double) {
    div({
        key = "mc.pixel.board.content"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        mcPixelNestedItems(props, rotY, rotX)
        textarea({
            key = "mc.pixel.clip.textarea"
            placeholder = "Clipped/scrollable viewport check"
            value = props.clippingScrollDemoText
            style = {
                flexGrow = 1f
                minWidth = 96.px
                height = 102.px
            }
            onInput = { event ->
                props.onClippingScrollDemoTextChange(event.value)
            }
            onValueChange = { event ->
                props.onClippingScrollDemoTextChange(event.value)
            }
        })
    }
}

@UiComponent
private fun UiScope.mcPixelNestedItems(props: McFeaturesSection, rotY: Double, rotX: Double) {
    div({
        key = "mc.pixel.board.nested"
        style = {
            width = 160.px
            height = 102.px
            padding = 4.px
            border {
                width = 1.px
                color = 0xFF6A7784.toInt()
            }
            backgroundColor = 0xFF111922.toInt()
            gap = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        div({
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                justifyContent = JustifyContent.SpaceBetween
            }
        }) {
            itemStack(props.flatItemRef, {
                key = "mc.pixel.item.topLeft"
                size = 16
                style = { width = 18.px }
            })
            itemStack(props.blockItemRef, {
                key = "mc.pixel.item.topRight"
                size = 16
                rotYDeg = rotY
                rotXDeg = rotX
                style = { width = 18.px }
            })
        }
        div({
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                justifyContent = JustifyContent.Center
                alignItems = AlignItems.Center
            }
        }) {
            itemStack(props.blockItemRef, {
                key = "mc.pixel.item.center"
                size = 20
                rotYDeg = rotY
                rotXDeg = rotX
                style = {
                    width = 28.px
                    transform {
                        rotate(5f)
                    }
                }
            })
        }
        div({
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                justifyContent = JustifyContent.SpaceBetween
            }
        }) {
            itemStack(props.flatItemRef, {
                key = "mc.pixel.item.bottomLeft"
                size = 16
                style = { width = 18.px }
            })
            itemStack(props.flatItemRef, {
                key = "mc.pixel.item.bottomRight"
                size = 16
                style = { width = 18.px }
            })
        }
    }
}

@UiComponent
private fun UiScope.mcImageSources(props: McFeaturesSection) {
    text("Image sources: resource + file:// + http(s):// cached path.")
    text(
        "mediaReady=${props.mediaReady} file=${if (props.mediaReady) "prepared" else "failed"}",
        { style = { color = DEMO_MUTED } },
    )
    div({
        style = {
            gap = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        mcImageColumn("mc.image.resource", "Resource", props.resourceImageSource)
        mcImageColumn("mc.image.file", "file://", props.fileImageSource)
        mcImageColumn("mc.image.http", "http://", props.httpImageSource)
    }
}

@UiComponent
private fun UiScope.mcImageColumn(imageKey: String, caption: String, source: String) {
    div({
        key = "$imageKey.col"
        style = {
            gap = 2.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        text(caption, { style = { color = DEMO_MUTED } })
        img(source, {
            key = imageKey
            style = {
                width = 36.px
                height = 36.px
                border {
                    width = 1.px
                    color = 0xFF66737F.toInt()
                }
            }
        })
    }
}

@UiComponent
private fun UiScope.mcItemRow(props: McFeaturesSection, rotY: Double, rotX: Double) {
    text("Item stack render modes (2D item + 3D block)")
    div({
        key = "mc.items.row"
        style = {
            gap = 10.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        itemStack(props.flatItemRef, {
            size = 18
            key = "mc.item.2d"
            style = {
                width = 64.px
                border {
                    width = 1.px
                    color = 0xFF586A7A.toInt()
                }
            }
        })
        itemStack(props.blockItemRef, {
            size = 20
            rotYDeg = rotY
            rotXDeg = rotX
            key = "mc.item.3d"
            style = {
                width = 70.px
                border {
                    width = 1.px
                    color = 0xFF586A7A.toInt()
                }
            }
        })
    }
}

@UiComponent
private fun UiScope.mcRotationControls(
    rotY: Double,
    rotX: Double,
    onRotYChange: (Double) -> Unit,
    onRotXChange: (Double) -> Unit,
    onLogRotY: (Event, String) -> Unit,
    onLogRotX: (Event, String) -> Unit,
) {
    text("Rotation controls (drag sliders or use step buttons)")
    text(
        "Drag outside slider bounds: value should keep updating until mouse up.",
        { style = { color = DEMO_MUTED } },
    )
    input(
        InputType.Range(
            value = rotYLongOf(rotY),
            min = 0,
            max = 360,
            step = 5,
        ),
        {
            key = "mc.rotation.slider.yaw"
            style = { width = 100.percent }
            onMouseDown = { event ->
                onLogRotY(event, "mc.rotY.onMouseDown")
            }
            onMouseUp = { event ->
                onLogRotY(event, "mc.rotY.onMouseUp")
            }
            onInput = { event ->
                val next = (event.parsedValue as? Long) ?: event.value.toLongOrNull() ?: rotYLongOf(rotY)
                onRotYChange(next.toDouble())
                onLogRotY(event, "mc.rotY.onInput")
            }
            onValueChange = { event ->
                val next = (event.parsedValue as? Long) ?: event.value.toLongOrNull() ?: rotYLongOf(rotY)
                onRotYChange(next.toDouble())
                onLogRotY(event, "mc.rotY.onChange")
            }
        },
    )
    input(
        InputType.Range(
            value = rotXLongOf(rotX),
            min = -89,
            max = 89,
            step = 1,
        ),
        {
            key = "mc.rotation.slider.pitch"
            style = { width = 100.percent }
            onMouseDown = { event ->
                onLogRotX(event, "mc.rotX.onMouseDown")
            }
            onMouseUp = { event ->
                onLogRotX(event, "mc.rotX.onMouseUp")
            }
            onInput = { event ->
                val next = (event.parsedValue as? Long) ?: event.value.toLongOrNull() ?: rotXLongOf(rotX)
                onRotXChange(next.toDouble())
                onLogRotX(event, "mc.rotX.onInput")
            }
            onValueChange = { event ->
                val next = (event.parsedValue as? Long) ?: event.value.toLongOrNull() ?: rotXLongOf(rotX)
                onRotXChange(next.toDouble())
                onLogRotX(event, "mc.rotX.onChange")
            }
        },
    )
}

@UiComponent
private fun UiScope.mcRotationButtons(
    onAdjustYaw: (Double) -> Unit,
    onAdjustPitch: (Double) -> Unit,
    onReset: () -> Unit,
) {
    div({
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button("Y-15", {
            onMouseClick = { onAdjustYaw(-YAW_STEP) }
        })
        button("Y+15", {
            onMouseClick = { onAdjustYaw(YAW_STEP) }
        })
        button("X-10", {
            onMouseClick = { onAdjustPitch(-PITCH_STEP) }
        })
        button("X+10", {
            onMouseClick = { onAdjustPitch(PITCH_STEP) }
        })
        button("Reset", {
            onMouseClick = { onReset() }
        })
    }
}

@UiComponent
private fun UiScope.mcRotationReadout(rotY: Double, rotX: Double) {
    text(
        "rotY=${rotYLongOf(rotY)} rotX=${rotXLongOf(rotX)}",
        { style = { color = DEMO_MUTED } },
    )
}

private fun rotYLongOf(rotY: Double): Long = rotY.roundToLong().coerceIn(0L, 360L)

private fun rotXLongOf(rotX: Double): Long = rotX.roundToLong().coerceIn(-89L, 89L)

private fun normalizedYaw(current: Double, deltaY: Double): Double {
    var normalized = (current + deltaY) % 360.0
    if (normalized < 0.0) normalized += 360.0
    return normalized
}

private fun clampedPitch(current: Double, deltaX: Double): Double = (current + deltaX).coerceIn(-89.0, 89.0)
