package org.dreamfinity.dsgl.mcForge1710.demo.sections.inspector

import org.dreamfinity.dsgl.core.dom.elements.InputType
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection

private const val INSPECTOR_MUTED_TEXT: Int = 0xFFB0B7C1.toInt()

private val INSPECTOR_HELP_LINES =
    listOf(
        "F12: toggle inspector portal",
        "F9: switch mode (Pick/Locked)",
        "Expanded panel: click Min to collapse into floating chip.",
        "Minimized chip: drag to move, click (no drag) to restore.",
        "Expanded panel: drag header to move; drag edges/corners to resize.",
        "Style editor now uses typed controls: dropdowns, text inputs, numeric input + units.",
        "Hover var(--token) values in style overrides to preview resolved values.",
        "Pick mode captures clicks for selection; Locked mode blocks input in inspector rect.",
        "Click-through check: clicking inspector must NOT increment the counter below.",
    )

@UiComponent
fun UiScope.inspectorSection(onInfo: (String) -> Unit) {
    var inspectorBehindClickCounter by useState(0)
    var inspectorInputValue by useState("")

    div({
        key = "section.inspector"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        inspectorHelp()
        inspectorSamplePanel(
            clicks = inspectorBehindClickCounter,
            inputValue = inspectorInputValue,
            onBehindClick = {
                inspectorBehindClickCounter += 1
                onInfo("Inspector sample: behind counter=$inspectorBehindClickCounter")
            },
            onInputChange = { value -> inspectorInputValue = value },
        )
    }
}

@UiComponent
private fun UiScope.inspectorHelp() {
    text("In-game Inspector is global (works on every DSGL screen).")
    INSPECTOR_HELP_LINES.forEach { line ->
        text(line, { style = { color = INSPECTOR_MUTED_TEXT } })
    }
}

@UiComponent
private fun UiScope.inspectorSamplePanel(
    clicks: Int,
    inputValue: String,
    onBehindClick: () -> Unit,
    onInputChange: (String) -> Unit,
) {
    div({
        key = "inspector.sample.panel"
        style = {
            gap = 4.px
            padding = 4.px
            backgroundColor = 0x3338424F
            border {
                width = 1.px
                color = 0xFF5F6E80.toInt()
            }
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        text("Sample subtree for inspection (hover/click with inspector ON).")
        text("Behind-inspector click counter: $clicks", {
            style = { color = 0xFFB6D7A8.toInt() }
        })
        inspectorSampleControls(inputValue, onBehindClick, onInputChange)
        inspectorSampleGrid()
    }
}

@UiComponent
private fun UiScope.inspectorSampleControls(
    inputValue: String,
    onBehindClick: () -> Unit,
    onInputChange: (String) -> Unit,
) {
    div({
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button("Behind button (+1)", {
            onMouseClick = { onBehindClick() }
        })
        input(InputType.Text(inputValue, "Focusable input"), {
            style = { flexGrow = 1f }
            key = "inspector.sample.input"
            onInput = { event ->
                onInputChange(event.value)
            }
        })
    }
}

@UiComponent
private fun UiScope.inspectorSampleGrid() {
    div({
        key = "inspector.sample.grid"
        style = {
            gap = 3.px
            display = Display.Grid
            gridColumns = 3
        }
    }) {
        repeat(6) { index ->
            div({
                key = "inspector.sample.cell.$index"
                style = {
                    padding = 2.px
                    backgroundColor = 0x22496699
                    border {
                        width = 1.px
                        color = 0x665A9CE0
                    }
                }
            }) {
                text("cell-$index")
            }
        }
    }
}
