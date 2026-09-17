package org.dreamfinity.dsgl.mcForge1710.demo.sections.inputsgallery

import org.dreamfinity.dsgl.core.dom.elements.InputOption
import org.dreamfinity.dsgl.core.dom.elements.InputType
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.portal.DomainPortalServices
import org.dreamfinity.dsgl.core.select.SelectStyle
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED
import java.time.Instant
import java.time.ZoneId

private val inputsCheckboxOptions =
    listOf(
        InputOption("alpha", "Alpha"),
        InputOption("beta", "Beta"),
        InputOption("gamma", "Gamma"),
    )

private val inputsRadioOptions =
    listOf(
        InputOption("north", "North"),
        InputOption("center", "Center"),
        InputOption("south", "South"),
    )

@UiComponent
fun UiScope.inputsGallerySection(clippingScrollDemoText: String, onClippingScrollDemoTextChange: (String) -> Unit) {
    applyDemoSelectStyle()

    div({
        key = "section.inputs"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        inputsGalleryIntro()
        div({
            style = {
                gap = 6.px
                display = Display.Flex
                flexDirection = FlexDirection.Row
            }
        }) {
            inputsBasicColumn()
            inputsChoiceColumn()
        }
        inputsTextareaField()
        inputsSelectShowcase()
        inputsClippingDemo(clippingScrollDemoText, onClippingScrollDemoTextChange)
    }
}

@UiComponent
private fun UiScope.inputsGalleryIntro() {
    text("All InputType variants are interactive below.")
    text(
        "Validation examples: allowed chars, min/max, step, date format.",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
private fun UiScope.inputsBasicColumn() {
    var sharedRangeValue by useState(35L)

    div({
        key = "inputs.left"
        style = {
            flexGrow = 1f
            gap = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        inputsStaticFields()
        inputsSharedNumberAndRange(sharedRangeValue) { next -> sharedRangeValue = next }
    }
}

@UiComponent
private fun UiScope.inputsStaticFields() {
    text("Text (A-F/0-9, max 8)")
    input(
        InputType.Text(
            value = "A1",
            placeholder = "hex",
            allowedChars = "0123456789ABCDEF",
            maxLength = 8,
        ),
        {
            key = "input.text"
            style = { width = 100.percent }
        },
    )

    text("Password (max 12)")
    input(
        InputType.Password(
            value = "",
            placeholder = "secret",
            maxLength = 12,
        ),
        {
            key = "input.password"
            style = { width = 100.percent }
        },
    )

    text("Number (10..20, wheel when focused)")
    input(
        InputType.Number(
            value = 15,
            placeholder = "10..20",
            min = 10,
            max = 20,
        ),
        {
            key = "input.number.basic"
            style = { width = 100.percent }
        },
    )
}

@UiComponent
private fun UiScope.inputsSharedNumberAndRange(rangeValue: Long, onRangeChange: (Long) -> Unit) {
    text("Number 0..100 wired with slider below")
    input(
        InputType.Number(
            value = rangeValue,
            placeholder = "0..100",
            min = 0,
            max = 100,
        ),
        {
            key = "input.number.shared"
            style = { width = 100.percent }
            onInput = { event ->
                onRangeChange((event.parsedValue as? Long) ?: rangeValue)
            }
            onValueChange = { event ->
                onRangeChange(event.value.toLongOrNull() ?: rangeValue)
            }
        },
    )

    text("Range (step 5, value=$rangeValue)")
    input(
        InputType.Range(
            value = rangeValue,
            min = 0,
            max = 100,
            step = 5,
        ),
        {
            key = "input.range"
            style = { width = 100.percent }
            onInput = { event ->
                onRangeChange((event.parsedValue as? Long) ?: rangeValue)
            }
            onValueChange = { event ->
                onRangeChange(event.value.toLongOrNull() ?: rangeValue)
            }
        },
    )
}

@UiComponent
private fun UiScope.inputsChoiceColumn() {
    var inputCheckboxValue by useState(setOf("alpha"))
    var inputRadioValue by useState<String?>("center")
    var toggleBasicValue by useState(false)
    var toggleSecondaryValue by useState(true)
    var openedAt by useState(Instant.now())
    var timeZoneId by useState(ZoneId.systemDefault())

    div({
        key = "inputs.right"
        style = {
            flexGrow = 1f
            gap = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        inputsCheckboxField(inputCheckboxValue) { next -> inputCheckboxValue = next }
        inputsRadioField(inputRadioValue) { next -> inputRadioValue = next }
        inputsToggleFields(toggleBasicValue, toggleSecondaryValue) { next -> toggleBasicValue = next }
        inputsDateField(openedAt, timeZoneId)
    }
}

@UiComponent
private fun UiScope.inputsCheckboxField(checkboxValue: Set<String>, onCheckboxChange: (Set<String>) -> Unit) {
    text("Checkbox (min 1, max 2)")
    input(
        InputType.Checkbox(
            variants = inputsCheckboxOptions,
            selected = checkboxValue,
            minSelected = 1,
            maxSelected = 2,
        ),
        {
            key = "input.checkbox"
            style = { width = 100.percent }
            onInput = { event ->
                onCheckboxChange(parseCheckboxSelection(event.parsedValue))
            }
            onValueChange = { event ->
                onCheckboxChange(parseCheckboxSelection(event.parsedValue))
            }
        },
    )
    text(
        "Selected: ${checkboxValue.toList().sorted().joinToString(",")}",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
private fun UiScope.inputsRadioField(radioValue: String?, onRadioChange: (String?) -> Unit) {
    text("Radio")
    input(
        InputType.Radio(
            variants = inputsRadioOptions,
            selected = radioValue,
        ),
        {
            key = "input.radio"
            style = { width = 100.percent }
            onInput = { event ->
                onRadioChange(event.parsedValue as? String)
            }
            onValueChange = { event ->
                onRadioChange(event.parsedValue as? String)
            }
        },
    )
    text("Selected: ${radioValue ?: "-"}", { style = { color = DEMO_MUTED } })
}

@UiComponent
private fun UiScope.inputsToggleFields(toggleOn: Boolean, secondaryOn: Boolean, onToggleChange: (Boolean) -> Unit) {
    text("Toggle (iOS-like)")
    div({
        key = "inputs.toggle.row"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            gap = 6.px
        }
    }) {
        toggle({
            key = "input.toggle.basic"
            checked = toggleOn
            onValueChange = { event ->
                onToggleChange(event.parsedValue as? Boolean ?: false)
            }
        })
        text(if (toggleOn) "On" else "Off", { style = { color = DEMO_MUTED } })
    }

    text("Disabled toggle")
    toggle({
        key = "input.toggle.disabled"
        checked = secondaryOn
        disabled = true
    })
}

@UiComponent
private fun UiScope.inputsDateField(openedAt: Instant, zone: ZoneId) {
    text("Date (dd.MM.yyyy HH:mm)")
    input(
        InputType.Date(
            value = openedAt,
            zoneId = zone,
        ),
        {
            key = "input.date"
            style = { width = 100.percent }
        },
    )
    text("Opened: $openedAt", { style = { color = DEMO_MUTED } })
}

@UiComponent
private fun UiScope.inputsTextareaField() {
    text("Textarea (multiline input)")
    textarea({
        key = "input.textarea"
        placeholder = "Type multiple lines"
        style = {
            width = 100.percent
            height = 40.px
        }
    })
}

@UiComponent
private fun UiScope.inputsSelectShowcase() {
    var selectBasicValue by useState<String?>(null)
    var selectManyValue by useState<String?>("item-05")
    var selectDisabledValue by useState<String?>("locked")
    var selectDynamicValue by useState<String?>("alpha")
    var selectDynamicAlt by useState(false)

    text("Select (portal popup + keyboard + disabled options)")
    text(
        "Use Enter/Space/ArrowDown when focused. Esc closes popup. Wheel scrolls long list.",
        { style = { color = DEMO_MUTED } },
    )

    div({
        key = "inputs.select.row"
        style = {
            gap = 6.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        inputsSelectLeftColumn(
            basicValue = selectBasicValue,
            manyValue = selectManyValue,
            onBasicChange = { next -> selectBasicValue = next },
            onManyChange = { next -> selectManyValue = next },
        )
        inputsSelectRightColumn(
            disabledValue = selectDisabledValue,
            dynamicValue = selectDynamicValue,
            useAltOptions = selectDynamicAlt,
            onDisabledChange = { next -> selectDisabledValue = next },
            onDynamicChange = { next -> selectDynamicValue = next },
            onToggleOptionSet = { selectDynamicAlt = !selectDynamicAlt },
        )
    }
    text(
        "Select state: basic=${selectBasicValue ?: "-"} many=${selectManyValue ?: "-"} " +
            "dynamic=${selectDynamicValue ?: "-"}",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
private fun UiScope.inputsSelectLeftColumn(
    basicValue: String?,
    manyValue: String?,
    onBasicChange: (String?) -> Unit,
    onManyChange: (String?) -> Unit,
) {
    div({
        key = "inputs.select.left"
        style = {
            flexGrow = 1f
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        text("Basic")
        select({
            key = "input.select.basic"
            value = basicValue
            style = { width = 100.percent }
            onValueChange = { event ->
                onBasicChange(event.value)
            }
        }) {
            placeholder("Choose a fruit")
            option("apple", "Apple")
            option("banana", "Banana")
            separator("sep-1")
            group("Citrus") {
                option("orange", "Orange")
                option("lemon", "Lemon")
                option("pomelo", "Pomelo") { enabled(false) }
            }
        }

        text("Many options (scroll)")
        select({
            key = "input.select.many"
            value = manyValue
            style = {
                maxHeight = 15.em
                width = 100.percent
            }
            onValueChange = { event ->
                onManyChange(event.value)
            }
        }) {
            placeholder("Pick one")
            repeat(100) { index ->
                val id = "item-${index.toString().padStart(2, '0')}"
                option(id, "Item ${index.toString().padStart(2, '0')}") {
                    enabled(index % 9 != 0)
                }
            }
        }
    }
}

@UiComponent
private fun UiScope.inputsSelectRightColumn(
    disabledValue: String?,
    dynamicValue: String?,
    useAltOptions: Boolean,
    onDisabledChange: (String?) -> Unit,
    onDynamicChange: (String?) -> Unit,
    onToggleOptionSet: () -> Unit,
) {
    div({
        key = "inputs.select.right"
        style = {
            flexGrow = 1f
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        text("Disabled select")
        select({
            key = "input.select.disabled"
            value = disabledValue
            disabled = true
            style = { width = 100.percent }
            onValueChange = { event ->
                onDisabledChange(event.value)
            }
        }) {
            option("locked", "Locked value")
            option("alt", "Alternative")
        }

        button(if (useAltOptions) "Use option set A" else "Use option set B", {
            onMouseClick = { onToggleOptionSet() }
        })
        text("Dynamic options")
        select({
            key = "input.select.dynamic"
            value = dynamicValue
            style = { width = 100.percent }
            onValueChange = { event ->
                onDynamicChange(event.value)
            }
        }) {
            placeholder("Dynamic set")
            if (useAltOptions) {
                option("alpha", "Alpha")
                option("beta", "Beta")
                option("gamma", "Gamma")
            } else {
                option("delta", "Delta")
                option("epsilon", "Epsilon")
                option("theta", "Theta")
            }
        }
    }
}

@UiComponent
private fun UiScope.inputsClippingDemo(demoText: String, onDemoTextChange: (String) -> Unit) {
    text("Clipping + internal scrolling demo (100 lines prefilled)", { style = { color = DEMO_MUTED } })
    inputsClippingControls()
    inputsClippingRow(demoText, onDemoTextChange)
}

@UiComponent
private fun UiScope.inputsClippingControls() {
    div({
        key = "input.textarea.clip.demo.controls"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button("Clear Focus", { onMouseClick = { FocusManager.clearFocus() } })
        text(
            "1) Clear focus  2) wheel-scroll textarea  3) click visible text: caret must land exactly under cursor",
            { style = { color = DEMO_MUTED } },
        )
    }
}

@UiComponent
private fun UiScope.inputsClippingRow(demoText: String, onDemoTextChange: (String) -> Unit) {
    div({
        key = "input.textarea.clip.demo.row"
        style = {
            gap = 4.px
            height = 8.em
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        div({
            key = "input.textarea.clip.left"
            style = {
                width = 42.px
                height = 100.percent
                backgroundColor = 0xFF5A3434.toInt()
                padding = 2.px
            }
        }) {
            text("L", { style = { color = 0xFFFFD0D0.toInt() } })
        }
        textarea({
            placeholder = "Scroll with wheel / PgUp / PgDn"
            key = "input.textarea.clip"
            style = {
                flexGrow = 1f
            }
            value = demoText
            onInput = { event ->
                onDemoTextChange(event.value)
            }
            onValueChange = { event ->
                onDemoTextChange(event.value)
            }
        })
        div({
            key = "input.textarea.clip.right"
            style = {
                width = 42.px
                height = 100.percent
                backgroundColor = 0xFF345A34.toInt()
                padding = 2.px
            }
        }) {
            text("R", { style = { color = 0xFFD0FFD0.toInt() } })
        }
    }
}

/** Applies the demo's select popup styling to the Application-domain select engine, once per render as before. */
private fun applyDemoSelectStyle() {
    DomainPortalServices.applicationSelectEngine.setStyle(
        SelectStyle(
            panelBackgroundColor = 0xFF202A35.toInt(),
            panelBorderColor = 0xFF607286.toInt(),
            panelShadowColor = 0x70101926,
            optionHoverBackgroundColor = 0xFF33506B.toInt(),
            optionSelectedBackgroundColor = 0xFF2A4258.toInt(),
            groupTextColor = 0xFFB7C6D6.toInt(),
            openDurationMs = 120L,
            closeDurationMs = 90L,
        ),
    )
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
