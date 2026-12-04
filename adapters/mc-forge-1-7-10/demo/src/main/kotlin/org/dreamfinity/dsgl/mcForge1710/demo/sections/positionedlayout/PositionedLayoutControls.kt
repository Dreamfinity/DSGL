package org.dreamfinity.dsgl.mcForge1710.demo.sections.positionedlayout

import org.dreamfinity.dsgl.core.dom.elements.InputOption
import org.dreamfinity.dsgl.core.dom.elements.InputType
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.style.*
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

@UiComponent
internal fun UiScope.controls(props: PositionedControlsProps) {
    div({
        key = "positioned.controls"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            gap = 3.px
            padding = 5.px
            border {
                width = 1.px
                color = 0xFF617A90.toInt()
            }
            backgroundColor = 0xFF2A3541.toInt()
            position = PositionMode.Sticky
            top = 0.px
            zIndex = Z_ALWAYS_ON_TOP
        }
    }) {
        positionedControlsRow(props)
        positionedControlsSliders(props)
        text(
            "hover=${props.lastHover} click=${props.lastClick}",
            { style = { color = DEMO_MUTED } },
        )
    }
}

@UiComponent
private fun UiScope.positionedControlsRow(props: PositionedControlsProps) {
    div({
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            gap = 10.px
        }
    }) {
        button("mode=${props.demoMode.name.lowercase()}", {
            onMouseClick = { props.onModeCycle() }
        })
        button(if (props.useLeft) "h: left first" else "h: right fallback", {
            onMouseClick = { props.onToggleUseLeft() }
        })
        button(if (props.useTop) "v: top first" else "v: bottom fallback", {
            onMouseClick = { props.onToggleUseTop() }
        })
        button("Reset", {
            onMouseClick = { props.onReset() }
        })
        select {
            for (i in 0..SELECT_SAMPLE_MAX_OPTION) {
                option("$i", "$i")
            }
        }
        input(type = InputType.Text())
        input(type = InputType.Checkbox(listOf(1, 2, 3).map { InputOption(id = "$it", label = "$it") }))
        input(type = InputType.Radio(listOf(1, 2, 3).map { InputOption(id = "$it", label = "$it") }))
        input(type = InputType.Number())
    }
}

@UiComponent
private fun UiScope.positionedControlsSliders(props: PositionedControlsProps) {
    positionedRangeControl(
        label = "left",
        key = "positioned.controls.left",
        value = props.leftOffset.toLong(),
        min = OFFSET_MIN.toLong(),
        max = OFFSET_MAX.toLong(),
        onChange = props.onSetLeft,
    )
    positionedRangeControl(
        label = "right",
        key = "positioned.controls.right",
        value = props.rightOffset.toLong(),
        min = 0,
        max = OFFSET_MAX.toLong(),
        onChange = props.onSetRight,
    )
    positionedRangeControl(
        label = "top",
        key = "positioned.controls.top",
        value = props.topOffset.toLong(),
        min = OFFSET_MIN.toLong(),
        max = OFFSET_MAX.toLong(),
        onChange = props.onSetTop,
    )
    positionedRangeControl(
        label = "bottom",
        key = "positioned.controls.bottom",
        value = props.bottomOffset.toLong(),
        min = 0,
        max = OFFSET_MAX.toLong(),
        onChange = props.onSetBottom,
    )
    positionedRangeControl(
        label = "z blue",
        key = "positioned.controls.zBlue",
        value = props.zBlue.toLong(),
        min = Z_MIN.toLong(),
        max = Z_MAX.toLong(),
        onChange = props.onSetZBlue,
    )
    positionedRangeControl(
        label = "z green",
        key = "positioned.controls.zGreen",
        value = props.zGreen.toLong(),
        min = Z_MIN.toLong(),
        max = Z_MAX.toLong(),
        onChange = props.onSetZGreen,
    )
    positionedRangeControl(
        label = "z red",
        key = "positioned.controls.zRed",
        value = props.zRed.toLong(),
        min = Z_MIN.toLong(),
        max = Z_MAX.toLong(),
        onChange = props.onSetZRed,
    )
}

private fun UiScope.positionedRangeControl(
    label: String,
    key: String,
    value: Long,
    min: Long,
    max: Long,
    onChange: (Long) -> Unit,
) {
    div({
        this.key = "$key-container"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            width = 100.percent
            justifyContent = JustifyContent.Start
        }
    }) {
        text("$label = $value", {
            style = {
                color = DEMO_MUTED
                width = 10.percent
            }
        })
        input(
            InputType.Range(
                value = value,
                min = min,
                max = max,
                step = 1,
            ),
            {
                this.key = key
                onInput = { event ->
                    val next = (event.parsedValue as? Long) ?: event.value.toLongOrNull() ?: value
                    onChange(next.coerceIn(min, max))
                }
                style = {
                    width = 90.percent
                }
            },
        )
    }
}
