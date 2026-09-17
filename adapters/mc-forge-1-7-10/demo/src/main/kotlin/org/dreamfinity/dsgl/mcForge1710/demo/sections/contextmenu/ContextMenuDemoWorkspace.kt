package org.dreamfinity.dsgl.mcForge1710.demo.sections.contextmenu

import org.dreamfinity.dsgl.core.dnd.Droppable
import org.dreamfinity.dsgl.core.dnd.applyDroppable
import org.dreamfinity.dsgl.core.dnd.useDroppable
import org.dreamfinity.dsgl.core.dom.onContextMenu
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

private const val LIST_KEY = "section.contextMenu.list"
private const val LIST_COLUMNS = 4

/**
 * Explorer window: path bar above, tile grid below. Not a `@UiComponent` - everything it nests calls `useDroppable`
 * or `useDraggable`, and a fresh component frame here would restart those bindings each render.
 */
internal fun UiScope.contextMenuWorkspace(store: ContextMenuStore) {
    div({
        key = "section.contextMenu.window"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            flexGrow = 1f
            minHeight = 150.px
            padding = 3.px
            gap = 2.px
            backgroundColor = 0xFF2A313B.toInt()
            border {
                width = 1.px
                color = 0xFF5B6A7A.toInt()
            }
        }
    }) {
        contextMenuPathBar(store)
        contextMenuEntryList(store)
    }
}

private fun UiScope.contextMenuPathBar(store: ContextMenuStore) {
    div({
        key = "section.contextMenu.pathbar"
        style = {
            padding = 2.px
            gap = 2.px
            backgroundColor = 0xFF25303A.toInt()
            display = Display.Flex
            flexDirection = FlexDirection.Row
            border {
                width = 1.px
                color = 0xFF4F6175.toInt()
            }
        }
    }) {
        button("<", {
            key = "section.contextMenu.path.back"
            onMouseClick = { store.navigateBack() }
            disabled = !store.canGoBack()
        })
        button(">", {
            key = "section.contextMenu.path.forward"
            onMouseClick = { store.navigateForward() }
            disabled = !store.canGoForward()
        })
        store.breadcrumbs().forEachIndexed { index, breadcrumb ->
            if (index > 0) {
                text("/", { style = { color = DEMO_MUTED } })
            }
            contextMenuBreadcrumb(store, breadcrumb)
        }
    }
}

private fun UiScope.contextMenuBreadcrumb(store: ContextMenuStore, breadcrumb: ContextMenuBreadcrumb) {
    val breadcrumbKey = "section.contextMenu.path.${breadcrumb.id}"
    val breadcrumbDrop = breadcrumbDroppable(store, breadcrumb, breadcrumbKey)
    val isCurrent = breadcrumb.id == store.state.currentDirectoryId
    val isDropHover = store.state.dragHoverDirectoryId == breadcrumb.id
    button(breadcrumb.label, {
        key = breadcrumbKey
        onMouseClick = {
            store.openDirectory(breadcrumb.id, pushHistory = true)
        }
        style = {
            backgroundColor =
                when {
                    isDropHover -> 0xFF40617F.toInt()
                    isCurrent -> 0xFF364A5E.toInt()
                    else -> 0xFF2B3A4A.toInt()
                }
            border {
                width = 1.px
                color = if (isDropHover) 0xFF9BC2E9.toInt() else 0xFF5B6F84.toInt()
            }
        }
        applyDroppable(breadcrumbDrop)
    })
}

