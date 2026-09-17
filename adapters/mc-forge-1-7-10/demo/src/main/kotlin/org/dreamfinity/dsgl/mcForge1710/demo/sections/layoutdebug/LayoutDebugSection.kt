package org.dreamfinity.dsgl.mcForge1710.demo.sections.layoutdebug

import org.dreamfinity.dsgl.core.dom.debug.LayoutDebug
import org.dreamfinity.dsgl.core.dom.elements.InputType
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.TextWrap
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

private const val WRAP_MIN_WIDTH = 96
private const val WRAP_MAX_WIDTH = 320

private const val WRAP_DEBUG_TEXT_A =
    "Wrapped text A: if line-height or measured-height is wrong, this line stack will collide with text B."
private const val WRAP_DEBUG_TEXT_B =
    "Wrapped text B: this block should always appear below text A with no overlap."

@UiComponent
fun UiScope.layoutDebugSection(onClearLogs: () -> Unit, onInfo: (String) -> Unit) {
    var layoutDebugStrict by useState(LayoutDebug.strictBounds)
    var layoutDebugDraw by useState(LayoutDebug.drawBounds)
    var layoutDebugWrapWidth by useState(148L)
    val wrapWidth = layoutDebugWrapWidth.toInt().coerceIn(WRAP_MIN_WIDTH, WRAP_MAX_WIDTH)

    div({
        key = "section.layoutDebug"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        layoutDebugIntro()
        layoutDebugControls(
            strict = layoutDebugStrict,
            draw = layoutDebugDraw,
            onToggleStrict = {
                layoutDebugStrict = !layoutDebugStrict
                LayoutDebug.strictBounds = layoutDebugStrict
                onInfo("LayoutDebug.strict=$layoutDebugStrict")
            },
            onToggleDraw = {
                layoutDebugDraw = !layoutDebugDraw
                LayoutDebug.drawBounds = layoutDebugDraw
                onInfo("LayoutDebug.drawBounds=$layoutDebugDraw")
            },
            onClearLogs = onClearLogs,
        )
        layoutDebugWrapWidthControl(wrapWidth) { next ->
            layoutDebugWrapWidth = next.coerceIn(WRAP_MIN_WIDTH.toLong(), WRAP_MAX_WIDTH.toLong())
        }
        layoutDebugWrapCase(wrapWidth)
    }
}

@UiComponent
private fun UiScope.layoutDebugIntro() {
    text("Layout validator")
    text("Checks containment, invalid sizes, and wrapped text line-stack invariants.", {
        style = { color = DEMO_MUTED }
    })
}

@UiComponent
private fun UiScope.layoutDebugControls(
    strict: Boolean,
    draw: Boolean,
    onToggleStrict: () -> Unit,
    onToggleDraw: () -> Unit,
    onClearLogs: () -> Unit,
) {
    div({
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button(if (strict) "strict: on" else "strict: off", {
            onMouseClick = { onToggleStrict() }
        })
        button(if (draw) "draw bounds: on" else "draw bounds: off", {
            onMouseClick = { onToggleDraw() }
        })
        button("clear logs", {
            onMouseClick = { onClearLogs() }
        })
    }
    text(
        "validatorViolations=${LayoutDebug.lastViolationCount} " +
            "strict=${LayoutDebug.strictBounds} draw=${LayoutDebug.drawBounds}",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
private fun UiScope.layoutDebugWrapWidthControl(widthPx: Int, onWidthChange: (Long) -> Unit) {
    input(
        InputType.Range(
            value = widthPx.toLong(),
            min = WRAP_MIN_WIDTH.toLong(),
            max = WRAP_MAX_WIDTH.toLong(),
            step = 2,
        ),
        {
            key = "layoutDebug.wrapWidth"
            style = { width = 100.percent }
            onInput = { event ->
                onWidthChange((event.parsedValue as? Long) ?: event.value.toLongOrNull() ?: widthPx.toLong())
            }
        },
    )
    text("wrap test width=$widthPx", { style = { color = DEMO_MUTED } })
}

@UiComponent
private fun UiScope.layoutDebugWrapCase(widthPx: Int) {
    div({
        key = "layoutDebug.wrapCase"
        style = {
            width = widthPx.px
            padding = 3.px
            gap = 2.px
            backgroundColor = 0xFF2D3745.toInt()
            display = Display.Flex
            flexDirection = FlexDirection.Column
            border {
                width = 1.px
                color = 0xFF70859C.toInt()
            }
        }
    }) {
        text("Case: wrapped text stack", { style = { textWrap = TextWrap.Wrap } })
        text(WRAP_DEBUG_TEXT_A, { style = { textWrap = TextWrap.Wrap } })
        text(WRAP_DEBUG_TEXT_B, { style = { textWrap = TextWrap.Wrap } })
        button("button label wraps too: long_unbroken_word_to_force_hard_break_123456789", {
            style = {
                width = 100.percent
                textWrap = TextWrap.Wrap
            }
        })
    }
}
