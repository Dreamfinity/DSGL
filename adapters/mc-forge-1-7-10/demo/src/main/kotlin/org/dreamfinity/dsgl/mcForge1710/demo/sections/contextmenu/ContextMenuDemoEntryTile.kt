package org.dreamfinity.dsgl.mcForge1710.demo.sections.contextmenu

import org.dreamfinity.dsgl.core.dnd.*
import org.dreamfinity.dsgl.core.dom.elements.InputType
import org.dreamfinity.dsgl.core.dom.onContextMenu
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.style.AlignItems
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.JustifyContent

/**
 * One file-manager tile. Keyed by the entry id at the call site so its state follows the file rather than the grid
 * slot when the list is sorted, renamed, or an entry is deleted from the middle.
 *
 * The descriptor factories below stay unannotated on purpose: they return a `Draggable`/`Droppable` and render no
 * DOM, and `useDraggable`/`useDroppable` already open their own frames keyed by `nodeKey`.
 */
@UiComponent
internal fun UiScope.contextMenuEntryTile(store: ContextMenuStore, file: ContextMenuDemoFile) {
    val tileKey = "context.fs.tile.${file.id}"
    val iconURL = iconFor(file)
    val draggable = entryTileDraggable(file, tileKey, iconURL)
    val droppable =
        if (file.isDirectory) {
            entryTileDroppable(store, tileKey, file)
        } else {
            null
        }
    val isEditingName = store.state.renameTargetId == file.id
    val isSelected = store.state.fileSelection == file.name
    val isDropHover = store.state.dragHoverDirectoryId == file.id
    val tileNode =
        div({
            key = tileKey
            onMouseClick = { event ->
                if (!isEditingName && event.mouseButton == MouseButton.LEFT) {
                    store.handleEntryClick(file)
                }
            }
            style = {
                width = TILE_WIDTH.px
                minHeight = (TILE_WIDTH + TILE_LABEL_HEIGHT).px
                backgroundColor =
                    when {
                        isDropHover -> 0xFF43607A.toInt()
                        isSelected -> 0xFF3A5168.toInt()
                        else -> 0xFF33414E.toInt()
                    }
                border {
                    width = 1.px
                    color = if (isDropHover) 0xFF9BC2E9.toInt() else 0xFF596B7D.toInt()
                }
                display = Display.Flex
                flexDirection = FlexDirection.Column
                alignItems = AlignItems.Center
                justifyContent = JustifyContent.Center
            }
            applyDraggable(draggable)
            if (droppable != null) {
                applyDroppable(droppable)
            }
        }) {
            img(iconURL, {
                style = {
                    width = TILE_ICON_SIZE.px
                    height = TILE_ICON_SIZE.px
                }
            })
            entryTileLabel(store, file, isEditingName)
        }
    tileNode.onContextMenu {
        val anchorX = anchorRect?.x ?: mouseX
        val anchorY = anchorRect?.y ?: mouseY
        store.recordCursor(
            owner = "file:${file.id}",
            mouseX = mouseX,
            mouseY = mouseY,
            localX = mouseX - anchorX,
            localY = mouseY - anchorY,
        )
        openMenu(contextMenuEntryMenu(store, file))
    }
}

private fun UiScope.entryTileDraggable(file: ContextMenuDemoFile, tileKey: String, iconURL: String): Draggable =
    useDraggable(
        id = file.id,
        nodeKey = tileKey,
        type = "context.fs.entry",
        data = file.id,
        previewMode = DragPreviewMode.GHOST,
        hideSourceWhileDragging = false,
        renderPreview = {
            val offset = TILE_GHOST_SIZE / 2
            image(iconURL, -offset, -offset, TILE_GHOST_SIZE, TILE_GHOST_SIZE)
            rect(-offset, -offset, TILE_GHOST_SIZE, TILE_GHOST_SIZE, TILE_GHOST_SCRIM)
        },
        onDragStart = { event ->
            event.dataTransfer.setDragImage(tileKey, 0, 0)
        },
    )

private fun UiScope.entryTileDroppable(
    store: ContextMenuStore,
    tileKey: String,
    file: ContextMenuDemoFile,
): Droppable =
    useDroppable(
        id = "context.fs.dir.${file.id}",
        nodeKey = tileKey,
        accepts = { active ->
            val activeId = active.id ?: return@useDroppable false
            store.canDropIntoDirectory(activeId, file.id)
        },
        onDragEnter = { event, active ->
            val activeId = active?.id
            if (activeId != null && store.canDropIntoDirectory(activeId, file.id)) {
                store.state = store.state.copy(dragHoverDirectoryId = file.id)
                event.cancelled = true
            }
        },
        onDragOver = { event, active ->
            val activeId = active?.id
            if (activeId != null && store.canDropIntoDirectory(activeId, file.id)) {
                store.state = store.state.copy(dragHoverDirectoryId = file.id)
                event.cancelled = true
            }
        },
        onDragLeave = { event, _ ->
            if (store.state.dragHoverDirectoryId == file.id) {
                store.state = store.state.copy(dragHoverDirectoryId = null)
            }
            event.cancelled = true
        },
        onDrop = { event, active ->
            val moving = store.entryById(active?.id) ?: return@useDroppable
            store.moveFile(moving, file.id)
            event.cancelled = true
        },
    )

private fun UiScope.entryTileLabel(store: ContextMenuStore, file: ContextMenuDemoFile, isEditingName: Boolean) {
    if (isEditingName) {
        input(
            InputType.Text(
                value = store.state.renameDraft,
                placeholder = "Name",
            ),
            {
                key = "contextMenu.rename.inline.${file.id}"
                onInput = { event ->
                    store.state = store.state.copy(renameDraft = event.value)
                }
                onKeyDown = { event ->
                    when (event.keyCode) {
                        KeyCodes.ENTER -> store.applyRename()
                        KeyCodes.ESCAPE -> store.cancelRename()
                    }
                }
            },
        )
    } else {
        text(file.name, {
            style = { color = if (file.locked) 0xFFE9A56E.toInt() else 0xFFEAF2FD.toInt() }
        })
    }
}
