package org.dreamfinity.dsgl.mcForge1710.demo.sections.dragdrop

import org.dreamfinity.dsgl.core.dnd.*
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.style.AlignItems
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

private val demoBoxes =
    listOf(
        Triple("dnd.box.a", "Box A", "box-a"),
        Triple("dnd.box.b", "Box B", "box-b"),
        Triple("dnd.box.c", "Box C", "box-c"),
    )

private val boxColors =
    mapOf(
        "box-a" to 0xFF314B3A.toInt(),
        "box-b" to 0xFF5A3434.toInt(),
        "box-c" to 0xFF354A5A.toInt(),
    )

/**
 * GHOST-preview drop buckets. Boxes are keyed by box id and the cards inside them by item id: both lists change
 * membership while a drag is in flight, and an unkeyed `@UiComponent` sibling is identified by its ordinal.
 */
@UiComponent
internal fun UiScope.renderGhostModeBoxes(store: DndStore) {
    div({
        key = "dnd.ghost.panel"
        style = {
            minWidth = 200.px
            flexGrow = 1.0f
            gap = 4.px
            padding = 3.px
            backgroundColor = 0xFF2D333B.toInt()
            border {
                width = 1.px
                color = 0xFF6B7785.toInt()
            }
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        text("Buckets: drop card to move it into a box")
        text("Ghost toggle applies to drag previews in this panel.", { style = { color = DEMO_MUTED } })
        demoBoxes.forEach { (boxKey, title, boxId) ->
            key(boxId) {
                dropBox(
                    store = store,
                    boxKey = boxKey,
                    title = title,
                    boxId = boxId,
                    color = boxColors.getValue(boxId),
                    cards =
                        store.state.boxes[boxId]
                            .orEmpty(),
                )
            }
        }
        button("Reset DnD", { onMouseClick = { store.resetDndItems("button") } })
    }
}

@UiComponent
private fun UiScope.dropBox(
    store: DndStore,
    boxKey: Any,
    title: String,
    boxId: String,
    color: Int,
    cards: List<DndDemoItem>,
) {
    val highlighted = store.state.hoverZone == boxId
    val dropDescriptor =
        useDroppable(
            id = boxId,
            nodeKey = boxKey,
            accepts = { active -> !active.id.isNullOrBlank() },
            onDragEnter = { event, _ ->
                store.update { current -> current.copy(hoverZone = boxId) }
                store.log("dnd.$boxId.onDragEnter", event, null)
            },
            onDragOver = { event, _ -> store.handleDndBoxOver(boxId, event) },
            onDragLeave = { event, _ ->
                if (highlighted) {
                    store.update { current -> current.copy(hoverZone = "none") }
                }
                store.log("dnd.$boxId.onDragLeave", event, null)
            },
            onDrop = { event, _ -> store.handleDndBoxDrop(boxId, event) },
        )
    div({
        key = boxKey
        style = {
            padding = 4.px
            gap = 2.px
            backgroundColor = if (highlighted) lighten(color, HIGHLIGHT_DELTA) else color
            border {
                width = 1.px
                this.color = 0xFF8A94A2.toInt()
            }
            borderRadius = 3.px
        }
        applyDroppable(dropDescriptor)
    }) {
        text("$title (${cards.size})")
        if (cards.isEmpty()) {
            text("Drop here", { style = { this.color = DEMO_MUTED } })
        } else {
            dropBoxCards(store, boxKey, boxId, cards)
        }
    }
}

@UiComponent
private fun UiScope.dropBoxCards(
    store: DndStore,
    boxKey: Any,
    boxId: String,
    cards: List<DndDemoItem>,
) {
    div({
        style = {
            key = "$boxKey.cards"
            gap = 2.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        cards.take(BOX_VISIBLE_CARDS).forEach { item ->
            val draggable =
                useDraggable(
                    id = item.id,
                    nodeKey = "dnd.box.$boxId.card.${item.id}",
                    type = "card",
                    data = item,
                    previewMode = DragPreviewMode.GHOST,
                    hideSourceWhileDragging = store.state.hideSourceWhileDragging,
                    onDragStart = { event -> store.handleDndStart(item, event) },
                    onDrag = { event -> store.handleDndDrag(event) },
                    onDragEnd = { event -> store.handleDndEnd(event) },
                )
            cardWithItem(
                CardWithItemProps(item = item, dragDescriptor = draggable).apply {
                    key = "dnd.box.$boxId.card.${item.id}"
                },
            )
        }
        if (cards.size > BOX_VISIBLE_CARDS) {
            text("+${cards.size - BOX_VISIBLE_CARDS}", { style = { this.color = DEMO_MUTED } })
        }
    }
}

/**
 * Identity comes from `props.key`: the compiler plugin reads it off the props object and uses it as the component's
 * sibling key, and the same value is forwarded as the root DOM key below.
 */
@UiComponent
internal fun UiScope.cardWithItem(props: CardWithItemProps) {
    val item = props.item
    val cardKey = props.key ?: item.id
    val draggingThis =
        props.sortDescriptor?.isDragging
            ?: props.dragDescriptor?.isDragging
            ?: DndSystem.monitor(cardKey).isDragging
    val accent = itemAccentColor(item.id)
    val base = itemBaseColor(item.id)
    div({
        key = cardKey
        dragPlaceholder = {
            fillColor = DRAG_PLACEHOLDER_FILL
            borderColor = accent
            borderWidth = 1
        }
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            alignItems = AlignItems.Center
            padding = 2.px
            gap = 1.px
            backgroundColor =
                when {
                    draggingThis -> lighten(base, HIGHLIGHT_DELTA + DRAGGING_EXTRA_DELTA)
                    props.highlighted -> lighten(base, HIGHLIGHT_DELTA)
                    else -> base
                }
            border {
                width = 1.px
                color = accent
            }
            borderRadius = 3.px
            applyInsertionGap(props.insertionIndicator)
        }
        when {
            props.sortDescriptor != null -> applySortable(props.sortDescriptor)
            props.dragDescriptor != null -> applyDraggable(props.dragDescriptor)
            else -> this.draggable = props.draggableEnabled
        }
        if (!props.draggableEnabled) {
            this.draggable = false
        }
        applyDndListeners(props.extraListeners)
    }) {
        div({
            key = "$cardKey.accent"
            style = {
                backgroundColor = lighten(accent, ACCENT_LIGHTEN_DELTA)
                borderRadius = 2.px
            }
        })
        itemStack(item.stack, {
            key = "dnd.stack.${item.id}"
            style = {
                border {
                    width = 1.px
                    color = ITEM_STACK_BORDER
                }
                backgroundColor = ITEM_STACK_BACKGROUND
            }
        })
        text(item.label, {
            style = { color = if (draggingThis) 0xFFFFFFFF.toInt() else 0xFFEAF2FD.toInt() }
        })
    }
}

private fun StyleScope.applyInsertionGap(insertionIndicator: DndLaneIndicator) {
    when (insertionIndicator) {
        DndLaneIndicator.BEFORE ->
            margin {
                top = INSERTION_GAP_PX.px
                right = 0.px
                bottom = 0.px
                left = 0.px
            }
        DndLaneIndicator.AFTER ->
            margin {
                top = 0.px
                right = 0.px
                bottom = INSERTION_GAP_PX.px
                left = 0.px
            }
        DndLaneIndicator.NONE -> Unit
    }
}
