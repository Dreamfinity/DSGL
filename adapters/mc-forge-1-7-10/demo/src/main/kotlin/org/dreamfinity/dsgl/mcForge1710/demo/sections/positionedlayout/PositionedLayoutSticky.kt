package org.dreamfinity.dsgl.mcForge1710.demo.sections.positionedlayout

import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.style.*
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

@UiComponent
internal fun UiScope.positionedStickySurface(clicks: PositionedClickCounts, actions: PositionedActions) {
    div({
        key = "positioned.sticky.surface"
        style = {
            border {
                width = 1.px
                color = 0xFF6A7D8F.toInt()
            }
            padding = 5.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = 3.px
        }
    }) {
        text(
            "H. Sticky: in-flow slot + visual stick with per-axis nearest scroll " +
                "container and direct-parent clamp.",
        )
        text(
            "Inspector target key: positioned.sticky.xy.target",
            { style = { color = DEMO_MUTED } },
        )
        stickyVerticalGroup(
            onSetLastHover = actions.onHover,
            onSetLastClick = actions.onClick,
            stickyTopClicks = clicks.stickyTop,
            onStickyTopClick = { actions.onBump { it.copy(stickyTop = it.stickyTop + 1) } },
        )
        stickyHorizontalGroup()
        stickyXYGroup(
            onSetLastHover = actions.onHover,
            onSetLastClick = actions.onClick,
            stickyCombinedClicks = clicks.stickyCombined,
            onStickyCombinedClick = { actions.onBump { it.copy(stickyCombined = it.stickyCombined + 1) } },
        )
        stickyNoInsets()
        stickyClamp()
    }
}

@UiComponent
private fun UiScope.stickyVerticalGroup(
    onSetLastHover: (String) -> Unit,
    onSetLastClick: (String) -> Unit,
    stickyTopClicks: Int,
    onStickyTopClick: () -> Unit,
) {
    div({
        key = "positioned.sticky.vertical.group"
        style = {
            border {
                width = 1.px
                color = 0xFF6C8096.toInt()
            }
            padding = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = 2.px
        }
    }) {
        text("Vertical sticky basics: top=0, bottom=0, top+bottom => top wins")
        div({
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                gap = 3.px
            }
        }) {
            stickyVerticalTopColumn(onSetLastHover, onSetLastClick, onStickyTopClick)
            stickyVerticalBottomColumn()
        }
        stickyVerticalPrecedence()
        text(
            "sticky top clicks=$stickyTopClicks",
            { style = { color = DEMO_MUTED } },
        )
    }
}

@UiComponent
private fun UiScope.stickyVerticalTopColumn(
    onSetLastHover: (String) -> Unit,
    onSetLastClick: (String) -> Unit,
    onStickyTopClick: () -> Unit,
) {
    div({
        style = {
            width = 50.percent
            border {
                width = 1.px
                color = 0xFF6A7E90.toInt()
            }
            padding = 3.px
        }
    }) {
        text("top=0 (interactive)")
        div({
            key = "positioned.sticky.vertical.top.scroller"
            style = {
                overflowY = Overflow.Auto
                border {
                    width = 1.px
                    color = 0xFF8097AB.toInt()
                }
                maxHeight = 7.em
                display = Display.Flex
                flexDirection = FlexDirection.Column
                gap = 1.px
                padding = 2.px
            }
        }) {
            button("sticky top action", {
                key = "positioned.sticky.vertical.top.target"
                onMouseEnter = { onSetLastHover("sticky-top") }
                onMouseClick = {
                    onStickyTopClick()
                    onSetLastClick("sticky-top")
                }
                style = {
                    position = PositionMode.Sticky
                    top = 0.px
                    zIndex = Z_STICKY_RAISED
                }
            })
            repeat(STICKY_TRACK_LINES) { line ->
                text("top sticky line ${line + 1}")
            }
        }
    }
}

@UiComponent
private fun UiScope.stickyVerticalBottomColumn() {
    div({
        style = {
            width = 50.percent
            border {
                width = 1.px
                color = 0xFF6A7E90.toInt()
            }
            padding = 3.px
        }
    }) {
        text("bottom=0")
        div({
            key = "positioned.sticky.vertical.bottom.scroller"
            style = {
                overflowY = Overflow.Auto
                border {
                    width = 1.px
                    color = 0xFF8097AB.toInt()
                }
                maxHeight = 7.em
                display = Display.Flex
                flexDirection = FlexDirection.Column
                gap = 1.px
                padding = 2.px
            }
        }) {
            repeat(STICKY_SHORT_LINES) { line ->
                text("bottom sticky line ${line + 1}")
            }
            div({
                key = "positioned.sticky.vertical.bottom.target"
                style = {
                    position = PositionMode.Sticky
                    bottom = 0.px
                    zIndex = Z_STICKY
                    padding = 3.px
                    border {
                        width = 1.px
                        color = 0xFF9FC2DF.toInt()
                    }
                    backgroundColor = 0xCC446181.toInt()
                }
            }) {
                text("sticky bottom block")
            }
            repeat(8) { line ->
                text("tail line ${line + 1}")
            }
        }
    }
}