/** Dropping onto a crumb moves the entry into that ancestor directory. */
private fun UiScope.breadcrumbDroppable(
    store: ContextMenuStore,
    breadcrumb: ContextMenuBreadcrumb,
    breadcrumbKey: String,
): Droppable =
    useDroppable(
        id = "context.fs.path.${breadcrumb.id}",
        nodeKey = breadcrumbKey,
        accepts = { active ->
            val activeId = active.id ?: return@useDroppable false
            store.canDropIntoDirectory(activeId, breadcrumb.id)
        },
        onDragEnter = { event, active ->
            if (event.target?.key != breadcrumbKey) return@useDroppable
            val activeId = active?.id ?: return@useDroppable
            if (store.canDropIntoDirectory(activeId, breadcrumb.id)) {
                store.state = store.state.copy(dragHoverDirectoryId = breadcrumb.id)
                event.cancelled = true
            }
        },
        onDragOver = { event, active ->
            if (event.target?.key != breadcrumbKey) return@useDroppable
            val activeId = active?.id ?: return@useDroppable
            if (store.canDropIntoDirectory(activeId, breadcrumb.id)) {
                store.state = store.state.copy(dragHoverDirectoryId = breadcrumb.id)
                event.cancelled = true
            }
        },
        onDragLeave = { event, _ ->
            if (event.target?.key != breadcrumbKey) return@useDroppable
            if (store.state.dragHoverDirectoryId == breadcrumb.id) {
                store.state = store.state.copy(dragHoverDirectoryId = null)
            }
            event.cancelled = true
        },
        onDrop = { event, active ->
            if (event.target?.key != breadcrumbKey) return@useDroppable
            val moving = store.entryById(active?.id) ?: return@useDroppable
            store.moveFile(moving, breadcrumb.id)
            event.cancelled = true
        },
    )

private fun UiScope.contextMenuEntryList(store: ContextMenuStore) {
    val entries = store.visibleFiles()
    val listDroppable = entryListDroppable(store)
    val listNode =
        div({
            key = LIST_KEY
            style = {
                gap = 4.px
                padding = 4.px
                backgroundColor =
                    if (store.state.dragHoverDirectoryId ==
                        store.state.currentDirectoryId
                    ) {
                        0xFF2F4358.toInt()
                    } else {
                        0xFF2B343F.toInt()
                    }
                border {
                    width = 1.px
                    color = 0xFF4F6175.toInt()
                }
                display = Display.Grid
                gridColumns = LIST_COLUMNS
                flexGrow = 1f
            }
            applyDroppable(listDroppable)
        }) {
            if (entries.isEmpty()) {
                div({ style = { padding = 2.px } }) {
                    text(
                        "Folder is empty. Right-click to create file/folder.",
                        { style = { color = DEMO_MUTED } },
                    )
                }
            } else {
                entries.forEach { file ->
                    contextMenuEntryTile(store, file)
                }
            }
        }
    listNode.onContextMenu {
        val anchorX = anchorRect?.x ?: mouseX
        val anchorY = anchorRect?.y ?: mouseY
        store.recordCursor(
            owner = "background",
            mouseX = mouseX,
            mouseY = mouseY,
            localX = mouseX - anchorX,
            localY = mouseY - anchorY,
        )
        openMenu(contextMenuBackgroundMenu(store))
    }
}

/** Dropping onto empty grid space moves the entry into the directory currently open. */
private fun UiScope.entryListDroppable(store: ContextMenuStore): Droppable =
    useDroppable(
        id = "context.fs.current.${store.state.currentDirectoryId}",
        nodeKey = LIST_KEY,
        accepts = { active ->
            val activeId = active.id ?: return@useDroppable false
            store.canDropIntoDirectory(activeId, store.state.currentDirectoryId)
        },
        onDragEnter = { event, active ->
            if (event.target?.key != LIST_KEY) return@useDroppable
            val activeId = active?.id
            if (activeId != null && store.canDropIntoDirectory(activeId, store.state.currentDirectoryId)) {
                store.state = store.state.copy(dragHoverDirectoryId = store.state.currentDirectoryId)
            }
        },
        onDragOver = { event, active ->
            if (event.target?.key != LIST_KEY) return@useDroppable
            val activeId = active?.id
            if (activeId != null && store.canDropIntoDirectory(activeId, store.state.currentDirectoryId)) {
                store.state = store.state.copy(dragHoverDirectoryId = store.state.currentDirectoryId)
            }
        },
        onDragLeave = { event, _ ->
            if (event.target?.key != LIST_KEY) return@useDroppable
            if (store.state.dragHoverDirectoryId == store.state.currentDirectoryId) {
                store.state = store.state.copy(dragHoverDirectoryId = null)
            }
        },
        onDrop = { event, active ->
            if (event.target?.key != LIST_KEY) return@useDroppable
            val moving = store.entryById(active?.id) ?: return@useDroppable
            store.moveFile(moving, store.state.currentDirectoryId)
        },
    )
