package org.dreamfinity.dsgl.mcForge1710.demo.sections.textwrap

import org.dreamfinity.dsgl.core.dom.elements.*
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.*
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

private const val WRAP_PANEL_MIN_WIDTH = 96
private const val WRAP_PANEL_MAX_WIDTH = 320

private const val WRAP_SAMPLE_TEXT =
    "This sentence demonstrates style.textWrap on text and button labels inside a fixed-width panel."
private const val WRAP_SAMPLE_WORD = "long_unbroken_word_to_force_hard_break_1234567890ABCDEFGHIJKLMNOPQRSTUVWXYZ"
private const val WRAP_TEXTAREA_SAMPLE =
    "Textarea sample: long_unbroken_word_to_force_hard_break_1234567890ABCDEFGHIJKLMNOPQRSTUVWXYZ\n" +
        "Second line with spaces for normal wrapping."

@UiComponent
fun UiScope.textWrapSection(onInfo: (String) -> Unit) {
    var textWrapNoWrap by useState(false)
    var textWrapWidth by useState(176L)
    val panelWidth = textWrapWidth.toInt().coerceIn(WRAP_PANEL_MIN_WIDTH, WRAP_PANEL_MAX_WIDTH)
    val mode = if (textWrapNoWrap) TextWrap.NoWrap else TextWrap.Wrap

    div({
        key = "section.textWrap"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        textWrapIntro()
        textWrapControls(
            mode = mode,
            onToggleMode = {
                textWrapNoWrap = !textWrapNoWrap
                onInfo("TextWrap mode=${if (textWrapNoWrap) "nowrap" else "wrap"}")
            },
            onResetWidth = {
                textWrapWidth = ((WRAP_PANEL_MIN_WIDTH + WRAP_PANEL_MAX_WIDTH) / 2).toLong()
            },
        )
        textWrapWidthControl(panelWidth, mode) { next ->
            textWrapWidth = next.coerceIn(WRAP_PANEL_MIN_WIDTH.toLong(), WRAP_PANEL_MAX_WIDTH.toLong())
        }
        textWrapPanel(panelWidth, mode)
    }
}

@UiComponent
private fun UiScope.textWrapIntro() {
    text("Text Wrap: wrap / nowrap")
    text(
        "Wrap keeps text inside panel width; NoWrap keeps one line and may overflow or clip.",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
private fun UiScope.textWrapControls(mode: TextWrap, onToggleMode: () -> Unit, onResetWidth: () -> Unit) {
    div({
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button(
            if (mode == TextWrap.Wrap) "Mode: wrap" else "Mode: nowrap",
            {
                onMouseClick = { onToggleMode() }
            },
        )
        button("Reset width", {
            onMouseClick = { onResetWidth() }
        })
    }
}

@UiComponent
private fun UiScope.textWrapWidthControl(widthPx: Int, mode: TextWrap, onWidthChange: (Long) -> Unit) {
    input(
        InputType.Range(
            value = widthPx.toLong(),
            min = WRAP_PANEL_MIN_WIDTH.toLong(),
            max = WRAP_PANEL_MAX_WIDTH.toLong(),
            step = 2,
        ),
        {
            key = "textWrap.width"
            style = { width = 100.percent }
            onInput = { event ->
                onWidthChange((event.parsedValue as? Long) ?: event.value.toLongOrNull() ?: widthPx.toLong())
            }
        },
    )
    text(
        "panelWidth=$widthPx mode=${if (mode == TextWrap.Wrap) "wrap" else "nowrap"}",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
private fun UiScope.textWrapPanel(widthPx: Int, mode: TextWrap) {
    div({
        key = "textWrap.panel"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            width = widthPx.px
            padding = 3.px
            backgroundColor = 0xFF2B3542.toInt()
            gap = 2.px
            border {
                width = 1.px
                color = 0xFF6F8298.toInt()
            }
        }
    }) {
        text("Text node (static)", { style = { textWrap = mode } })
        text(WRAP_SAMPLE_TEXT, { style = { textWrap = mode } })
        text("Text node (lambda)")
        text(WRAP_SAMPLE_WORD, { style = { textWrap = mode } })
        button("Button label: $WRAP_SAMPLE_WORD", {
            style = {
                width = 100.percent
                textWrap = mode
            }
        })
        textarea({
            placeholder = "Wrap demo area"
            key = "textWrap.textarea"
            value = WRAP_TEXTAREA_SAMPLE
            style = {
                width = 100.percent
                height = 36.px
                textWrap = mode
            }
        })
    }
}
