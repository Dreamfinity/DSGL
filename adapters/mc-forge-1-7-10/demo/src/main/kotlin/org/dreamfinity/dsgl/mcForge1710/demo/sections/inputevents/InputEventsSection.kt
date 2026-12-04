package org.dreamfinity.dsgl.mcForge1710.demo.sections.inputevents

import org.dreamfinity.dsgl.core.dom.elements.InputOption
import org.dreamfinity.dsgl.core.dom.elements.InputType
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.event.Event
import org.dreamfinity.dsgl.core.event.FocusGainEvent
import org.dreamfinity.dsgl.core.event.FocusLoseEvent
import org.dreamfinity.dsgl.core.event.InputEvent
import org.dreamfinity.dsgl.core.event.ValueChangedEvent
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.Overflow
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_SURFACE_ALT
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** `(control, phase, value, event)` - appends one line to the demo log and forwards to the section hook log. */
private typealias InputEventLogger = (String, String, String, Event) -> Unit

private val inputEventCheckboxOptions =
    listOf(
        InputOption("alpha", "Alpha"),
        InputOption("beta", "Beta"),
        InputOption("gamma", "Gamma"),
    )

private val inputEventRadioOptions =
    listOf(
        InputOption("north", "North"),
        InputOption("center", "Center"),
        InputOption("south", "South"),
    )

private val inputEventTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")

