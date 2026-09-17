package org.dreamfinity.dsgl.mcForge1710.demo.sections.overflowscroll

import org.dreamfinity.dsgl.core.dom.elements.InputType
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.Overflow
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

private const val VIEWPORT_MIN_WIDTH = 88
private const val VIEWPORT_MAX_WIDTH = 260
private const val VIEWPORT_MIN_HEIGHT = 56
private const val VIEWPORT_MAX_HEIGHT = 180
private const val CONTENT_MIN_WIDTH = 60
private const val CONTENT_MAX_WIDTH = 420
private const val CONTENT_MIN_HEIGHT = 48
private const val CONTENT_MAX_HEIGHT = 420

private const val DEFAULT_VIEWPORT_WIDTH = 118L
private const val DEFAULT_VIEWPORT_HEIGHT = 76L
private const val DEFAULT_CONTENT_WIDTH = 132L
private const val DEFAULT_CONTENT_HEIGHT = 126L

private val OVERFLOW_MODES =
    listOf(
        Overflow.Visible,
        Overflow.Hidden,
        Overflow.Scroll,
        Overflow.Auto,
    )

/**
 * Every input `overflowDemoCard` needs. A data class rather than a parameter list so `LongParameterList`
 * (`ignoreDataClasses: true`) stays satisfied at eleven inputs - same shape as `ControlsProps` in
 * `PositionedLayoutSection`.
 */
private data class OverflowDemoCardProps(
    val title: String,
    val note: String,
    val viewportWidth: Int,
    val viewportHeight: Int,
    val contentWidth: Int,
    val contentHeight: Int,
    val overflowX: Overflow,
    val overflowY: Overflow,
    val keyPrefix: String,
    val onVisibleClick: () -> Unit,
    val onEdgeClick: () -> Unit,
)

private fun Overflow.label(): String =
    when (this) {
        Overflow.Visible -> "visible"
        Overflow.Hidden -> "hidden"
        Overflow.Scroll -> "scroll"
        Overflow.Auto -> "auto"
    }

private fun nextOverflow(current: Overflow): Overflow {
    val idx = OVERFLOW_MODES.indexOf(current)
    if (idx < 0) return OVERFLOW_MODES.first()
    return OVERFLOW_MODES[(idx + 1) % OVERFLOW_MODES.size]
}

@UiComponent
fun UiScope.overflowScrollSection(onInfo: (String) -> Unit) {
    var overflowDemoOverflowX by useState(Overflow.Auto)
    var overflowDemoOverflowY by useState(Overflow.Auto)
    var overflowDemoViewportWidth by useState(DEFAULT_VIEWPORT_WIDTH)
    var overflowDemoViewportHeight by useState(DEFAULT_VIEWPORT_HEIGHT)
    var overflowDemoContentWidth by useState(DEFAULT_CONTENT_WIDTH)
    var overflowDemoContentHeight by useState(DEFAULT_CONTENT_HEIGHT)
    var overflowDemoVisibleClicks by useState(0)
    var overflowDemoEdgeClicks by useState(0)

    val viewportWidth = overflowDemoViewportWidth.toInt().coerceIn(VIEWPORT_MIN_WIDTH, VIEWPORT_MAX_WIDTH)
    val viewportHeight = overflowDemoViewportHeight.toInt().coerceIn(VIEWPORT_MIN_HEIGHT, VIEWPORT_MAX_HEIGHT)
    val demoContentWidth = overflowDemoContentWidth.toInt().coerceIn(CONTENT_MIN_WIDTH, CONTENT_MAX_WIDTH)
    val demoContentHeight = overflowDemoContentHeight.toInt().coerceIn(CONTENT_MIN_HEIGHT, CONTENT_MAX_HEIGHT)

    div({
        key = "section.overflowScroll"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
            overflowY = Overflow.Auto
        }
    }) {
        overflowIntro()
        overflowModeControls(
            overflowX = overflowDemoOverflowX,
            overflowY = overflowDemoOverflowY,
            onCycleX = {
                overflowDemoOverflowX = nextOverflow(overflowDemoOverflowX)
                onInfo("Overflow demo x=${overflowDemoOverflowX.label()}")
            },
            onCycleY = {
                overflowDemoOverflowY = nextOverflow(overflowDemoOverflowY)
                onInfo("Overflow demo y=${overflowDemoOverflowY.label()}")
            },
            onReset = {
                overflowDemoOverflowX = Overflow.Auto
                overflowDemoOverflowY = Overflow.Auto
                overflowDemoViewportWidth = DEFAULT_VIEWPORT_WIDTH
                overflowDemoViewportHeight = DEFAULT_VIEWPORT_HEIGHT
                overflowDemoContentWidth = DEFAULT_CONTENT_WIDTH
                overflowDemoContentHeight = DEFAULT_CONTENT_HEIGHT
                overflowDemoVisibleClicks = 0
                overflowDemoEdgeClicks = 0
                onInfo("Overflow demo reset")
            },
        )
        overflowSizeControls(
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            contentWidth = demoContentWidth,
            contentHeight = demoContentHeight,
            onViewportWidth = { next -> overflowDemoViewportWidth = next },
            onViewportHeight = { next -> overflowDemoViewportHeight = next },
            onContentWidth = { next -> overflowDemoContentWidth = next },
            onContentHeight = { next -> overflowDemoContentHeight = next },
        )
        overflowClickCounters(overflowDemoVisibleClicks, overflowDemoEdgeClicks)
        overflowLabCard(
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            contentWidth = demoContentWidth,
            contentHeight = demoContentHeight,
            overflowX = overflowDemoOverflowX,
            overflowY = overflowDemoOverflowY,
            onVisibleClick = {
                overflowDemoVisibleClicks += 1
                onInfo("Overflow demo visible click")
            },
            onEdgeClick = {
                overflowDemoEdgeClicks += 1
                onInfo("Overflow demo edge click")
            },
        )
        overflowPresetCards()
    }
}

