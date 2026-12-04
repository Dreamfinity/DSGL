package org.dreamfinity.dsgl.mcForge1710.demo.sections.dragdrop

import org.dreamfinity.dsgl.core.dnd.DndSystem
import org.dreamfinity.dsgl.core.dnd.useDragDropMonitor
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.event.Event
import org.dreamfinity.dsgl.core.hooks.useEffect
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.AlignItems
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

@UiComponent
fun UiScope.dragNDropSection(
    onInfo: (String) -> Unit,
    onClearLogs: () -> Unit,
    onLogHook: (String, Event, String?) -> Unit,
) {
    var state by useState(DndSectionState())
    val store =
        DndStore(
            read = { state },
            write = { next -> state = next },
            onInfo = onInfo,
            onLogHook = onLogHook,
        )

    useEffect(state.smoothFactor) {
        DndSystem.setSmoothingFactor(state.smoothFactor)
    }

    useDragDropMonitor(dragDropMonitorCallbacks(store))

    val monitor = DndSystem.monitor()

    div({
        key = "section.dragDrop"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        dragDropStatus(
            state = state,
            monitorMode = monitor.mode?.name ?: "none",
            monitorSource = monitor.sourceKey?.toString() ?: "none",
        )
        dragDropToolbar(store, state, onClearLogs)
        dragDropSmoothingControls(store, state.smoothFactor)
        div({
            key = "dnd.main"
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                gap = 6.px
                alignItems = AlignItems.Stretch
            }
        }) {
            originalModeReorder(store, monitor.sourceKey)
            renderGhostModeBoxes(store)
        }
    }
}

@UiComponent
private fun UiScope.dragDropStatus(state: DndSectionState, monitorMode: String, monitorSource: String) {
    text("Drag preview modes: ORIGINAL (detached source) and GHOST (portal preview).")
    text(
        "active=${state.activeItem} mode=$monitorMode " +
            "effect=${state.dropEffect} hover=${state.hoverZone}",
        { style = { color = DEMO_MUTED } },
    )
    text("types=${state.transferTypes} dragTicks=${state.dragTickCount} action=${state.lastAction}", {
        style = { color = DEMO_MUTED }
    })
    text(
        "debug active=$monitorSource over=${state.debugOverId} " +
            "container=${state.debugOverContainerId}",
        { style = { color = DEMO_MUTED } },
    )
    text(
        "candidates=${state.debugCandidatesCount} insert=${state.debugInsertPosition} " +
            "excludeActive=${state.debugExcludesActiveCard}",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
private fun UiScope.dragDropToolbar(store: DndStore, state: DndSectionState, onClearLogs: () -> Unit) {
    div({
        style = {
            gap = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button(if (state.ghostEnabled) "Ghost ON" else "Ghost OFF", {
            onMouseClick = {
                val next = !store.state.ghostEnabled
                store.update { current -> current.copy(ghostEnabled = next) }
                store.onInfo("DnD ghost=$next")
            }
        })
        button(if (state.hideSourceWhileDragging) "Hide ON" else "Hide OFF", {
            onMouseClick = {
                val next = !store.state.hideSourceWhileDragging
                store.update { current -> current.copy(hideSourceWhileDragging = next) }
                store.onInfo("DnD hideSource=$next")
            }
        })
        button("Reset state", { onMouseClick = { store.resetDndItems("toolbar") } })
        button("Reset logs", { onMouseClick = { onClearLogs() } })
    }
}

@UiComponent
private fun UiScope.dragDropSmoothingControls(store: DndStore, smoothFactor: Double) {
    div({
        style = {
            gap = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button("k-", { onMouseClick = { store.updateDndSmoothing(-SMOOTHING_STEP) } })
        button("k+", { onMouseClick = { store.updateDndSmoothing(SMOOTHING_STEP) } })
        text("smoothing k=${"%.1f".format(smoothFactor)}", { style = { color = DEMO_MUTED } })
    }
}