@UiComponent
fun UiScope.inputEventsSection(onLogHook: (String, Event, String?) -> Unit) {
    var inputEventTextValue by useState("")
    var inputEventTextareaValue by useState("Multiline event sample")
    var inputEventCheckboxValue by useState(setOf("alpha"))
    var inputEventRadioValue by useState<String?>("center")
    var inputEventRangeValue by useState(35L)
    var inputEventLogEntries by useState(emptyList<String>())

    val appendInputEvent: InputEventLogger = { control, phase, value, event ->
        val time = LocalTime.now().format(inputEventTimeFormatter)
        val line = "$time $control.$phase value=$value"
        inputEventLogEntries = (listOf(line) + inputEventLogEntries).take(8)
        onLogHook("inputEvents.$control.$phase", event, "value=$value")
    }

    div({
        key = "section.inputEvents"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        inputEventsIntro()
        div({
            style = {
                gap = 6.px
                display = Display.Flex
                flexDirection = FlexDirection.Row
            }
        }) {
            inputEventsTextColumn(
                textValue = inputEventTextValue,
                textareaValue = inputEventTextareaValue,
                onTextChange = { next -> inputEventTextValue = next },
                onTextareaChange = { next -> inputEventTextareaValue = next },
                onEvent = appendInputEvent,
            )
            inputEventsControlColumn(
                checkboxValue = inputEventCheckboxValue,
                radioValue = inputEventRadioValue,
                rangeValue = inputEventRangeValue,
                onCheckboxChange = { next -> inputEventCheckboxValue = next },
                onRadioChange = { next -> inputEventRadioValue = next },
                onRangeChange = { next -> inputEventRangeValue = next },
                onEvent = appendInputEvent,
            )
        }
        inputEventsLogControls(inputEventLogEntries.size) { inputEventLogEntries = emptyList() }
        inputEventsLogPanel(inputEventLogEntries)
    }
}

@UiComponent
private fun UiScope.inputEventsIntro() {
    text("HTML-like events demo: onFocus/onBlur/onInput/onChange")
    text(
        "Proof case: type in text field, then click elsewhere -> onInput per key, onChange on blur.",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
private fun UiScope.inputEventsTextColumn(
    textValue: String,
    textareaValue: String,
    onTextChange: (String) -> Unit,
    onTextareaChange: (String) -> Unit,
    onEvent: InputEventLogger,
) {
    div({
        key = "inputEvents.left"
        style = {
            flexGrow = 1f
            gap = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        text("Text input")
        inputEventsTextField(textValue, onTextChange, onEvent)
        text("Textarea")
        inputEventsTextArea(textareaValue, onTextareaChange, onEvent)
    }
}

@UiComponent
private fun UiScope.inputEventsTextField(
    textValue: String,
    onTextChange: (String) -> Unit,
    onEvent: InputEventLogger,
) {
    input(InputType.Text(value = textValue, placeholder = "Type then blur"), {
        key = "inputEvents.text"
        style = { width = 100.percent }
        onFocusGain = { event: FocusGainEvent ->
            onEvent("text", "focus", textValue, event)
        }
        onFocusLose = { event: FocusLoseEvent ->
            onEvent("text", "blur", textValue, event)
        }
        onInput = { event: InputEvent ->
            onTextChange(event.value)
            onEvent("text", "input", event.value, event)
        }
        onValueChange = { event: ValueChangedEvent ->
            onTextChange(event.value)
            onEvent("text", "change", event.value, event)
        }
    })
}

@UiComponent
private fun UiScope.inputEventsTextArea(textValue: String, onTextChange: (String) -> Unit, onEvent: InputEventLogger) {
    textarea({
        placeholder = "Multiline event sample"
        key = "inputEvents.textarea"
        style = {
            width = 100.percent
            height = 46.px
        }
        value = textValue
        onFocusGain = { event: FocusGainEvent ->
            onEvent("textarea", "focus", textValue, event)
        }
        onFocusLose = { event: FocusLoseEvent ->
            onEvent("textarea", "blur", textValue, event)
        }
        onInput = { event: InputEvent ->
            onTextChange(event.value)
            onEvent("textarea", "input", event.value.replace("\n", "\\n"), event)
        }
        onValueChange = { event: ValueChangedEvent ->
            onTextChange(event.value)
            onEvent("textarea", "change", event.value.replace("\n", "\\n"), event)
        }
    })
}

@UiComponent
private fun UiScope.inputEventsControlColumn(
    checkboxValue: Set<String>,
    radioValue: String?,
    rangeValue: Long,
    onCheckboxChange: (Set<String>) -> Unit,
    onRadioChange: (String?) -> Unit,
    onRangeChange: (Long) -> Unit,
    onEvent: InputEventLogger,
) {
    div({
        key = "inputEvents.right"
        style = {
            flexGrow = 1f
            gap = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        text("Checkbox")
        inputEventsCheckbox(checkboxValue, onCheckboxChange, onEvent)
        text("Radio")
        inputEventsRadio(radioValue, onRadioChange, onEvent)
        text("Range")
        inputEventsRange(rangeValue, onRangeChange, onEvent)
        text(
            "Range value=$rangeValue",
            { style = { color = DEMO_MUTED } },
        )
    }
}

@UiComponent
private fun UiScope.inputEventsCheckbox(
    checkboxValue: Set<String>,
    onCheckboxChange: (Set<String>) -> Unit,
    onEvent: InputEventLogger,
) {
    val selectionLabel =
        checkboxValue
            .toList()
            .sorted()
            .joinToString(",")
    input(
        InputType.Checkbox(
            variants = inputEventCheckboxOptions,
            selected = checkboxValue,
            minSelected = 0,
            maxSelected = 3,
        ),
        {
            key = "inputEvents.checkbox"
            style = { width = 100.percent }
            onFocusGain = { event: FocusGainEvent ->
                onEvent("checkbox", "focus", selectionLabel, event)
            }
            onFocusLose = { event: FocusLoseEvent ->
                onEvent("checkbox", "blur", selectionLabel, event)
            }
            onInput = { event: InputEvent ->
                onCheckboxChange(parseCheckboxSelection(event.parsedValue))
                onEvent("checkbox", "input", event.value, event)
            }
            onValueChange = { event: ValueChangedEvent ->
                onCheckboxChange(parseCheckboxSelection(event.parsedValue))
                onEvent("checkbox", "change", event.value, event)
            }
        },
    )
}

@UiComponent
private fun UiScope.inputEventsRadio(
    radioValue: String?,
    onRadioChange: (String?) -> Unit,
    onEvent: InputEventLogger,
) {
    input(
        InputType.Radio(
            variants = inputEventRadioOptions,
            selected = radioValue,
        ),
        {
            key = "inputEvents.radio"
            style = { width = 100.percent }
            onFocusGain = { event: FocusGainEvent ->
                onEvent("radio", "focus", radioValue ?: "", event)
            }
            onFocusLose = { event: FocusLoseEvent ->
                onEvent("radio", "blur", radioValue ?: "", event)
            }
            onInput = { event: InputEvent ->
                onRadioChange(event.parsedValue as? String)
                onEvent("radio", "input", event.value, event)
            }
            onValueChange = { event: ValueChangedEvent ->
                onRadioChange(event.parsedValue as? String)
                onEvent("radio", "change", event.value, event)
            }
        },
    )
}

@UiComponent
private fun UiScope.inputEventsRange(rangeValue: Long, onRangeChange: (Long) -> Unit, onEvent: InputEventLogger) {
    input(
        InputType.Range(
            value = rangeValue,
            min = 0,
            max = 100,
            step = 1,
        ),
        {
            key = "inputEvents.range"
            style = { width = 100.percent }
            onFocusGain = { event: FocusGainEvent ->
                onEvent("range", "focus", rangeValue.toString(), event)
            }
            onFocusLose = { event: FocusLoseEvent ->
                onEvent("range", "blur", rangeValue.toString(), event)
            }
            onInput = { event: InputEvent ->
                onRangeChange((event.parsedValue as? Long) ?: rangeValue)
                onEvent("range", "input", event.value, event)
            }
            onValueChange = { event: ValueChangedEvent ->
                onRangeChange((event.parsedValue as? Long) ?: rangeValue)
                onEvent("range", "change", event.value, event)
            }
        },
    )
}

@UiComponent
private fun UiScope.inputEventsLogControls(entryCount: Int, onClear: () -> Unit) {
    div({
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button("Clear Log", {
            onMouseClick = { onClear() }
        })
        text(
            "Entries=$entryCount",
            { style = { color = DEMO_MUTED } },
        )
    }
}

@UiComponent
private fun UiScope.inputEventsLogPanel(entries: List<String>) {
    div({
        key = "inputEvents.logPanel"
        style = {
            width = 100.percent
            maxHeight = 25.em
            display = Display.Flex
            flexDirection = FlexDirection.Column
            overflowY = Overflow.Auto
            backgroundColor = DEMO_SURFACE_ALT
            padding = 3.px
            border {
                width = 1.px
                color = 0xFF6A7785.toInt()
            }
        }
    }) {
        if (entries.isEmpty()) {
            text("No input events yet.", { style = { color = DEMO_MUTED } })
        } else {
            entries.forEach { line ->
                text(line)
            }
        }
    }
}

private fun parseCheckboxSelection(parsedValue: Any?): Set<String> {
    val parsedSet = parsedValue as? Set<*>
    if (parsedSet != null) {
        return parsedSet.mapNotNull { it as? String }.toSet()
    }
    val parsedString = parsedValue as? String
    if (!parsedString.isNullOrBlank()) {
        return parsedString
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    }
    return emptySet()
}