@UiComponent
private fun UiScope.overflowIntro() {
    text("Overflow/scroll viewport playground")
    text(
        "Scrollbar presence is state-only for now, but gutters already reduce viewport size.",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
private fun UiScope.overflowModeControls(
    overflowX: Overflow,
    overflowY: Overflow,
    onCycleX: () -> Unit,
    onCycleY: () -> Unit,
    onReset: () -> Unit,
) {
    div({
        key = "section.overflowScroll.controls"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            gap = 4.px
        }
    }) {
        button("overflow-x: ${overflowX.label()}", {
            onMouseClick = { onCycleX() }
        })
        button("overflow-y: ${overflowY.label()}", {
            onMouseClick = { onCycleY() }
        })
        button("Reset", {
            onMouseClick = { onReset() }
        })
    }
}

@UiComponent
private fun UiScope.overflowSizeControls(
    viewportWidth: Int,
    viewportHeight: Int,
    contentWidth: Int,
    contentHeight: Int,
    onViewportWidth: (Long) -> Unit,
    onViewportHeight: (Long) -> Unit,
    onContentWidth: (Long) -> Unit,
    onContentHeight: (Long) -> Unit,
) {
    overflowRangeRow(
        nodeKey = "section.overflowScroll.viewportWidth",
        caption = "Viewport width",
        value = viewportWidth,
        min = VIEWPORT_MIN_WIDTH,
        max = VIEWPORT_MAX_WIDTH,
        onChange = onViewportWidth,
    )
    overflowRangeRow(
        nodeKey = "section.overflowScroll.viewportHeight",
        caption = "Viewport height",
        value = viewportHeight,
        min = VIEWPORT_MIN_HEIGHT,
        max = VIEWPORT_MAX_HEIGHT,
        onChange = onViewportHeight,
    )
    overflowRangeRow(
        nodeKey = "section.overflowScroll.contentWidth",
        caption = "Content width",
        value = contentWidth,
        min = CONTENT_MIN_WIDTH,
        max = CONTENT_MAX_WIDTH,
        onChange = onContentWidth,
    )
    overflowRangeRow(
        nodeKey = "section.overflowScroll.contentHeight",
        caption = "Content height",
        value = contentHeight,
        min = CONTENT_MIN_HEIGHT,
        max = CONTENT_MAX_HEIGHT,
        onChange = onContentHeight,
    )
}

private fun UiScope.overflowRangeRow(
    nodeKey: String,
    caption: String,
    value: Int,
    min: Int,
    max: Int,
    onChange: (Long) -> Unit,
) {
    input(
        InputType.Range(
            value = value.toLong(),
            min = min.toLong(),
            max = max.toLong(),
            step = 2,
        ),
        {
            key = nodeKey
            style = { width = 100.percent }
            onInput = { event ->
                val next = (event.parsedValue as? Long) ?: event.value.toLongOrNull() ?: value.toLong()
                onChange(next.coerceIn(min.toLong(), max.toLong()))
            }
        },
    )
    text("$caption = $value", { style = { color = DEMO_MUTED } })
}

@UiComponent
private fun UiScope.overflowClickCounters(visibleClicks: Int, edgeClicks: Int) {
    text(
        "Clicks: visible=$visibleClicks edge=$edgeClicks (edge click only when visible)",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
private fun UiScope.overflowLabCard(
    viewportWidth: Int,
    viewportHeight: Int,
    contentWidth: Int,
    contentHeight: Int,
    overflowX: Overflow,
    overflowY: Overflow,
    onVisibleClick: () -> Unit,
    onEdgeClick: () -> Unit,
) {
    overflowDemoCard(
        OverflowDemoCardProps(
            title = "Interactive lab",
            note = "Switch overflow-x/y and sizes; verify clipping and gutter-driven viewport changes.",
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            contentWidth = contentWidth,
            contentHeight = contentHeight,
            overflowX = overflowX,
            overflowY = overflowY,
            keyPrefix = "section.overflowScroll.lab",
            onVisibleClick = onVisibleClick,
            onEdgeClick = onEdgeClick,
        ),
    )
}

@UiComponent
private fun UiScope.overflowPresetCards() {
    overflowDemoCard(
        OverflowDemoCardProps(
            title = "Preset: overflow=scroll",
            note = "Both axes reserve gutter even if content mostly fits.",
            viewportWidth = 118,
            viewportHeight = 76,
            contentWidth = 110,
            contentHeight = 68,
            overflowX = Overflow.Scroll,
            overflowY = Overflow.Scroll,
            keyPrefix = "section.overflowScroll.preset.scroll",
            onVisibleClick = {},
            onEdgeClick = {},
        ),
    )
    overflowDemoCard(
        OverflowDemoCardProps(
            title = "Preset: cross-axis forcing (auto/auto)",
            note = "Tall content triggers vertical gutter, reduced width can then trigger horizontal overflow.",
            viewportWidth = 118,
            viewportHeight = 76,
            contentWidth = 102,
            contentHeight = 156,
            overflowX = Overflow.Auto,
            overflowY = Overflow.Auto,
            keyPrefix = "section.overflowScroll.preset.cross",
            onVisibleClick = {},
            onEdgeClick = {},
        ),
    )
}

@UiComponent
private fun UiScope.overflowDemoCard(props: OverflowDemoCardProps) {
    div({
        key = "${props.keyPrefix}.card"
        style = {
            width = 100.percent
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = 2.px
            padding = 2.px
            backgroundColor = 0xFF2B3440.toInt()
            border {
                width = 1.px
                color = 0xFF5E7286.toInt()
            }
        }
    }) {
        text(props.title)
        text(props.note, { style = { color = DEMO_MUTED } })
        text(
            "viewport=${props.viewportWidth}x${props.viewportHeight} " +
                "content=${props.contentWidth}x${props.contentHeight} " +
                "overflow-x=${props.overflowX.label()} " +
                "overflow-y=${props.overflowY.label()}",
            { style = { color = DEMO_MUTED } },
        )
        overflowCardViewport(props)
    }
}

@UiComponent
private fun UiScope.overflowCardViewport(props: OverflowDemoCardProps) {
    div({
        key = "${props.keyPrefix}.viewport"
        style = {
            width = props.viewportWidth.px
            height = props.viewportHeight.px
            overflowX = props.overflowX
            overflowY = props.overflowY
            border {
                width = 1.px
                color = 0xFF8AA0B5.toInt()
            }
            backgroundColor = 0xFF23303D.toInt()
            padding = 2.px
        }
    }) {
        overflowCardContent(props)
    }
}

@UiComponent
private fun UiScope.overflowCardContent(props: OverflowDemoCardProps) {
    div({
        key = "${props.keyPrefix}.content"
        style = {
            width = props.contentWidth.px
            height = props.contentHeight.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = 1.px
            border {
                width = 1.px
                color = 0xFF7992AA.toInt()
            }
            backgroundColor = 0xFF384C60.toInt()
            padding = 2.px
        }
    }) {
        text("content top")
        overflowCardButtonRow(props)
        repeat(8) { index ->
            text("line ${index + 1} -> clip boundary check")
        }
    }
}

@UiComponent
private fun UiScope.overflowCardButtonRow(props: OverflowDemoCardProps) {
    div({
        key = "${props.keyPrefix}.row"
        style = {
            width = 100.percent
            display = Display.Flex
            flexDirection = FlexDirection.Row
            gap = 2.px
        }
    }) {
        button("visible", {
            key = "${props.keyPrefix}.visible"
            onMouseClick = { props.onVisibleClick() }
        })
        div({
            key = "${props.keyPrefix}.spacer"
            style = { flexGrow = 1f }
        }) {}
        button("edge", {
            key = "${props.keyPrefix}.edge"
            onMouseClick = { props.onEdgeClick() }
        })
    }
}
