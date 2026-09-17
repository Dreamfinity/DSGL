package org.dreamfinity.dsgl.mcForge1710.demo.sections.dragdrop

import org.dreamfinity.dsgl.core.dnd.*
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.style.AlignItems
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.JustifyItems
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

/**
 * ORIGINAL-preview reorder lane. Not a `@UiComponent`: it calls `useDroppable` and `useSortable`, and annotating a
 * hook-bearing helper would push a fresh component frame and reset the drag bindings on every render.
 */
internal fun UiScope.originalModeReorder(store: DndStore, sourceKey: Any?) {
    div({
        key = "dnd.original.panel"
        style = {
            minWidth = 200.px
            gap = 3.px
            padding = 3.px
            backgroundColor = 0xFF2D333B.toInt()
            border {
                width = 1.px
                color = 0xFF6B7785.toInt()
            }
            display = Display.Flex
            flexDirection = FlexDirection.Column
            flexGrow = 1.0f
        }
    }) {
        text("ORIGINAL mode: reorder list")
        text("Detached source follows cursor; slot uses placeholder.", { style = { color = DEMO_MUTED } })
        laneColumnWrapper(store, sourceKey)
    }
}

private fun UiScope.laneColumnWrapper(store: DndStore, sourceKey: Any?) {
    val laneDroppable =
        useDroppable(
            id = "lane",
            nodeKey = "dnd.lane.column",
            accepts = { active -> !active.id.isNullOrBlank() },
            onDragOver = { event, _ -> store.handleDndLaneOver(event) },
            onDragLeave = { _, _ -> store.clearLaneReorderHover() },
            onDrop = { event, _ -> store.handleDndLaneDrop(event) },
        )
    div({
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            justifyItems = JustifyItems.Center
            alignItems = AlignItems.Center
            gap = 4.px
        }
    }) {
        val state = store.state
        div({
            key = "dnd.lane.column"
            style = {
                gap = 6.px
                backgroundColor = if (state.reorderHoverLaneAppend) LANE_HIGHLIGHT_FILL else 0x00000000
                border {
                    width = 1.px
                    color = if (state.reorderHoverLaneAppend) 0xFF9EC4E3.toInt() else LANE_IDLE_BORDER
                }
                display = Display.Flex
                flexDirection = FlexDirection.Column
            }
            applyDroppable(laneDroppable)
        }) {
            if (state.items.isEmpty()) {
                text("No items available - drop here", { style = { color = DEMO_MUTED } })
            }
            state.items.forEach { item ->
                laneCard(store, item, sourceKey)
            }
            if (store.shouldShowLaneAppendGap(sourceKey)) {
                laneAppendGap()
            }
        }
    }
}

private fun UiScope.laneCard(store: DndStore, item: DndDemoItem, sourceKey: Any?) {
    val draggedId = extractCardIdFromDragKey(sourceKey)
    val indicator = store.laneIndicatorForCard(item.id, sourceKey)
    val isDraggedItem = draggedId != null && draggedId == item.id
    val sortable =
        useSortable(
            id = item.id,
            nodeKey = "dnd.lane.card.${item.id}",
            containerId = "lane",
            items =
                store.state.items
                    .map { it.id },
            data = item,
            previewMode = DragPreviewMode.ORIGINAL,
            hideSourceWhileDragging = true,
        )
    cardWithItem(
        item = item,
        cardKey = "dnd.lane.card.${item.id}",
        sortable = sortable,
        draggableEnabled = !isDraggedItem,
        highlighted = indicator != DndLaneIndicator.NONE,
        insertionIndicator = indicator,
        extraListeners =
            DndListeners(
                onDragStart = { event -> store.handleDndStart(item, event) },
                onDrag = { event -> store.handleDndDrag(event) },
                onDragEnd = { event -> store.handleDndEnd(event) },
                onDragOver =
                    if (isDraggedItem) {
                        null
                    } else {
                        { event ->
                            store.handleDndCardReorderOver(item.id, resolveInsertAfter(event), event)
                        }
                    },
                onDrop =
                    if (isDraggedItem) {
                        null
                    } else {
                        { event ->
                            store.handleDndCardReorderDrop(item.id, resolveInsertAfter(event), event)
                        }
                    },
            ),
    )
}

private fun UiScope.laneAppendGap() {
    div({
        key = "dnd.lane.append.gap"
        style = {
            backgroundColor = LANE_HIGHLIGHT_FILL
            border {
                width = 1.px
                color = 0xFF9EC4E3.toInt()
            }
            borderRadius = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
            alignItems = AlignItems.Center
        }
    }) {
        text("APPEND", { style = { color = 0xFFD3E8FB.toInt() } })
    }
}
