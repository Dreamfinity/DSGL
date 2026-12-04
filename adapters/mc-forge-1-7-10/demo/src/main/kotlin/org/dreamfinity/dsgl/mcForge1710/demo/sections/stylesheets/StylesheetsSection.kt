package org.dreamfinity.dsgl.mcForge1710.demo.sections.stylesheets

import org.dreamfinity.dsgl.core.dom.elements.InputType
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.event.Event
import org.dreamfinity.dsgl.core.hooks.useMemo
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

/** `(label, event)` - bumps the shared demo click counter and forwards the label to the section hook log. */
private typealias StyleDemoClick = (String, Event) -> Unit

@UiComponent
fun UiScope.stylesheetsSection(
    onLogHook: (String, Event, String?) -> Unit,
    onInfo: (String) -> Unit,
    loadStylesheetText: () -> String,
    saveStylesheetText: (String) -> Unit,
    onReloadStylesheets: () -> Unit,
) {
    val initialLoad by useMemo {
        runCatching { loadStylesheetText() }
    }
    var stylesheetReloadCount by useState(0)
    var stylesheetDemoTextValue by useState("")
    var stylesheetDemoClickCount by useState(0)
    var stylesheetEditorValue by useState(initialLoad.getOrDefault(""))
    var stylesheetEditorStatus by useState(initialLoadStatusOf(initialLoad))

    val onDemoClick: StyleDemoClick = { label, event ->
        stylesheetDemoClickCount += 1
        onLogHook(label, event, null)
    }

    div({
        key = "section.stylesheets"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        stylesheetsIntro()
        stylesheetsEditorCard(
            editorValue = stylesheetEditorValue,
            status = stylesheetEditorStatus,
            reloadCount = stylesheetReloadCount,
            clickCount = stylesheetDemoClickCount,
            onEditorChange = { next -> stylesheetEditorValue = next },
            onSave = { event ->
                runCatching {
                    saveStylesheetText(stylesheetEditorValue)
                }.onSuccess {
                    stylesheetEditorStatus = "saved"
                    onInfo("Stylesheet saved")
                }.onFailure { ex ->
                    stylesheetEditorStatus = "save failed: ${ex.javaClass.simpleName}"
                }
                onLogHook("styles.editor.save", event, null)
            },
            onLoad = { event ->
                runCatching {
                    loadStylesheetText()
                }.onSuccess { loaded ->
                    stylesheetEditorValue = loaded
                    stylesheetEditorStatus = "loaded"
                    onInfo("Stylesheet loaded")
                }.onFailure { ex ->
                    stylesheetEditorStatus = "load failed: ${ex.javaClass.simpleName}"
                }
                onLogHook("styles.editor.load", event, null)
            },
            onReload = { event ->
                onReloadStylesheets()
                stylesheetReloadCount += 1
                stylesheetEditorStatus = "reloaded #$stylesheetReloadCount"
                onLogHook("styles.reload.onMouseClick", event, null)
            },
        )
        stylesheetsSelectorsCard(onDemoClick)
        stylesheetsStatesCard(
            textValue = stylesheetDemoTextValue,
            onTextInput = { next, event ->
                stylesheetDemoTextValue = next
                onLogHook("styles.state.focusInput.onInput", event, "value=$next")
            },
            onDemoClick = onDemoClick,
        )
        stylesheetsVariablesCard(stylesheetDemoTextValue)
        stylesheetsUnitsCard()
    }
}

@UiComponent
private fun UiScope.stylesheetsIntro() {
    text("This section demonstrates DSS selectors, pseudo-states, vars and inline override.")
    text("Edit <gameDir>/dsgl/styles/*.dss then click Reload stylesheets.", {
        style = { color = DEMO_MUTED }
    })
}

@UiComponent
private fun UiScope.stylesheetsEditorCard(
    editorValue: String,
    status: String,
    reloadCount: Int,
    clickCount: Int,
    onEditorChange: (String) -> Unit,
    onSave: (Event) -> Unit,
    onLoad: (Event) -> Unit,
    onReload: (Event) -> Unit,
) {
    div({
        id = "stylesEditorCard"
        key = "styles.editor.card"
        className = "style-card editor"
        style = {
            padding = 4.px
            gap = 3.px
            border {
                width = 1.px
                color = 0xFF5E6A77.toInt()
            }
        }
    }) {
        text("Demo stylesheet editor: showcase_styles.dss")
        textarea({
            placeholder = "Stylesheet content"
            key = "styles.editor.textarea"
            value = editorValue
            style = {
                width = 100.percent
                height = 92.px
            }
            onInput = { event ->
                onEditorChange(event.value)
            }
            onValueChange = { event ->
                onEditorChange(event.value)
            }
        })
        div({
            style = {
                gap = 4.px
                display = Display.Flex
                flexDirection = FlexDirection.Row
            }
        }) {
            button("Save", {
                key = "styles.editor.save"
                onMouseClick = { event -> onSave(event) }
            })
            button("Load", {
                key = "styles.editor.load"
                onMouseClick = { event -> onLoad(event) }
            })
            button("Reload stylesheets", {
                key = "styles.reload.button"
                id = "stylesReloadButton"
                className = "primary"
                onMouseClick = { event -> onReload(event) }
            })
        }
        text(
            "status=$status; reloads=$reloadCount; clicks=$clickCount",
            { style = { color = DEMO_MUTED } },
        )
    }
}

@UiComponent
private fun UiScope.stylesheetsSelectorsCard(onDemoClick: StyleDemoClick) {
    div({
        id = "stylesSelectorsCard"
        key = "styles.selectors.card"
        className = "style-card selectors"
        style = {
            padding = 4.px
            gap = 3.px
            border {
                width = 1.px
                color = 0xFF5E6A77.toInt()
            }
        }
    }) {
        text("Selector matrix", {
            id = "stylesSelectorsTitle"
        })
        text("Targets: button, .accent, button.primary, #dangerAction", {
            style = { color = DEMO_MUTED }
        })
        div({
            style = {
                gap = 4.px
                display = Display.Flex
                flexDirection = FlexDirection.Row
            }
        }) {
            button("button", {
                key = "styles.selector.type"
                onMouseClick = { event -> onDemoClick("styles.selector.type", event) }
            })
            button(".accent", {
                key = "styles.selector.class"
                className = "accent"
                onMouseClick = { event -> onDemoClick("styles.selector.class", event) }
            })
            button("button.primary", {
                key = "styles.selector.typeClass"
                className = "primary"
                onMouseClick = { event -> onDemoClick("styles.selector.typeClass", event) }
            })
        }
        div({
            style = {
                gap = 4.px
                display = Display.Flex
                flexDirection = FlexDirection.Row
            }
        }) {
            button("#dangerAction", {
                key = "styles.selector.id"
                id = "dangerAction"
                onMouseClick = { event -> onDemoClick("styles.selector.id", event) }
            })
            button("Inline > stylesheet", {
                key = "styles.selector.inline"
                className = "primary"
                style = {
                    backgroundColor = 0xFF7A3A3A.toInt()
                    foregroundColor = 0xFFFFFFFF.toInt()
                    borderColor = 0xFFAA6666.toInt()
                    borderWidth = 1.px
                }
                onMouseClick = { event -> onDemoClick("styles.selector.inline", event) }
            })
        }
    }
}

@UiComponent
private fun UiScope.stylesheetsStatesCard(
    textValue: String,
    onTextInput: (String, Event) -> Unit,
    onDemoClick: StyleDemoClick,
) {
    div({
        id = "stylesStatesCard"
        key = "styles.states.card"
        className = "style-card states"
        style = {
            padding = 4.px
            gap = 3.px
            border {
                width = 1.px
                color = 0xFF5E6A77.toInt()
            }
        }
    }) {
        text("Pseudo-states: :hover, :active, :focus, :disabled")
        div({
            style = {
                gap = 4.px
                display = Display.Flex
                flexDirection = FlexDirection.Column
            }
        }) {
            button("Hover / Active target", {
                key = "styles.state.hoverActive"
                id = "hoverActiveTarget"
                className = "interactive-demo"
                onMouseClick = { event -> onDemoClick("styles.state.hoverActive", event) }
            })
            input(
                InputType.Text(
                    value = textValue,
                    placeholder = "Focus target",
                ),
                {
                    key = "styles.state.focusInput"
                    id = "focusInput"
                    className = "interactive-demo"
                    style = { width = 100.percent }
                    onInput = { event ->
                        onTextInput(event.value, event)
                    }
                },
            )
            button("Disabled", {
                key = "styles.state.disabled"
                id = "disabledTarget"
                className = "interactive-demo"
                disabled = true
            })
        }
    }
}

@UiComponent
private fun UiScope.stylesheetsVariablesCard(textValue: String) {
    div({
        key = "styles.variables.card"
        id = "stylesVarsCard"
        className = "style-card vars-demo"
        style = {
            padding = 4.px
            gap = 2.px
            border {
                width = 1.px
                color = 0xFF5E6A77.toInt()
            }
        }
    }) {
        text("Variable demo uses :root { --primary: ... } and var(--primary)")
        text("Try: .vars-demo { backgroundColor: var(--primary); borderColor: var(--accent); }", {
            style = { color = DEMO_MUTED }
        })
        text("focusInputValue='$textValue'", {
            style = { color = DEMO_MUTED }
        })
    }
}

@UiComponent
private fun UiScope.stylesheetsUnitsCard() {
    div({
        id = "stylesUnitsCard"
        key = "styles.units.card"
        className = "style-card units-demo"
        style = {
            padding = 4.px
            gap = 3.px
            border {
                width = 1.px
                color = 0xFF5E6A77.toInt()
            }
        }
    }) {
        text("CSS units demo: px, em, %, vw, vh")
        text("Resize window to see vw/vh change; % is relative to the playground.", {
            style = { color = DEMO_MUTED }
        })
        div({
            key = "styles.units.vwChip"
            className = "units-vw-chip"
            style = { height = 12.px }
        }) {
            text("20vw")
        }
        div({
            key = "styles.units.playground"
            className = "units-playground"
            style = { height = 66.px }
        }) {
            div({
                key = "styles.units.percentBox"
                className = "units-percent-box"
            }) {
                text("50% x 40%")
            }
        }
        text("1.25em text with 1em spacing", {
            className = "units-em-text"
        })
        div({
            key = "styles.units.vhBar"
            className = "units-vh-bar"
        }) {
            text("8vh")
        }
    }
}

/** Initial editor status derived from the first stylesheet load attempt. */
private fun initialLoadStatusOf(initialLoad: Result<String>): String =
    if (initialLoad.isSuccess) {
        "loaded"
    } else {
        "load failed: ${initialLoad
            .exceptionOrNull()
            ?.javaClass
            ?.simpleName ?: "unknown"}"
    }
