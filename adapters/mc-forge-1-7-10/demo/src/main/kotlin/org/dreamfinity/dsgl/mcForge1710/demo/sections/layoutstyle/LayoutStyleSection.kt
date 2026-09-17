package org.dreamfinity.dsgl.mcForge1710.demo.sections.layoutstyle

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.event.Event
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.event.MouseDragEvent
import org.dreamfinity.dsgl.core.hooks.ref.Ref
import org.dreamfinity.dsgl.core.hooks.ref.useRef
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_SURFACE_ALT
import kotlin.math.abs

private const val STACK_LAYER_WIDTH = 148
private const val STACK_LAYER_HEIGHT = 26
private const val STACK_LAYER_START_X = 8
private const val STACK_LAYER_START_Y = 92
private const val FIXED_BOX_SIZE = 24
private const val LARGE_GAP = 10
private const val COMPACT_GAP = 3

/** State and callbacks for the absolutely-placed drag layer that overlaps the styling column. */
private data class StackLayerProps(
    val x: Int,
    val y: Int,
    val dragging: Boolean,
    val anchorXRef: Ref<Int>,
    val anchorYRef: Ref<Int>,
    val movedRef: Ref<Boolean>,
    val onDraggingChange: (Boolean) -> Unit,
    val onMove: (Int, Int) -> Unit,
    val onClick: (Event) -> Unit,
)

@UiComponent
fun UiScope.layoutStyleSection(onInfo: (String) -> Unit, onLogHook: (String, Event, String?) -> Unit) {
    var stackLayerEnabled by useState(true)
    var stackLayerX by useState(STACK_LAYER_START_X)
    var stackLayerY by useState(STACK_LAYER_START_Y)
    var stackLayerDragging by useState(false)
    var stackLayerClicks by useState(0)

    val stackLayerDragAnchorXRef by useRef(0)
    val stackLayerDragAnchorYRef by useRef(0)
    val stackLayerDragMovedRef by useRef(false)

    div({
        key = "section.layoutStyle.stack"
        overlapChildren = true
        style = {
            width = 100.percent
            gap = 0.px
        }
    }) {
        layoutStyleColumn(
            stackEnabled = stackLayerEnabled,
            stackX = stackLayerX,
            stackY = stackLayerY,
            stackClicks = stackLayerClicks,
            onToggleStack = {
                stackLayerEnabled = !stackLayerEnabled
                onInfo("Layout: stackLayer=$stackLayerEnabled")
            },
            onResetStack = {
                stackLayerX = STACK_LAYER_START_X
                stackLayerY = STACK_LAYER_START_Y
                stackLayerDragging = false
                stackLayerDragMovedRef.current = false
                onInfo("Layout: stack layer reset")
            },
            onInfo = onInfo,
            onLogHook = onLogHook,
        )

        if (stackLayerEnabled) {
            layoutStackLayer(
                StackLayerProps(
                    x = stackLayerX,
                    y = stackLayerY,
                    dragging = stackLayerDragging,
                    anchorXRef = stackLayerDragAnchorXRef,
                    anchorYRef = stackLayerDragAnchorYRef,
                    movedRef = stackLayerDragMovedRef,
                    onDraggingChange = { next -> stackLayerDragging = next },
                    onMove = { nextX, nextY ->
                        stackLayerX = nextX
                        stackLayerY = nextY
                    },
                    onClick = { event ->
                        stackLayerClicks += 1
                        onLogHook("stackLayer.onMouseClick", event, "stackLayerClicks=$stackLayerClicks")
                    },
                ),
            )
        }
    }
}

