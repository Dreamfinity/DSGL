package org.dreamfinity.dsgl.mcForge1710.demo.sections.positionedlayout

import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.style.*
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

@UiComponent
internal fun UiScope.positionedZOverlapSection(
    geometry: PositionedGeometry,
    clicks: PositionedClickCounts,
    actions: PositionedActions,
) {
    text("E/G. z-index + hit-testing: topmost visible positioned node should win input.")
    div({
        key = "positioned.z.overlap"
        style = {
            position = PositionMode.Relative
            border {
                width = 1.px
                color = 0xFF6F8498.toInt()
            }
            backgroundColor = 0xFF283340.toInt()
        }
    }) {
        positionedOverlapCard(
            key = "positioned.z.blue",
            label = "blue z=${geometry.zBlue}",
            left = 8,
            top = 6,
            zIndex = geometry.zBlue,
            color = CARD_BLUE,
            onHover = { actions.onHover("blue") },
            onClick = {
                actions.onBump { it.copy(blue = it.blue + 1) }
                actions.onClick("blue")
            },
        )
        positionedOverlapCard(
            key = "positioned.z.green",
            label = "green z=${geometry.zGreen}",
            left = 34,
            top = 20,
            zIndex = geometry.zGreen,
            color = CARD_GREEN,
            onHover = { actions.onHover("green") },
            onClick = {
                actions.onBump { it.copy(green = it.green + 1) }
                actions.onClick("green")
            },
        )
        positionedOverlapCard(
            key = "positioned.z.red",
            label = "red z=${geometry.zRed}",
            left = 60,
            top = 34,
            zIndex = geometry.zRed,
            color = CARD_RED,
            onHover = { actions.onHover("red") },
            onClick = {
                actions.onBump { it.copy(red = it.red + 1) }
                actions.onClick("red")
            },
        )
    }
    text(
        "clicks blue=${clicks.blue}, green=${clicks.green}, red=${clicks.red}",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
internal fun UiScope.positionedTieSection(
    tieSwap: Boolean,
    clicks: PositionedClickCounts,
    actions: PositionedActions,
    onToggleTie: () -> Unit,
) {
    div({
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            gap = 3.px
        }
    }) {
        button(if (tieSwap) "tie order: second->first" else "tie order: first->second", {
            onMouseClick = { onToggleTie() }
        })
        text(
            "same z, later DOM child should win overlap hit",
            { style = { color = DEMO_MUTED } },
        )
    }
    div({
        key = "positioned.tie.sample"
        style = {
            position = PositionMode.Relative
            border {
                width = 1.px
                color = 0xFF6C7F91.toInt()
            }
            backgroundColor = 0xFF283440.toInt()
        }
    }) {
        if (tieSwap) {
            positionedTieSecond(actions)
            positionedTieFirst(actions)
        } else {
            positionedTieFirst(actions)
            positionedTieSecond(actions)
        }
    }
    text(
        "tie clicks first=${clicks.tieFirst}, second=${clicks.tieSecond}",
        { style = { color = DEMO_MUTED } },
    )
}

private fun UiScope.positionedTieFirst(actions: PositionedActions) {
    positionedTieCard(
        label = "first",
        left = 16,
        top = 8,
        zIndex = 3,
        color = 0xFF6B8CB0.toInt(),
        onSetLastHover = actions.onHover,
        onTieClick = {
            actions.onBump { counts -> counts.copy(tieFirst = counts.tieFirst + 1) }
            actions.onClick(it)
        },
    )
}

private fun UiScope.positionedTieSecond(actions: PositionedActions) {
    positionedTieCard(
        label = "second",
        left = 28,
        top = 16,
        zIndex = 3,
        color = 0xFF54718F.toInt(),
        onSetLastHover = actions.onHover,
        onTieClick = {
            actions.onBump { counts -> counts.copy(tieSecond = counts.tieSecond + 1) }
            actions.onClick(it)
        },
    )
}

@UiComponent
internal fun UiScope.positionedMixedSection(clicks: PositionedClickCounts, actions: PositionedActions) {
    text("Mixed static vs positioned overlap (stage rule).")
    div({
        key = "positioned.mixed.sample"
        style = {
            position = PositionMode.Relative
            border {
                width = 1.px
                color = 0xFF6E8196.toInt()
            }
            backgroundColor = 0xFF293541.toInt()
        }
    }) {
        div({
            key = "positioned.mixed.static"
            onMouseEnter = { actions.onHover("mixed-static") }
            onMouseClick = {
                actions.onBump { it.copy(mixedStatic = it.mixedStatic + 1) }
                actions.onClick("mixed-static")
            }
            style = {
                position = PositionMode.Static
                zIndex = Z_ALWAYS_ON_TOP
                padding = 5.px
                backgroundColor = 0xFF667F9A.toInt()
                border {
                    width = 1.px
                    color = 0xFFC4D8EB.toInt()
                }
            }
        }) {
            text("static z=999")
        }
        div({
            key = "positioned.mixed.positioned"
            onMouseEnter = { actions.onHover("mixed-positioned") }
            onMouseClick = {
                actions.onBump { it.copy(mixedPositioned = it.mixedPositioned + 1) }
                actions.onClick("mixed-positioned")
            }
            style = {
                position = PositionMode.Relative
                left = 18.px
                top = 12.px
                zIndex = Z_BEHIND_FLOW
                padding = 5.px
                backgroundColor = 0xCC2F536F.toInt()
                border {
                    width = 1.px
                    color = 0xFFB8D7EE.toInt()
                }
            }
        }) {
            text("positioned z=-100")
        }
    }
    text("mixed clicks static=${clicks.mixedStatic}, positioned=${clicks.mixedPositioned}", {
        style = {
            color = DEMO_MUTED
            minHeight = 1.em
        }
    })
}

private fun UiScope.positionedOverlapCard(
    key: String,
    label: String,
    left: Int,
    top: Int,
    zIndex: Int,
    color: Int,
    onHover: () -> Unit,
    onClick: () -> Unit,
) {
    div({
        this.key = key
        onMouseEnter = { onHover() }
        onMouseClick = { onClick() }
        style = {
            position = PositionMode.Absolute
            this.left = left.px
            this.top = top.px
            padding = 5.px
            backgroundColor = color
            border {
                width = 1.px
                this.color = 0xFFE6F1FD.toInt()
            }
            this.zIndex = zIndex
        }
    }) {
        text(label)
    }
}

private fun UiScope.positionedTieCard(
    label: String,
    left: Int,
    top: Int,
    zIndex: Int,
    color: Int,
    onSetLastHover: (String) -> Unit,
    onTieClick: (String) -> Unit,
) {
    div({
        key = "positioned.tie.$label"
        onMouseEnter = { onSetLastHover("tie-$label") }
        onMouseClick = { onTieClick("tie-$label") }
        style = {
            position = PositionMode.Absolute
            this.left = left.px
            this.top = top.px
            padding = 5.px
            backgroundColor = color
            border {
                width = 1.px
                this.color = 0xFFDDEDFD.toInt()
            }
            this.zIndex = zIndex
        }
    }) {
        text("$label z=$zIndex")
    }
}
