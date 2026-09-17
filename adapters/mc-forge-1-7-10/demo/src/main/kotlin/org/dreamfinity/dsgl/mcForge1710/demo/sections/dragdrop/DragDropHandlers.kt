package org.dreamfinity.dsgl.mcForge1710.demo.sections.dragdrop

import org.dreamfinity.dsgl.core.dnd.*

internal fun DndStore.clearLaneReorderHover() {
    update { current ->
        current.copy(
            reorderHoverTargetId = null,
            reorderHoverInsertAfter = false,
            reorderHoverLaneAppend = false,
        )
    }
}

internal fun DndStore.resetDndItems(source: String) {
    state =
        DndSectionState(
            items = defaultDndItems(),
            smoothFactor = state.smoothFactor,
        )
    onInfo("DnD demo list reset by $source")
}

internal fun DndStore.updateDndSmoothing(delta: Double) {
    val next = (state.smoothFactor + delta).coerceIn(0.0, SMOOTHING_MAX)
    update { current -> current.copy(smoothFactor = next) }
    DndSystem.setSmoothingFactor(next)
    onInfo("DnD smoothing k=${"%.1f".format(next)}")
}

internal fun DndStore.handleDndStart(item: DndDemoItem, event: DragStartEvent) {
    val sourceBounds = event.target?.bounds
    val offsetX =
        if (sourceBounds != null) {
            (event.mouseX - sourceBounds.x).coerceIn(0, sourceBounds.width.coerceAtLeast(1))
        } else {
            0
        }
    val offsetY =
        if (sourceBounds != null) {
            (event.mouseY - sourceBounds.y).coerceIn(0, sourceBounds.height.coerceAtLeast(1))
        } else {
            0
        }
    event.dataTransfer.setData("text/plain", item.label)
    event.dataTransfer.setData("application/x-dsgl-item-id", item.id)
    event.dataTransfer.effectAllowed = EffectAllowed.COPY_MOVE
    event.dataTransfer.dropEffect = DropEffect.MOVE
    if (!state.ghostEnabled) {
        event.dataTransfer.hideGhost()
    }
    val sourceKey =
        event.target
            ?.key
            ?.toString()
    if (!sourceKey.isNullOrBlank()) {
        event.dataTransfer.setDragImage(sourceKey, offsetX, offsetY)
    }
    clearLaneReorderHover()
    update { current ->
        current.copy(
            activeItem = item.label,
            transferTypes = event.dataTransfer.transferTypeLabel(),
            dropEffect = event.dataTransfer.dropEffectLabel(),
            lastAction = "dragstart ${item.label}",
            debugOverId = "none",
            debugOverContainerId = "none",
            debugCandidatesCount = 0,
            debugInsertPosition = "none",
            debugExcludesActiveCard = true,
        )
    }
    val mode =
        event.target
            ?.dragPreviewMode
            ?.name
            ?.lowercase() ?: "unknown"
    log("dnd.onDragStart", event, "item=${item.id} mode=$mode")
}

internal fun DndStore.handleDndDrag(event: DragEvent) {
    val tick = state.dragTickCount + 1
    update { current ->
        current.copy(
            dragTickCount = tick,
            transferTypes = event.dataTransfer.transferTypeLabel(),
            dropEffect = event.dataTransfer.dropEffectLabel(),
        )
    }
    if (tick % DRAG_LOG_TICK_INTERVAL == 0) {
        log("dnd.onDrag", event, "tick=$tick")
    }
}

internal fun DndStore.handleDndLaneOver(event: DragOverEvent) {
    val laneNode = event.target
    val draggedId = event.dataTransfer.getData("application/x-dsgl-item-id")
    val intent = resolveLaneIntentFromMouse(laneNode, event.mouseY, draggedId)
    update { current ->
        current.copy(
            reorderHoverLaneAppend = intent.append,
            reorderHoverTargetId = intent.targetId,
            reorderHoverInsertAfter = intent.insertAfter,
            debugOverContainerId = "lane",
            debugOverId = intent.targetId ?: "append",
            debugCandidatesCount = laneCandidateCount(laneNode, draggedId),
            debugInsertPosition = intent.insertPositionLabel(),
            debugExcludesActiveCard = true,
            dropEffect = event.dataTransfer.dropEffectLabel(),
        )
    }
    event.acceptDrop(DropEffect.MOVE)
}

internal fun DndStore.handleDndLaneDrop(event: DropEvent) {
    val draggedId = event.dataTransfer.getData("application/x-dsgl-item-id") ?: return
    val laneNode = event.target
    val intent = resolveLaneIntentFromMouse(laneNode, event.mouseY, draggedId)
    val moved =
        commitLaneReorderDrop(
            draggedId = draggedId,
            targetId = intent.targetId,
            insertAfter = if (intent.append) null else intent.insertAfter,
            dropOnLane = intent.append,
        )
    if (moved) {
        onInfo(
            "Lane drop: drag=$draggedId target=${intent.targetId ?: "lane"} pos=${intent.insertPositionLabel()}",
        )
    }
    clearLaneReorderHover()
    update { current ->
        current.copy(
            dropEffect = event.dataTransfer.dropEffectLabel(),
            debugOverId = "none",
            debugOverContainerId = "none",
            debugInsertPosition = "none",
        )
    }
    log(
        "dnd.reorder.lane.onDrop",
        event,
        "dragged=$draggedId target=${intent.targetId ?: "lane"} append=${intent.append}",
    )
}

