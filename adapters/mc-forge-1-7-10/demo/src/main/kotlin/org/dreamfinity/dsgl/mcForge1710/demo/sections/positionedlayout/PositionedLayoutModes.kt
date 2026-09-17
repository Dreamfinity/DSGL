package org.dreamfinity.dsgl.mcForge1710.demo.sections.positionedlayout

import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.style.*
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

@UiComponent
internal fun UiScope.positionedModePlayground(geometry: PositionedGeometry, actions: PositionedActions) {
    div({
        style = {
            border {
                width = 1.px
                color = 0xFF6A7D8F.toInt()
            }
            padding = 5.px
        }
    }) {
        text("Mode playground: change position mode with the same offsets to compare runtime behavior quickly.")
        div({
            key = "positioned.mode.playground"
            style = {
                position = PositionMode.Relative
                border {
                    width = 1.px
                    color = 0xFF6A7D8F.toInt()
                }
                backgroundColor = 0xFF2A3440.toInt()
                padding = 5.px
            }
        }) {
            div({
                key = "positioned.mode.target"
                onMouseEnter = { actions.onHover("mode-${geometry.demoMode}") }
                onMouseClick = { actions.onClick("mode-${geometry.demoMode}") }
                style = {
                    position = geometry.demoMode
                    left = if (geometry.useLeft) geometry.leftOffset.px else null
                    right = geometry.rightOffset.px
                    top = if (geometry.useTop) geometry.topOffset.px else null
                    bottom = geometry.bottomOffset.px
                    padding = 5.px
                    zIndex = geometry.zBlue
                    backgroundColor = 0xCC476487.toInt()
                    border {
                        width = 1.px
                        color = 0xFFBFD8EE.toInt()
                    }
                }
            }) {
                text("mode=${geometry.demoMode}")
            }
            text("same offsets + z are reused; static should stay neutral", { style = { color = DEMO_MUTED } })
        }
    }
}

@UiComponent
internal fun UiScope.positionedStaticCard(geometry: PositionedGeometry, actions: PositionedActions) {
    div({
        style = {
            border {
                width = 1.px
                color = 0xFF6A7D8F.toInt()
            }
            padding = 5.px
        }
    }) {
        text("A. Static baseline: offsets exist in style state but static visible geometry ignores them.")
        div({
            key = "positioned.static.sample"
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Column
                gap = 2.px
                padding = 5.px
                border {
                    width = 1.px
                    color = 0xFF667A8D.toInt()
                }
                backgroundColor = 0xFF2A313A.toInt()
            }
        }) {
            positionedFlowItem("Flow item before")
            div({
                key = "positioned.static.target"
                onMouseEnter = { actions.onHover("static-target") }
                onMouseClick = { actions.onClick("static-target") }
                style = {
                    position = PositionMode.Static
                    left = geometry.leftOffset.px
                    right = geometry.rightOffset.px
                    top = geometry.topOffset.px
                    bottom = geometry.bottomOffset.px
                    padding = 5.px
                    backgroundColor = 0xFF3F5A73.toInt()
                    border {
                        width = 1.px
                        color = 0xFF9DB7CF.toInt()
                    }
                }
            }) { text("position: static + offsets (still in normal slot)") }
            positionedFlowItem("Flow item after")
        }
    }
}

private fun UiScope.positionedFlowItem(label: String) {
    div({
        style = {
            padding = 5.px
            backgroundColor = 0xFF364352.toInt()
            border {
                width = 1.px
                color = 0xFF7E97AD.toInt()
            }
        }
    }) { text(label) }
}

@UiComponent
internal fun UiScope.positionedRelativeCard(geometry: PositionedGeometry, actions: PositionedActions) {
    div({
        style = {
            border {
                width = 1.px
                color = 0xFF6A7D8F.toInt()
            }
            padding = 5.px
        }
    }) {
        text("B. Relative: visual offset changes, but the original flow slot stays reserved.")
        div({
            key = "positioned.relative.sample"
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                gap = 3.px
                padding = 5.px
                border {
                    width = 1.px
                    color = 0xFF6D7C8A.toInt()
                }
                backgroundColor = 0xFF29323D.toInt()
            }
        }) {
            positionedNeighbourItem("left")
            div({
                key = "positioned.relative.target"
                onMouseEnter = { actions.onHover("relative-target") }
                onMouseClick = { actions.onClick("relative-target") }
                style = {
                    position = PositionMode.Relative
                    left = if (geometry.useLeft) geometry.leftOffset.px else null
                    right = geometry.rightOffset.px
                    top = if (geometry.useTop) geometry.topOffset.px else null
                    bottom = geometry.bottomOffset.px
                    padding = 5.px
                    backgroundColor = 0xFF4A6A87.toInt()
                    border {
                        width = 1.px
                        color = 0xFFB5CFE6.toInt()
                    }
                    zIndex = geometry.zBlue
                }
            }) { text("relative target") }
            positionedNeighbourItem("right")
        }
    }
}

private fun UiScope.positionedNeighbourItem(label: String) {
    div({
        style = {
            padding = 5.px
            backgroundColor = 0xFF455B70.toInt()
            border {
                width = 1.px
                color = 0xFF91A9BF.toInt()
            }
        }
    }) { text(label) }
}

@UiComponent
internal fun UiScope.positionedAbsoluteCard(geometry: PositionedGeometry, actions: PositionedActions) {
    div({
        style = {
            border {
                width = 1.px
                color = 0xFF6A7D8F.toInt()
            }
            padding = 5.px
        }
    }) {
        text("C. Absolute: out-of-flow, anchored by nearest positioned ancestor (or root when none).")
        div({
            key = "positioned.absolute.sample"
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Column
                gap = 2.px
                padding = 5.px
                border {
                    width = 1.px
                    color = 0xFF6A7E8C.toInt()
                }
                backgroundColor = 0xFF2B333E.toInt()
            }
        }) {
            text(
                "Root-anchored absolute badge appears outside this card (near top-middle).",
                { style = { color = DEMO_MUTED } },
            )
            positionedAbsoluteContainer(geometry, actions)
        }
    }
}

