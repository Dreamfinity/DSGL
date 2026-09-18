package org.dreamfinity.dsgl.mcForge1710.demo.sections.dragdrop

import org.dreamfinity.dsgl.core.dnd.*
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.style.AlignItems
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.JustifyItems
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

/**
 * ORIGINAL-preview reorder lane: the dragged card detaches and its slot keeps a placeholder.
 *
 * The cards are keyed by item id at the call site. That is the part that matters - an unkeyed `@UiComponent`
 * sibling is identified by its ordinal, so in a list that reorders its hook state would follow the slot rather than
 * the item. Calling hooks is not itself a reason to leave a component unannotated.
 */
@UiComponent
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

@UiComponent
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
                key(item.id) { laneCard(store, item, sourceKey) }
            }
            if (store.shouldShowLaneAppendGap(sourceKey)) {
                laneAppendGap()
            }
        }
    }
}

@UiComponent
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
        CardWithItemProps(
            item = item,
            sortDescriptor = sortable,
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
        ).apply { key = "dnd.lane.card.${item.id}" },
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