@UiComponent
private fun UiScope.stickyVerticalPrecedence() {
    div({
        key = "positioned.sticky.vertical.precedence.scroller"
        style = {
            overflowY = Overflow.Auto
            border {
                width = 1.px
                color = 0xFF8097AB.toInt()
            }
            maxHeight = 6.em
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = 1.px
            padding = 2.px
        }
    }) {
        div({
            key = "positioned.sticky.vertical.precedence.target"
            style = {
                position = PositionMode.Sticky
                top = 6.px
                bottom = 0.px
                zIndex = Z_STICKY
                padding = 3.px
                border {
                    width = 1.px
                    color = 0xFF9FC2DF.toInt()
                }
                backgroundColor = 0xCC3F5871.toInt()
            }
        }) { text("top+bottom set -> top wins (top=6)") }
        repeat(10) { line -> text("precedence line ${line + 1}") }
    }
}

@UiComponent
private fun UiScope.stickyHorizontalGroup() {
    div({
        key = "positioned.sticky.horizontal.group"
        style = {
            border {
                width = 1.px
                color = 0xFF6C8096.toInt()
            }
            padding = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = 2.px
        }
    }) {
        text("Horizontal sticky basics: left=0, right=0, left+right => left wins")
        stickyHorizontalLeftScroller()
        stickyHorizontalRightScroller()
        stickyHorizontalPrecedenceScroller()
    }
}

@UiComponent
private fun UiScope.stickyHorizontalLeftScroller() {
    div({
        key = "positioned.sticky.horizontal.left.scroller"
        style = {
            overflowX = Overflow.Auto
            border {
                width = 1.px
                color = 0xFF8097AB.toInt()
            }
            display = Display.Flex
            flexDirection = FlexDirection.Row
            gap = 2.px
            padding = 2.px
        }
    }) {
        div({
            key = "positioned.sticky.horizontal.left.target"
            style = {
                position = PositionMode.Sticky
                left = 0.px
                zIndex = Z_STICKY
                padding = 3.px
                border {
                    width = 1.px
                    color = 0xFF9FC2DF.toInt()
                }
                backgroundColor = 0xCC3F617B.toInt()
            }
        }) { text("left=0") }
        repeat(16) { idx ->
            text("left track ${idx + 1}")
        }
    }
}

@UiComponent
private fun UiScope.stickyHorizontalRightScroller() {
    div({
        key = "positioned.sticky.horizontal.right.scroller"
        style = {
            overflowX = Overflow.Auto
            border {
                width = 1.px
                color = 0xFF8097AB.toInt()
            }
            display = Display.Flex
            flexDirection = FlexDirection.Row
            gap = 2.px
            padding = 2.px
        }
    }) {
        repeat(10) { idx ->
            text("right track ${idx + 1}")
        }
        div({
            key = "positioned.sticky.horizontal.right.target"
            style = {
                position = PositionMode.Sticky
                right = 0.px
                zIndex = Z_STICKY
                padding = 3.px
                border {
                    width = 1.px
                    color = 0xFF9FC2DF.toInt()
                }
                backgroundColor = 0xCC45637F.toInt()
            }
        }) { text("right=0") }
        repeat(10) { idx ->
            text("tail ${idx + 1}")
        }
    }
}

@UiComponent
private fun UiScope.stickyHorizontalPrecedenceScroller() {
    div({
        key = "positioned.sticky.horizontal.precedence.scroller"
        style = {
            overflowX = Overflow.Auto
            border {
                width = 1.px
                color = 0xFF8097AB.toInt()
            }
            display = Display.Flex
            flexDirection = FlexDirection.Row
            gap = 2.px
            padding = 2.px
        }
    }) {
        div({
            key = "positioned.sticky.horizontal.precedence.target"
            style = {
                position = PositionMode.Sticky
                left = 8.px
                right = 0.px
                zIndex = Z_STICKY
                padding = 3.px
                border {
                    width = 1.px
                    color = 0xFF9FC2DF.toInt()
                }
                backgroundColor = 0xCC415A74.toInt()
            }
        }) { text("left+right set -> left wins (left=8)") }
        repeat(STICKY_TRACK_LINES) { idx ->
            text("precedence ${idx + 1}")
        }
    }
}