internal fun DndStore.handleDndCardReorderOver(targetCardId: String, insertAfter: Boolean, event: DragOverEvent) {
    val draggedId = event.dataTransfer.getData("application/x-dsgl-item-id")
    if (draggedId != null && draggedId == targetCardId) return
    val laneNode = event.target?.parent
    update { current ->
        current.copy(
            reorderHoverTargetId = targetCardId,
            reorderHoverInsertAfter = insertAfter,
            reorderHoverLaneAppend = false,
            debugOverContainerId = "lane",
            debugOverId = targetCardId,
            debugCandidatesCount = laneCandidateCount(laneNode, draggedId),
            debugInsertPosition = if (insertAfter) "after" else "before",
            debugExcludesActiveCard = true,
            dropEffect = event.dataTransfer.dropEffectLabel(),
        )
    }
    event.acceptDrop(DropEffect.MOVE)
    event.cancelled = true
}

internal fun DndStore.handleDndCardReorderDrop(targetCardId: String, insertAfter: Boolean, event: DropEvent) {
    val draggedId = event.dataTransfer.getData("application/x-dsgl-item-id") ?: return
    if (draggedId == targetCardId) return
    val moved = commitLaneReorderDrop(draggedId, targetCardId, insertAfter, dropOnLane = false)
    if (moved) {
        onInfo("Card drop: drag=$draggedId target=$targetCardId pos=${if (insertAfter) "after" else "before"}")
    }
    clearLaneReorderHover()
    update { current ->
        current.copy(
            debugOverId = "none",
            debugOverContainerId = "none",
            debugInsertPosition = "none",
            dropEffect = event.dataTransfer.dropEffectLabel(),
        )
    }
    event.cancelled = true
    log(
        "dnd.reorder.card.onDrop",
        event,
        "dragged=$draggedId target=$targetCardId pos=${if (insertAfter) "after" else "before"}",
    )
}

internal fun DndStore.handleDndBoxOver(boxId: String, event: DragOverEvent) {
    clearLaneReorderHover()
    update { current ->
        current.copy(
            hoverZone = boxId,
            debugOverId = boxId,
            debugOverContainerId = "box:$boxId",
            debugInsertPosition = "drop",
            debugCandidatesCount = 1,
            debugExcludesActiveCard = true,
            dropEffect = event.dataTransfer.dropEffectLabel(),
        )
    }
    event.acceptDrop(DropEffect.MOVE)
}

internal fun DndStore.handleDndBoxDrop(boxId: String, event: DropEvent) {
    val draggedId = event.dataTransfer.getData("application/x-dsgl-item-id") ?: return
    val moved = moveCardToBox(draggedId, boxId)
    if (moved) {
        update { current -> current.copy(hoverZone = boxId, lastAction = "moved $draggedId to $boxId") }
    }
    update { current -> current.copy(dropEffect = event.dataTransfer.dropEffectLabel()) }
    log("dnd.$boxId.onDrop", event, "dragged=$draggedId")
}

internal fun DndStore.handleDndEnd(event: DragEndEvent) {
    clearLaneReorderHover()
    update { current ->
        current.copy(
            hoverZone = "none",
            dropEffect =
                event.finalDropEffect.name
                    .lowercase(),
            lastAction = "dragend drop=${event.didDrop} effect=${event.finalDropEffect.name.lowercase()}",
            activeItem = "none",
            debugOverId = "none",
            debugOverContainerId = "none",
            debugCandidatesCount = 0,
            debugInsertPosition = "none",
        )
    }
    log("dnd.onDragEnd", event, "drop=${event.didDrop}")
}

/** The monitor mirrors global drag state into the section's own debug readout. */
internal fun dragDropMonitorCallbacks(store: DndStore): DragDropMonitorCallbacks =
    DragDropMonitorCallbacks(
        onDragMove = { active, over ->
            store.update { current ->
                current.copy(
                    activeItem = active.id ?: active.sourceKey?.toString() ?: "none",
                    debugOverContainerId = if (over == null) "none" else "target",
                    debugOverId = over?.toString() ?: "none",
                )
            }
        },
        onDragOver = { active, over ->
            store.update { current ->
                current.copy(
                    dropEffect =
                        active.dropEffect.name
                            .lowercase(),
                    debugOverId = over?.toString() ?: "none",
                )
            }
        },
        onDragEnd = { _, _, effect ->
            store.update { current ->
                current.copy(
                    dropEffect = effect.name.lowercase(),
                    debugOverId = "none",
                    debugOverContainerId = "none",
                )
            }
        },
        onDragCancel = {
            store.update { current ->
                current.copy(
                    debugOverId = "none",
                    debugOverContainerId = "none",
                )
            }
        },
    )

private fun DataTransfer.transferTypeLabel(): String =
    types
        .sorted()
        .joinToString(",")
        .ifBlank { "-" }

private fun DataTransfer.dropEffectLabel(): String =
    dropEffect.name
        .lowercase()

private fun LaneHoverIntent.insertPositionLabel(): String =
    when {
        append -> "append"
        insertAfter -> "after"
        else -> "before"
    }