@UiComponent
private fun UiScope.layoutStyleColumn(
    stackEnabled: Boolean,
    stackX: Int,
    stackY: Int,
    stackClicks: Int,
    onToggleStack: () -> Unit,
    onResetStack: () -> Unit,
    onInfo: (String) -> Unit,
    onLogHook: (String, Event, String?) -> Unit,
) {
    var styleUseMargin by useState(true)
    var styleUsePadding by useState(true)
    var styleUseBorder by useState(true)
    var styleLargeGap by useState(false)
    var styleFixedSize by useState(false)

    val demoGap = if (styleLargeGap) LARGE_GAP else COMPACT_GAP
    val fixedSize = if (styleFixedSize) FIXED_BOX_SIZE else null

    div({
        key = "section.layoutStyle"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        text(
            "Toggle values and click boxes to verify row/column behavior.",
            { style = { color = DEMO_MUTED } },
        )
        layoutSizeControls(
            largeGap = styleLargeGap,
            fixedSizeOn = styleFixedSize,
            onToggleGap = {
                styleLargeGap = !styleLargeGap
                onInfo("Layout: gap=${if (styleLargeGap) "large" else "compact"}")
            },
            onToggleFixedSize = {
                styleFixedSize = !styleFixedSize
                onInfo("Layout: fixedSize=$styleFixedSize")
            },
        )
        layoutRowDemo(demoGap, fixedSize, onLogHook)
        layoutColumnDemo(demoGap, styleFixedSize, onLogHook)
        layoutBoxModelControls(
            useMargin = styleUseMargin,
            usePadding = styleUsePadding,
            useBorder = styleUseBorder,
            onToggleMargin = { styleUseMargin = !styleUseMargin },
            onTogglePadding = { styleUsePadding = !styleUsePadding },
            onToggleBorder = { styleUseBorder = !styleUseBorder },
        )
        layoutStyleTarget(styleUseMargin, styleUsePadding, styleUseBorder, onLogHook)
        layoutStackControls(stackEnabled, stackX, stackY, stackClicks, onToggleStack, onResetStack)
    }
}

@UiComponent
private fun UiScope.layoutSizeControls(
    largeGap: Boolean,
    fixedSizeOn: Boolean,
    onToggleGap: () -> Unit,
    onToggleFixedSize: () -> Unit,
) {
    div({
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button(
            if (largeGap) "Gap: Large" else "Gap: Compact",
            {
                onMouseClick = { onToggleGap() }
            },
        )
        button(if (fixedSizeOn) "Size: Fixed" else "Size: Auto", {
            onMouseClick = { onToggleFixedSize() }
        })
    }
}

@UiComponent
private fun UiScope.layoutRowDemo(gapPx: Int, fixedSize: Int?, onLogHook: (String, Event, String?) -> Unit) {
    div({
        style = {
            key = "layout.row.demo"
            gap = gapPx.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        repeat(3) { index ->
            div({
                key = "layout.row.box.$index"
                onMouseClick = { event ->
                    onLogHook("layout.row.onMouseClick", event, "box=$index")
                }
                style = {
                    width = fixedSize?.px
                    height = fixedSize?.px
                    padding = 2.px
                    backgroundColor = 0xFF3A4A5A.toInt()
                    border {
                        width = 1.px
                        color = 0xFF5E89B5.toInt()
                    }
                }
            }) {
                text("R${index + 1}")
            }
        }
    }
}

@UiComponent
private fun UiScope.layoutColumnDemo(gapPx: Int, fixedSizeOn: Boolean, onLogHook: (String, Event, String?) -> Unit) {
    div({
        style = {
            key = "layout.column.demo"
            gap = gapPx.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        repeat(3) { index ->
            div({
                key = "layout.column.box.$index"
                onMouseClick = { event ->
                    onLogHook("layout.column.onMouseClick", event, "box=$index")
                }
                style = {
                    width = if (fixedSizeOn) 72.px else null
                    padding = 2.px
                    backgroundColor = 0xFF43404F.toInt()
                    border {
                        width = 1.px
                        color = 0xFF786AA6.toInt()
                    }
                }
            }) {
                text("Column box ${index + 1}")
            }
        }
    }
}

@UiComponent
private fun UiScope.layoutBoxModelControls(
    useMargin: Boolean,
    usePadding: Boolean,
    useBorder: Boolean,
    onToggleMargin: () -> Unit,
    onTogglePadding: () -> Unit,
    onToggleBorder: () -> Unit,
) {
    div({
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button(if (useMargin) "Margin ON" else "Margin OFF", {
            onMouseClick = { onToggleMargin() }
        })
        button(if (usePadding) "Padding ON" else "Padding OFF", {
            onMouseClick = { onTogglePadding() }
        })
        button(if (useBorder) "Border ON" else "Border OFF", {
            onMouseClick = { onToggleBorder() }
        })
    }
}

@UiComponent
private fun UiScope.layoutStyleTarget(
    useMargin: Boolean,
    usePadding: Boolean,
    useBorder: Boolean,
    onLogHook: (String, Event, String?) -> Unit,
) {
    div({
        key = "layout.style.target"
        onMouseClick = { event ->
            onLogHook("layout.style.onMouseClick", event, null)
        }
        style = {
            width = 100.percent
            backgroundColor = DEMO_SURFACE_ALT
            if (useMargin) {
                margin {
                    top = 4.px
                    right = 0.px
                    bottom = 0.px
                    left = 8.px
                }
            }
            if (usePadding) padding { all(4.px) }
            if (useBorder) {
                border {
                    width = 1.px
                    color = 0xFF90A4AE.toInt()
                }
            }
        }
    }) {
        text("Style target (margin/padding/border)")
        text(
            "margin=$useMargin padding=$usePadding border=$useBorder",
            { style = { color = DEMO_MUTED } },
        )
    }
}

@UiComponent
private fun UiScope.layoutStackControls(
    stackEnabled: Boolean,
    stackX: Int,
    stackY: Int,
    stackClicks: Int,
    onToggleStack: () -> Unit,
    onResetStack: () -> Unit,
) {
    div({
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button(if (stackEnabled) "Stack Layer ON" else "Stack Layer OFF", {
            onMouseClick = { onToggleStack() }
        })
        button("Reset Stack Layer", {
            onMouseClick = { onResetStack() }
        })
        text(
            "Stack layer: $stackX,$stackY clicks=$stackClicks",
            { style = { color = DEMO_MUTED } },
        )
    }
}

@UiComponent
private fun UiScope.layoutStackLayer(props: StackLayerProps) {
    div({
        key = "layout.stack.layer"
        onMouseDown = onMouseDown@{ event ->
            if (event.mouseButton != MouseButton.LEFT) return@onMouseDown
            val stackLayerNode = findNodeInPath(event.target, "layout.stack.layer") ?: return@onMouseDown
            props.onDraggingChange(true)
            props.anchorXRef.current =
                (event.mouseX - stackLayerNode.bounds.x).coerceIn(
                    0,
                    stackLayerNode.bounds.width
                        .coerceAtLeast(1),
                )
            props.anchorYRef.current =
                (event.mouseY - stackLayerNode.bounds.y).coerceIn(
                    0,
                    stackLayerNode.bounds.height
                        .coerceAtLeast(1),
                )
            props.movedRef.current = false
        }
        onMouseDrag = { event ->
            updateStackLayerDrag(
                event = event,
                stackLayerWidth = STACK_LAYER_WIDTH,
                stackLayerHeight = STACK_LAYER_HEIGHT,
                isDragging = props.dragging,
                currentX = props.x,
                currentY = props.y,
                anchorX = props.anchorXRef.current ?: 0,
                anchorY = props.anchorYRef.current ?: 0,
            ) { nextX, nextY, moved ->
                if (moved) {
                    props.movedRef.current = true
                }
                if (nextX != props.x || nextY != props.y) {
                    props.onMove(nextX, nextY)
                }
            }
        }
        onMouseUp = onMouseUp@{ event ->
            if (!props.dragging) return@onMouseUp
            if (event.mouseButton == MouseButton.LEFT && !(props.movedRef.current ?: false)) {
                props.onClick(event)
            }
            props.onDraggingChange(false)
            props.movedRef.current = false
        }
        style = {
            width = STACK_LAYER_WIDTH.px
            height = STACK_LAYER_HEIGHT.px
            backgroundColor = 0xCC5A3131.toInt()
            margin {
                top = props.y.px
                right = 0.px
                bottom = 0.px
                left = props.x.px
            }
            padding { all(4.px) }
            border {
                width = 1.px
                color = 0xFF8D4848.toInt()
            }
        }
    }) {
        text(
            if (props.dragging) "Stack layer (dragging...)" else "Stack layer (drag me)",
            { style = { color = 0xFFF5F7FA.toInt() } },
        )
    }
}

private fun updateStackLayerDrag(
    event: MouseDragEvent,
    stackLayerWidth: Int,
    stackLayerHeight: Int,
    isDragging: Boolean,
    currentX: Int,
    currentY: Int,
    anchorX: Int,
    anchorY: Int,
    onUpdate: (nextX: Int, nextY: Int, moved: Boolean) -> Unit,
) {
    if (!isDragging) return
    val stackNode = findNodeInPath(event.target, "section.layoutStyle.stack") ?: return
    val currentMouseX = event.lastMouseX + event.dx
    val currentMouseY = event.lastMouseY + event.dy
    val maxX = (stackNode.bounds.width - stackLayerWidth - 2).coerceAtLeast(0)
    val maxY = (stackNode.bounds.height - stackLayerHeight - 2).coerceAtLeast(0)
    val nextX = (currentMouseX - stackNode.bounds.x - anchorX).coerceIn(0, maxX)
    val nextY = (currentMouseY - stackNode.bounds.y - anchorY).coerceIn(0, maxY)
    val moved = abs(nextX - currentX) > 0 || abs(nextY - currentY) > 0
    onUpdate(nextX, nextY, moved)
}

private fun findNodeInPath(start: DOMNode?, key: Any): DOMNode? {
    var current = start
    while (current != null) {
        if (current.key == key) return current
        current = current.parent
    }
    return null
}
