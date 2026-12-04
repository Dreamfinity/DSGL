package org.dreamfinity.dsgl.mcForge1710.demo.sections.positionedlayout

import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.*
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

@UiComponent
fun UiScope.positionedLayoutSection(viewportWidthPx: Int) {
    var positionedControls by useState(defaultPositionedControls())
    var positionedClicks by useState(PositionedClickCounts())
    var positionedDemoTieSwap by useState(false)
    var positionedDemoLastHover by useState("none")
    var positionedDemoLastClick by useState("none")

    val geometry = positionedGeometryOf(positionedControls, viewportWidthPx)
    val actions =
        PositionedActions(
            onHover = { positionedDemoLastHover = it },
            onClick = { positionedDemoLastClick = it },
            onBump = { update -> positionedClicks = update(positionedClicks) },
        )

    div({
        key = "section.positionedLayout"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            maxHeight = 90.vh
            gap = 4.px
            overflowY = Overflow.Auto
            overflowX = Overflow.Scroll
        }
    }) {
        positionedIntro()
        positionedControlsPanel(
            geometry = geometry,
            controlsState = positionedControls,
            lastHover = positionedDemoLastHover,
            lastClick = positionedDemoLastClick,
            onControlsChange = { next -> positionedControls = next },
            onReset = {
                positionedControls = defaultPositionedControls()
                positionedClicks = PositionedClickCounts()
                positionedDemoTieSwap = false
                positionedDemoLastHover = "none"
                positionedDemoLastClick = "none"
            },
        )
        positionedModePlayground(geometry, actions)
        positionedStaticCard(geometry, actions)
        positionedRelativeCard(geometry, actions)
        positionedAbsoluteCard(geometry, actions)
        positionedRootAndScrollCard(geometry, positionedClicks, actions)
        positionedFixedBadge(geometry, actions)
        positionedStickySurface(positionedClicks, actions)
        positionedZOverlapSection(geometry, positionedClicks, actions)
        positionedTieSection(positionedDemoTieSwap, positionedClicks, actions) {
            positionedDemoTieSwap = !positionedDemoTieSwap
        }
        positionedMixedSection(positionedClicks, actions)
        positionedFiller()
    }
}

@UiComponent
private fun UiScope.positionedIntro() {
    text("Positioned layout verification surface: static/relative/absolute/fixed + z-index + scroll + hit-testing")
    text(
        "Top-level fixed and root-anchored absolute badges are intentional: they prove root-space anchoring.",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
private fun UiScope.positionedControlsPanel(
    geometry: PositionedGeometry,
    controlsState: PositionedControlsState,
    lastHover: String,
    lastClick: String,
    onControlsChange: (PositionedControlsState) -> Unit,
    onReset: () -> Unit,
) {
    controls(
        PositionedControlsProps(
            modeIndex = geometry.modeIndex,
            demoMode = geometry.demoMode,
            useLeft = geometry.useLeft,
            useTop = geometry.useTop,
            leftOffset = geometry.leftOffset,
            rightOffset = geometry.rightOffset,
            topOffset = geometry.topOffset,
            bottomOffset = geometry.bottomOffset,
            zBlue = geometry.zBlue,
            zGreen = geometry.zGreen,
            zRed = geometry.zRed,
            lastHover = lastHover,
            lastClick = lastClick,
            onModeCycle = {
                val next = ((geometry.modeIndex + 1) % POSITION_MODE_OPTIONS.size).toLong()
                onControlsChange(controlsState.copy(modeIndex = next))
            },
            onToggleUseLeft = { onControlsChange(controlsState.copy(useLeft = !controlsState.useLeft)) },
            onToggleUseTop = { onControlsChange(controlsState.copy(useTop = !controlsState.useTop)) },
            onSetLeft = { onControlsChange(controlsState.copy(left = it)) },
            onSetRight = { onControlsChange(controlsState.copy(right = it)) },
            onSetTop = { onControlsChange(controlsState.copy(top = it)) },
            onSetBottom = { onControlsChange(controlsState.copy(bottom = it)) },
            onSetZBlue = { onControlsChange(controlsState.copy(zBlue = it)) },
            onSetZGreen = { onControlsChange(controlsState.copy(zGreen = it)) },
            onSetZRed = { onControlsChange(controlsState.copy(zRed = it)) },
            onReset = onReset,
        ),
    )
}

@UiComponent
private fun UiScope.positionedFiller() {
    repeat(FILLER_ROWS) {
        div({
            style = {
                padding = 1.px
                border {
                    width = 1.px
                    color = 0xFF617A90.toInt()
                }
            }
        }) {
            text("Hi there, #$it pyj", { style { fontSize = it.px } })
        }
    }
}

private fun defaultPositionedControls(): PositionedControlsState =
    PositionedControlsState(
        modeIndex = 1L,
        useLeft = true,
        useTop = true,
        left = 24L,
        top = 14L,
        right = 26L,
        bottom = 18L,
        zBlue = 1L,
        zGreen = 4L,
        zRed = 2L,
    )

private fun positionedGeometryOf(state: PositionedControlsState, viewportWidthPx: Int): PositionedGeometry {
    val modeIndex =
        state.modeIndex
            .toInt()
            .coerceIn(0, POSITION_MODE_OPTIONS.lastIndex)
    return PositionedGeometry(
        modeIndex = modeIndex,
        demoMode = POSITION_MODE_OPTIONS[modeIndex],
        useLeft = state.useLeft,
        useTop = state.useTop,
        leftOffset =
            state.left
                .toInt()
                .coerceIn(OFFSET_MIN, OFFSET_MAX),
        topOffset =
            state.top
                .toInt()
                .coerceIn(OFFSET_MIN, OFFSET_MAX),
        rightOffset =
            state.right
                .toInt()
                .coerceIn(0, OFFSET_MAX),
        bottomOffset =
            state.bottom
                .toInt()
                .coerceIn(0, OFFSET_MAX),
        zBlue =
            state.zBlue
                .toInt()
                .coerceIn(Z_MIN, Z_MAX),
        zGreen =
            state.zGreen
                .toInt()
                .coerceIn(Z_MIN, Z_MAX),
        zRed =
            state.zRed
                .toInt()
                .coerceIn(Z_MIN, Z_MAX),
        rootAnchoredLeft = (viewportWidthPx / 2).coerceAtLeast(ROOT_ANCHOR_MIN_LEFT),
        rootAnchoredTop = 58,
        fixedBaseLeft = (viewportWidthPx - FIXED_BADGE_RIGHT_INSET).coerceAtLeast(FIXED_BADGE_MIN_LEFT),
        fixedBaseTop = 72,
    )
}