@UiComponent
private fun UiScope.positionedAbsoluteContainer(geometry: PositionedGeometry, actions: PositionedActions) {
    div({
        key = "positioned.absolute.container"
        style = {
            position = PositionMode.Relative
            overflowY = Overflow.Auto
            padding = 5.px
            border {
                width = 1.px
                color = 0xFF8AA0B4.toInt()
            }
            backgroundColor = 0xFF344252.toInt()
        }
    }) {
        div({
            key = "positioned.absolute.inner"
            onMouseEnter = { actions.onHover("absolute-inside") }
            onMouseClick = { actions.onClick("absolute-inside") }
            style = {
                position = PositionMode.Absolute
                left = if (geometry.useLeft) geometry.leftOffset.px else null
                right = geometry.rightOffset.px
                top = if (geometry.useTop) geometry.topOffset.px else null
                bottom = geometry.bottomOffset.px
                padding = 5.px
                backgroundColor = 0xAA2B4E73.toInt()
                border {
                    width = 1.px
                    color = 0xFFD2E8FF.toInt()
                }
                zIndex = geometry.zGreen
            }
        }) { text("absolute in relative ancestor") }
        repeat(8) { index ->
            text("flow line ${index + 1} (absolute should not reserve space)")
        }
    }
}

@UiComponent
internal fun UiScope.positionedRootAndScrollCard(
    geometry: PositionedGeometry,
    clicks: PositionedClickCounts,
    actions: PositionedActions,
) {
    div({
        style = {
            border {
                width = 1.px
                color = 0xFF6A7D8F.toInt()
            }
            padding = 5.px
        }
    }) {
        div({
            key = "positioned.absolute.rootBadge"
            onMouseEnter = { actions.onHover("absolute-root") }
            onMouseClick = { actions.onClick("absolute-root") }
            style = {
                position = PositionMode.Absolute
                left = geometry.rootAnchoredLeft.px
                top = geometry.rootAnchoredTop.px
                padding = 5.px
                backgroundColor = 0xCC2C5A89.toInt()
                border {
                    width = 1.px
                    color = 0xFFB9D9FA.toInt()
                }
                zIndex = Z_ROOT_BADGE
            }
        }) {
            text("absolute -> root")
        }
        text("D/F. Fixed under scroll: anchored to current root viewport while normal content scrolls.")
        positionedScrollSample(geometry, clicks, actions)
    }
}

@UiComponent
private fun UiScope.positionedScrollSample(
    geometry: PositionedGeometry,
    clicks: PositionedClickCounts,
    actions: PositionedActions,
) {
    div({
        key = "positioned.scroll.sample"
        style = {
            position = PositionMode.Relative
            overflowY = Overflow.Auto
            padding = 5.px
            border {
                width = 1.px
                color = 0xFF73879A.toInt()
            }
            backgroundColor = 0xFF27323E.toInt()
            display = Display.Flex
            flexDirection = FlexDirection.Column
            maxHeight = 8.em
            gap = 2.px
        }
    }) {
        div({
            key = "positioned.scroll.relative"
            style = {
                position = PositionMode.Relative
                left = (geometry.leftOffset / 2).px
                top = (geometry.topOffset / 2).px
                padding = 5.px
                backgroundColor = 0xFF496B8A.toInt()
                border {
                    width = 1.px
                    color = 0xFFB6D5EE.toInt()
                }
            }
        }) {
            text("relative in scroller")
        }
        div({
            key = "positioned.scroll.absolute"
            style = {
                position = PositionMode.Absolute
                left = 6.px
                top = 34.px
                padding = 5.px
                backgroundColor = 0xAA345469.toInt()
                border {
                    width = 1.px
                    color = 0xFFCFE6F4.toInt()
                }
                zIndex = Z_SCROLL_ABSOLUTE
            }
        }) { text("absolute in scroller") }
        repeat(SCROLL_SAMPLE_LINES) { index ->
            text("scroll line ${index + 1}")
        }
        button("scroll action", {
            key = "positioned.scroll.button"
            onMouseClick = {
                actions.onBump { it.copy(scroll = it.scroll + 1) }
                actions.onClick("scroll-action")
            }
        })
        text("scroll action clicks=${clicks.scroll}", { style = { color = DEMO_MUTED } })
    }
}

@UiComponent
internal fun UiScope.positionedFixedBadge(geometry: PositionedGeometry, actions: PositionedActions) {
    div({
        key = "positioned.fixed.badge"
        onMouseEnter = { actions.onHover("fixed-badge") }
        onMouseClick = { actions.onClick("fixed-badge") }
        style = {
            position = PositionMode.Fixed
            left =
                if (geometry.useLeft) {
                    (geometry.fixedBaseLeft + geometry.leftOffset).coerceAtLeast(0).px
                } else {
                    null
                }
            right = geometry.rightOffset.px
            top =
                if (geometry.useTop) {
                    (geometry.fixedBaseTop + geometry.topOffset).coerceAtLeast(0).px
                } else {
                    null
                }
            bottom = geometry.bottomOffset.px
            padding = 5.px
            backgroundColor = 0xCC4F3C73.toInt()
            border {
                width = 1.px
                color = 0xFFE3D5F6.toInt()
            }
            zIndex = Z_FIXED_BADGE
        }
    }) {
        text("fixed -> root viewport")
    }
}
