package org.dreamfinity.dsgl.mcForge1710.demo.sections.focusrebuild

import org.dreamfinity.dsgl.core.dom.elements.InputType
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.event.Event
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.event.KeyInput
import org.dreamfinity.dsgl.core.event.KeyModifiers
import org.dreamfinity.dsgl.core.event.KeyboardKeyDownEvent
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

@UiComponent
fun UiScope.focusRebuildSection(
    renderPasses: Int,
    onManualInvalidate: (String) -> Unit,
    onInfo: (String) -> Unit,
    onLogHook: (String, Event, String?) -> Unit,
) {
    var focusStableValue by useState("")
    var focusUnstableValue by useState("")
    var focusStableEnterRebuilds by useState(0)
    var focusKeyVersion by useState(0)
    var autoRebuildCounter by useState(0)
    var manualInvalidateCount by useState(0)
    var lastManualReason by useState("none")

    fun requestLocalManualInvalidate(reason: String) {
        manualInvalidateCount += 1
        lastManualReason = reason
        onManualInvalidate(reason)
    }

    div({
        key = "section.focusRebuild"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        focusRebuildIntro()
        focusRebuildStatus(
            renderPasses = renderPasses,
            autoState = autoRebuildCounter,
            manualInvalidates = manualInvalidateCount,
            stableEnterRebuilds = focusStableEnterRebuilds,
            focusKeyVersion = focusKeyVersion,
        )
        focusStableInput(
            value = focusStableValue,
            onMutateValue = { mutate -> focusStableValue = mutate(focusStableValue) },
            onEnter = {
                focusStableEnterRebuilds += 1
                requestLocalManualInvalidate("stable input Enter")
            },
            onLogHook = onLogHook,
        )
        focusUnstableInput(
            value = focusUnstableValue,
            focusKeyVersion = focusKeyVersion,
            onMutateValue = { mutate -> focusUnstableValue = mutate(focusUnstableValue) },
            onLogHook = onLogHook,
        )
        focusRebuildActions(
            onAutoState = {
                autoRebuildCounter += 1
                onInfo("Focus/Rebuild: state counter increment")
            },
            onManualInvalidateClick = {
                requestLocalManualInvalidate("focus section button")
                onInfo("Focus/Rebuild: manual invalidate button")
            },
        )
        focusRebuildKeyControls(
            lastManualReason = lastManualReason,
            onBumpKey = {
                focusKeyVersion += 1
                requestLocalManualInvalidate("unstable key version changed")
                onInfo("Focus/Rebuild: unstable key version=$focusKeyVersion")
            },
        )
    }
}

@UiComponent
private fun UiScope.focusRebuildIntro() {
    text("Stable key focus test: focus first field, press Enter to rebuild, keep typing.")
    text("Unstable key field changes key version and demonstrates focus/key instability.", {
        style = { color = DEMO_MUTED }
    })
}

@UiComponent
private fun UiScope.focusRebuildStatus(
    renderPasses: Int,
    autoState: Int,
    manualInvalidates: Int,
    stableEnterRebuilds: Int,
    focusKeyVersion: Int,
) {
    text(
        "renderPasses=$renderPasses autoState=$autoState manualInvalidates=$manualInvalidates",
        { style = { color = DEMO_MUTED } },
    )
    text(
        "stableEnterRebuilds=$stableEnterRebuilds unstableKeyVersion=$focusKeyVersion",
        { style = { color = DEMO_MUTED } },
    )
}

/**
 * [onMutateValue] takes a transform rather than a finished string on purpose. [value] is a render-time snapshot,
 * but Minecraft drains its whole keyboard queue between two frames, so several key-downs can be dispatched against
 * one snapshot. Applying the mutation in the caller's scope keeps it reading the live `useState` cell, which is what
 * stops the second keystroke of a fast burst from overwriting the first.
 */
@UiComponent
private fun UiScope.focusStableInput(
    value: String,
    onMutateValue: ((String) -> String) -> Unit,
    onEnter: () -> Unit,
    onLogHook: (String, Event, String?) -> Unit,
) {
    input(
        InputType.Text(
            value = value,
            placeholder = "Stable key input (press Enter to rebuild)",
        ),
        {
            key = "focus.stable.input"
            style = { width = 100.percent }
            onKeyDown = { event ->
                if (event.keyCode == KeyCodes.ENTER) {
                    onEnter()
                    onLogHook("focus.stable.onKeyDown", event, "manual rebuild")
                } else {
                    onMutateValue { current -> applyTextMutation(current, event, maxLength = 28) }
                    onLogHook("focus.stable.onKeyDown", event, null)
                }
            }
            onKeyUp = { event ->
                onLogHook("focus.stable.onKeyUp", event, null)
            }
        },
    )
}

/**
 * The `key` here deliberately embeds [focusKeyVersion] so bumping it remounts the input and drops focus - that
 * instability is the behaviour this demo exists to show. Do not stabilise it.
 *
 * [onMutateValue] takes a transform for the same reason as [focusStableInput].
 */
@UiComponent
private fun UiScope.focusUnstableInput(
    value: String,
    focusKeyVersion: Int,
    onMutateValue: ((String) -> String) -> Unit,
    onLogHook: (String, Event, String?) -> Unit,
) {
    input(
        InputType.Text(
            value = value,
            placeholder = "Unstable key input",
        ),
        {
            key = "focus.unstable.input.$focusKeyVersion"
            style = { width = 100.percent }
            onKeyDown = { event ->
                onMutateValue { current -> applyTextMutation(current, event, maxLength = 28) }
                onLogHook("focus.unstable.onKeyDown", event, null)
            }
        },
    )
}

@UiComponent
private fun UiScope.focusRebuildActions(onAutoState: () -> Unit, onManualInvalidateClick: () -> Unit) {
    div({
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button("Auto state +1", {
            onMouseClick = { onAutoState() }
        })
        button("Manual invalidate", {
            onMouseClick = { onManualInvalidateClick() }
        })
    }
}

@UiComponent
private fun UiScope.focusRebuildKeyControls(lastManualReason: String, onBumpKey: () -> Unit) {
    div({
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button("Bump unstable key", {
            onMouseClick = { onBumpKey() }
        })
        text(
            "lastManualReason=$lastManualReason",
            { style = { color = DEMO_MUTED } },
        )
    }
}

private fun applyTextMutation(
    current: String,
    event: KeyboardKeyDownEvent,
    allowedChars: String? = null,
    maxLength: Int? = null,
): String {
    if (event.keyCode == KeyCodes.BACKSPACE) {
        if (current.isEmpty()) return current
        return current.dropLast(1)
    }

    var ch = event.keyChar
    if (ch < ' ' || ch.code == 127) return current
    ch = KeyInput.applyShift(ch, KeyModifiers.shiftDown)
    if (allowedChars != null && !allowedChars.contains(ch)) return current
    val next = current + ch
    if (maxLength != null && next.length > maxLength) return current
    return next
}
