package org.dreamfinity.dsgl.mcForge1710.demo.sections.dragdrop

import org.dreamfinity.dsgl.core.dnd.DragOverEvent
import org.dreamfinity.dsgl.core.dnd.DropEvent
import org.dreamfinity.dsgl.core.dom.DOMNode
import kotlin.math.abs

/** Pixels below the last card that still count as "drop at the end of the lane". */
private const val LANE_APPEND_SLACK_PX = 4

internal fun extractCardIdFromDragKey(sourceKey: Any?): String? {
    val key = sourceKey as? String ?: return null
    val marker = ".card."
    val markerIndex = key.indexOf(marker)
    if (markerIndex < 0) return null
    return key.substring(markerIndex + marker.length).takeIf { it.isNotBlank() }
}

internal fun resolveInsertAfter(event: DragOverEvent): Boolean {
    val target = event.target ?: return false
    val splitY = target.bounds.y + (target.bounds.height / 2)
    return event.mouseY >= splitY
}

internal fun resolveInsertAfter(event: DropEvent): Boolean {
    val target = event.target ?: return false
    val splitY = target.bounds.y + (target.bounds.height / 2)
    return event.mouseY >= splitY
}

internal fun laneCards(laneNode: DOMNode?, excludedCardId: String?): List<Pair<String, DOMNode>> {
    if (laneNode == null) return emptyList()
    return laneNode.children
        .mapNotNull { child ->
            val id = extractCardIdFromDragKey(child.key) ?: return@mapNotNull null
            if (excludedCardId != null && id == excludedCardId) return@mapNotNull null
            id to child
        }.sortedBy { (_, node) -> node.bounds.y }
}

internal fun laneCandidateCount(laneNode: DOMNode?, excludedCardId: String?): Int =
    laneCards(laneNode, excludedCardId).size

internal fun resolveLaneIntentFromMouse(laneNode: DOMNode?, mouseY: Int, excludedCardId: String?): LaneHoverIntent {
    val cards = laneCards(laneNode, excludedCardId)
    if (cards.isEmpty()) return LaneHoverIntent(targetId = null, insertAfter = false, append = true)
    val lastCard = cards.last().second
    if (mouseY >= lastCard.bounds.y + lastCard.bounds.height + LANE_APPEND_SLACK_PX) {
        return LaneHoverIntent(targetId = null, insertAfter = false, append = true)
    }
    val target =
        cards.minByOrNull { (_, node) ->
            abs(mouseY - (node.bounds.y + (node.bounds.height / 2)))
        } ?: return LaneHoverIntent(targetId = null, insertAfter = false, append = true)
    val splitY = target.second.bounds.y + (target.second.bounds.height / 2)
    return LaneHoverIntent(targetId = target.first, insertAfter = mouseY >= splitY, append = false)
}

internal fun DndStore.extractCard(
    cardId: String,
): Triple<DndDemoItem, List<DndDemoItem>, LinkedHashMap<String, MutableList<DndDemoItem>>>? {
    val current = state
    val lane = current.items.toMutableList()
    val boxes =
        linkedMapOf<String, MutableList<DndDemoItem>>().apply {
            current.boxes.forEach { (key, list) ->
                this[key] = list.toMutableList()
            }
        }
    val laneIndex = lane.indexOfFirst { it.id == cardId }
    if (laneIndex >= 0) {
        val card = lane.removeAt(laneIndex)
        return Triple(card, lane, boxes)
    }
    boxes.forEach { (_, list) ->
        val boxIndex = list.indexOfFirst { it.id == cardId }
        if (boxIndex >= 0) {
            val card = list.removeAt(boxIndex)
            return Triple(card, lane, boxes)
        }
    }
    return null
}

internal fun DndStore.wouldLaneReorderChange(
    draggedId: String,
    targetId: String?,
    insertAfter: Boolean?,
    dropOnLane: Boolean,
): Boolean {
    val current = state
    val laneIds =
        current.items
            .map { it.id }
            .toMutableList()
    val sourceIndex = laneIds.indexOf(draggedId)
    if (sourceIndex < 0) return true
    val removed = laneIds.removeAt(sourceIndex)
    val targetIndex = targetId?.let { laneIds.indexOf(it) } ?: -1
    val destinationIndex =
        when {
            dropOnLane || targetId == null -> laneIds.size
            targetIndex < 0 -> laneIds.size
            insertAfter == true -> (targetIndex + 1).coerceAtMost(laneIds.size)
            else -> targetIndex.coerceIn(0, laneIds.size)
        }
    laneIds.add(destinationIndex, removed)
    return laneIds != current.items.map { it.id }
}

internal fun DndStore.commitLaneReorderDrop(
    draggedId: String,
    targetId: String?,
    insertAfter: Boolean?,
    dropOnLane: Boolean,
): Boolean {
    val extracted = extractCard(draggedId) ?: return false
    val card = extracted.first
    val lane = extracted.second.toMutableList()
    val boxes = extracted.third
    val targetIndex = targetId?.let { id -> lane.indexOfFirst { it.id == id } } ?: -1
    val insertIndex =
        when {
            dropOnLane || targetId == null || targetIndex < 0 -> lane.size
            insertAfter == true -> (targetIndex + 1).coerceAtMost(lane.size)
            else -> targetIndex.coerceIn(0, lane.size)
        }
    lane.add(insertIndex, card)
    if (!dropOnLane && !wouldLaneReorderChange(draggedId, targetId, insertAfter, dropOnLane)) {
        return false
    }
    update { current ->
        current.copy(
            items = lane,
            boxes = boxes.mapValuesTo(linkedMapOf()) { (_, value) -> value.toList() },
        )
    }
    return true
}

internal fun DndStore.moveCardToBox(cardId: String, boxId: String): Boolean {
    val extracted = extractCard(cardId) ?: return false
    val lane = extracted.second.toMutableList()
    val boxes = extracted.third
    val target = boxes.getOrPut(boxId) { mutableListOf() }
    target.add(extracted.first)
    update { current ->
        current.copy(
            items = lane,
            boxes = boxes.mapValuesTo(linkedMapOf()) { (_, value) -> value.toList() },
        )
    }
    return true
}

internal fun DndStore.laneIndicatorForCard(cardId: String, sourceKey: Any?): DndLaneIndicator {
    val current = state
    if (current.reorderHoverLaneAppend) return DndLaneIndicator.NONE
    if (current.reorderHoverTargetId != cardId) return DndLaneIndicator.NONE
    val draggedId = extractCardIdFromDragKey(sourceKey) ?: return DndLaneIndicator.NONE
    val wouldChange =
        wouldLaneReorderChange(
            draggedId = draggedId,
            targetId = cardId,
            insertAfter = current.reorderHoverInsertAfter,
            dropOnLane = false,
        )
    if (!wouldChange) return DndLaneIndicator.NONE
    return if (current.reorderHoverInsertAfter) DndLaneIndicator.AFTER else DndLaneIndicator.BEFORE
}

internal fun DndStore.shouldShowLaneAppendGap(sourceKey: Any?): Boolean {
    val current = state
    if (!current.reorderHoverLaneAppend) return false
    val draggedId = extractCardIdFromDragKey(sourceKey) ?: return true
    if (!wouldLaneReorderChange(draggedId, targetId = null, insertAfter = null, dropOnLane = true)) return false
    val index = current.items.indexOfFirst { it.id == draggedId }
    if (index < 0) return true
    return index != current.items.lastIndex
}
