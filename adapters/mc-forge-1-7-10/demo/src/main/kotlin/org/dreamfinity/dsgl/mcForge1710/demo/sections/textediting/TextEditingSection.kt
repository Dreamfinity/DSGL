package org.dreamfinity.dsgl.mcForge1710.demo.sections.textediting

import org.dreamfinity.dsgl.core.dom.elements.InputType
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.event.Event
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.event.KeyModifiers
import org.dreamfinity.dsgl.core.event.KeyboardKeyDownEvent
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_OK

private const val SINGLE_KEY = "textEditing.single"
private const val PASSWORD_KEY = "textEditing.password"
private const val AREA_KEY = "textEditing.area"
private const val FAIL_COLOR = 0xFFFF8A8A.toInt()

/**
 * The four checklist flags the three editors report into. Bundled so each editor takes one parameter instead of
 * four, and so all three provably record the same set of observations.
 */
private class TextEditingProbes(
    val onFocus: () -> Unit,
    val onSelectionDrag: () -> Unit,
    val onShiftSelection: () -> Unit,
    val onClipboardShortcut: () -> Unit,
)

@UiComponent
fun UiScope.textEditingSection(onLogHook: (String, Event, String?) -> Unit) {
    var textEditingSingleValue by useState("Edit this line")
    var textEditingPasswordValue by useState("secret42")
    var textEditingAreaValue by useState(
        "Line 1: drag-select me\nLine 2: use Shift+Arrows\nLine 3: Ctrl/Cmd+C/V/X",
    )
    var textEditingSawSelectionDrag by useState(false)
    var textEditingSawShiftSelection by useState(false)
    var textEditingSawClipboardShortcut by useState(false)
    var textEditingSawFocus by useState(false)

    val probes =
        TextEditingProbes(
            onFocus = { textEditingSawFocus = true },
            onSelectionDrag = { textEditingSawSelectionDrag = true },
            onShiftSelection = { textEditingSawShiftSelection = true },
            onClipboardShortcut = { textEditingSawClipboardShortcut = true },
        )

    div({
        key = "section.textEditing"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        textEditingIntro()
        textEditingSingleLine(textEditingSingleValue, { next -> textEditingSingleValue = next }, probes, onLogHook)
        textEditingPassword(textEditingPasswordValue, { next -> textEditingPasswordValue = next }, probes, onLogHook)
        textEditingArea(textEditingAreaValue, { next -> textEditingAreaValue = next }, probes, onLogHook)
        textEditingChecklist(
            sawFocus = textEditingSawFocus,
            sawSelectionDrag = textEditingSawSelectionDrag,
            sawShiftSelection = textEditingSawShiftSelection,
            sawClipboardShortcut = textEditingSawClipboardShortcut,
        )
        textEditingResetButton { event ->
            textEditingSawSelectionDrag = false
            textEditingSawShiftSelection = false
            textEditingSawClipboardShortcut = false
            textEditingSawFocus = false
            onLogHook("textEditing.checklist.reset", event, null)
        }
    }
}

@UiComponent
private fun UiScope.textEditingIntro() {
    text("HTML-like text editing: caret blink, selection and clipboard shortcuts")
    text("Use Ctrl on Windows/Linux or Cmd on macOS for copy/cut/paste/select-all/undo/redo.", {
        style = { color = DEMO_MUTED }
    })
}

@UiComponent
private fun UiScope.textEditingSingleLine(
    textValue: String,
    onValueChange: (String) -> Unit,
    probes: TextEditingProbes,
    onLogHook: (String, Event, String?) -> Unit,
) {
    text("Single-line input")
    input(
        InputType.Text(
            value = textValue,
            placeholder = "Type and select text",
        ),
        {
            key = SINGLE_KEY
            style = { width = 100.percent }
            onFocusGain = {
                probes.onFocus()
                onLogHook("textEditing.single.focus", it, null)
            }
            onInput = { event ->
                onValueChange(event.value)
            }
            onMouseDrag = { event ->
                probes.onSelectionDrag()
                onLogHook("textEditing.selection.drag", event, "key=$SINGLE_KEY")
            }
            onKeyDown = { event ->
                recordTextEditingKeyEvent(event, SINGLE_KEY, probes, onLogHook)
            }
        },
    )
    text("Single-line: caret + selection visible in control", {
        style = { color = DEMO_MUTED }
    })
}

@UiComponent
private fun UiScope.textEditingPassword(
    textValue: String,
    onValueChange: (String) -> Unit,
    probes: TextEditingProbes,
    onLogHook: (String, Event, String?) -> Unit,
) {
    text("Password input (copy/cut restricted, paste allowed)")
    input(
        InputType.Password(
            value = textValue,
            placeholder = "password",
        ),
        {
            key = PASSWORD_KEY
            style = { width = 100.percent }
            onFocusGain = {
                probes.onFocus()
                onLogHook("textEditing.password.focus", it, null)
            }
            onInput = { event ->
                onValueChange(event.value)
            }
            onMouseDrag = { event ->
                probes.onSelectionDrag()
                onLogHook("textEditing.selection.drag", event, "key=$PASSWORD_KEY")
            }
            onKeyDown = { event ->
                recordTextEditingKeyEvent(event, PASSWORD_KEY, probes, onLogHook)
            }
        },
    )
    text("Password: masked selection/caret behavior", {
        style = { color = DEMO_MUTED }
    })
}

@UiComponent
private fun UiScope.textEditingArea(
    textValue: String,
    onValueChange: (String) -> Unit,
    probes: TextEditingProbes,
    onLogHook: (String, Event, String?) -> Unit,
) {
    text("Textarea")
    textarea({
        placeholder = "Multiline editing"
        key = AREA_KEY
        style = {
            width = 100.percent
            height = 3.em
        }
        value = textValue
        onFocusGain = {
            probes.onFocus()
            onLogHook("textEditing.area.focus", it, null)
        }
        onInput = { event ->
            onValueChange(event.value)
        }
        onMouseDrag = { event ->
            probes.onSelectionDrag()
            onLogHook("textEditing.selection.drag", event, "key=$AREA_KEY")
        }
        onKeyDown = { event ->
            recordTextEditingKeyEvent(event, AREA_KEY, probes, onLogHook)
        }
    })
    text("Textarea: multiline selection + scroll-aware caret", {
        style = { color = DEMO_MUTED }
    })
}

@UiComponent
private fun UiScope.textEditingChecklist(
    sawFocus: Boolean,
    sawSelectionDrag: Boolean,
    sawShiftSelection: Boolean,
    sawClipboardShortcut: Boolean,
) {
    text("Checklist")
    checklistLine("caret blinks when focused", sawFocus)
    checklistLine("mouse drag selects and highlights text", sawSelectionDrag)
    checklistLine("Shift + arrows extends selection", sawShiftSelection)
    checklistLine("copy/cut/paste/undo/redo shortcuts are handled", sawClipboardShortcut)
}

@UiComponent
private fun UiScope.textEditingResetButton(onReset: (Event) -> Unit) {
    button("Reset Checklist", {
        onMouseClick = { onReset(it) }
    })
}

/** Shared selection/clipboard observation for all three editors, so they cannot drift apart. */
private fun recordTextEditingKeyEvent(
    event: KeyboardKeyDownEvent,
    elementKey: String,
    probes: TextEditingProbes,
    onLogHook: (String, Event, String?) -> Unit,
) {
    if (KeyModifiers.shiftDown && isArrowLike(event.keyCode)) {
        probes.onShiftSelection()
        onLogHook("textEditing.selection.shiftKey", event, "key=$elementKey code=${event.keyCode}")
    }
    if (KeyModifiers.shortcutDown && isClipboardShortcut(event.keyCode)) {
        probes.onClipboardShortcut()
        onLogHook("textEditing.clipboard", event, "key=$elementKey code=${event.keyCode}")
    }
}

private fun UiScope.checklistLine(textValue: String, done: Boolean) {
    val mark = if (done) "[ok]" else "[ ]"
    val color = if (done) DEMO_OK else FAIL_COLOR
    text("$mark $textValue", {
        style = {
            this.color = color
            foregroundColor = color
        }
    })
}

private fun isArrowLike(keyCode: Int): Boolean =
    keyCode == KeyCodes.LEFT ||
        keyCode == KeyCodes.RIGHT ||
        keyCode == KeyCodes.UP ||
        keyCode == KeyCodes.DOWN ||
        keyCode == KeyCodes.HOME ||
        keyCode == KeyCodes.END

private fun isClipboardShortcut(keyCode: Int): Boolean =
    keyCode == KeyCodes.C ||
        keyCode == KeyCodes.X ||
        keyCode == KeyCodes.V ||
        keyCode == KeyCodes.A ||
        keyCode == KeyCodes.Z