@UiComponent
private fun UiScope.stickyXYGroup(
    onSetLastHover: (String) -> Unit,
    onSetLastClick: (String) -> Unit,
    stickyCombinedClicks: Int,
    onStickyCombinedClick: () -> Unit,
) {
    div({
        key = "positioned.sticky.xy.group"
        style = {
            border {
                width = 1.px
                color = 0xFF6C8096.toInt()
            }
            padding = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = 2.px
        }
    }) {
        text("Combined-axis sticky: left=0 + top=0 (render/interaction/Inspector target)")
        div({
            key = "positioned.sticky.xy.scroller"
            style = {
                overflowX = Overflow.Auto
                overflowY = Overflow.Auto
                border {
                    width = 1.px
                    color = 0xFF8097AB.toInt()
                }
                maxHeight = 7.em
                display = Display.Flex
                flexDirection = FlexDirection.Column
                gap = 2.px
                padding = 2.px
            }
        }) {
            button("sticky x+y target", {
                key = "positioned.sticky.xy.target"
                onMouseEnter = { onSetLastHover("sticky-xy") }
                onMouseClick = {
                    onStickyCombinedClick()
                    onSetLastClick("sticky-xy")
                }
                style = {
                    position = PositionMode.Sticky
                    left = 0.px
                    top = 0.px
                    zIndex = Z_SCROLL_ABSOLUTE
                }
            })
            repeat(16) { line ->
                text("xy sticky line ${line + 1} ....................................................")
            }
        }
        text(
            "sticky x+y clicks=$stickyCombinedClicks",
            { style = { color = DEMO_MUTED } },
        )
    }
}

@UiComponent
private fun UiScope.stickyNoInsets() {
    div({
        key = "positioned.sticky.inactive.group"
        style = {
            border {
                width = 1.px
                color = 0xFF6C8096.toInt()
            }
            padding = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = 2.px
        }
    }) {
        text("Inactive comparison: position=sticky with no insets stays inactive on both axes.")
        div({
            key = "positioned.sticky.inactive.scroller"
            style = {
                overflowX = Overflow.Auto
                overflowY = Overflow.Auto
                border {
                    width = 1.px
                    color = 0xFF8097AB.toInt()
                }
                maxHeight = 6.em
                display = Display.Flex
                flexDirection = FlexDirection.Column
                gap = 1.px
                padding = 2.px
            }
        }) {
            div({
                key = "positioned.sticky.inactive.target"
                style = {
                    position = PositionMode.Sticky
                    padding = 3.px
                    border {
                        width = 1.px
                        color = 0xFF9FC2DF.toInt()
                    }
                    backgroundColor = 0xCC455F78.toInt()
                }
            }) { text("sticky without insets") }
            repeat(STICKY_SHORT_LINES) { line ->
                text("inactive line ${line + 1} .............................")
            }
        }
    }
}

@UiComponent
private fun UiScope.stickyClamp() {
    div({
        key = "positioned.sticky.clamp.group"
        style = {
            border {
                width = 1.px
                color = 0xFF6C8096.toInt()
            }
            padding = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = 2.px
        }
    }) {
        text("Containment clamp: sticky movement is clamped by direct parent containing block.")
        div({
            key = "positioned.sticky.clamp.scroller"
            style = {
                overflowY = Overflow.Auto
                border {
                    width = 1.px
                    color = 0xFF8097AB.toInt()
                }
                maxHeight = 7.em
                display = Display.Flex
                flexDirection = FlexDirection.Column
                gap = 2.px
                padding = 2.px
            }
        }) {
            repeat(STICKY_LEAD_LINES) { idx -> text("outer line ${idx + 1}") }
            stickyClampParent()
            repeat(8) { idx -> text("outer tail ${idx + 1}") }
        }
    }
}

@UiComponent
private fun UiScope.stickyClampParent() {
    div({
        key = "positioned.sticky.clamp.parent"
        style = {
            border {
                width = 1.px
                color = 0xFF8FA5B9.toInt()
            }
            backgroundColor = 0xFF2F3D4C.toInt()
            maxHeight = 6.em
            overflowY = Overflow.Auto
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = 1.px
            padding = 2.px
        }
    }) {
        div({
            key = "positioned.sticky.clamp.target"
            style = {
                position = PositionMode.Sticky
                top = 0.px
                zIndex = Z_STICKY_RAISED
                padding = 3.px
                border {
                    width = 1.px
                    color = 0xFF9FC2DF.toInt()
                }
                backgroundColor = 0xCC3F5A74.toInt()
            }
        }) { text("clamped sticky top") }
        repeat(STICKY_TRACK_LINES) { idx -> text("inner clamp line ${idx + 1}") }
    }
}
